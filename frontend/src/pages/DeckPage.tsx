import { useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import {
  addCardToDeck,
  completeDeckFrom,
  duplicateDeck,
  getDeck,
  moveCardInDeck,
  removeCardFromDeck,
  setCardQuantity,
  submitDeck,
  setDeckCompanion,
  unpublishDeck,
  updateDeck,
  type CompleteDeck,
  type DeckCard,
  type DeckFinish,
  type DeckIssue,
  type DeckSection,
} from '../api/decks';
import { getCard, searchCards, type Card, type CardPrinting } from '../api/cards';
import { isApiError } from '../api/errors';
import { listFolders } from '../api/folders';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { CardArtwork } from '../components/CardArtwork';
import { ManaCost } from '../components/ManaCost';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, formatRelativeDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useCardHoverPreview } from '../hooks/useCardHoverPreview';
import { useSession } from '../session/SessionProvider';
import { formatAllowsCompanion } from '../utils/companionFormats';
import {
  DECK_CATEGORIES,
  deckStats,
  groupCards,
  sumQuantities,
  type DeckCategory,
} from '../utils/deckView';
import { DeckAddCards } from './DeckAddCards';
import { DeckEditDialog } from './DeckEditDialog';
import { DeckExportDialog } from './DeckExportDialog';
import { DeckHeaderMenu } from './DeckHeaderMenu';
import { DeckImportDialog } from './DeckImportDialog';
import { DeckPrintingDialog } from './DeckPrintingDialog';
import { DeckReviewButtons } from './DeckReviewButtons';
import { DeckRowMenu } from './DeckRowMenu';
import { DeckShareDialog } from './DeckShareDialog';
import { CommanderPickerDialog } from './CommanderPickerDialog';
import { DeckDeleteDialog } from './DeckDeleteDialog';
import styles from './DeckPage.module.css';

type View = 'list' | 'visual';
type BoardKey = 'commander' | 'main_board' | 'side_board' | 'maybe_board';
type CardEditVariables =
  | {
      operation: 'add';
      cardId: number;
      section: DeckSection;
      quantity: number;
      finish: DeckFinish;
    }
  | {
      operation: 'remove';
      cardId: number;
      section: DeckSection;
      finish: DeckFinish;
      card: DeckCard;
    }
  | {
      operation: 'quantity';
      cardId: number;
      section: DeckSection;
      finish: DeckFinish;
      quantity: number;
      card: DeckCard;
    };

const COLORS = ['W', 'U', 'B', 'R', 'G'] as const;

function rowKey(card: DeckCard, index: number): string | number {
  return card.id ?? `${card.card_id}-${card.section}-${index}`;
}

const CATEGORY_ICONS: Record<DeckCategory, ReactNode> = {
  creatures: <path d="M5 19l9-14 5 5-14 9zM4 20l2-2" />,
  planeswalkers: <path d="M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z" />,
  instants: <path d="M13 2L5 14h5l-1 8 8-12h-5z" />,
  sorceries: (
    <>
      <path d="M7 4h10v16H7z" />
      <path d="M9 8h6M9 12h6M9 16h4" />
    </>
  ),
  enchantments: (
    <>
      <path d="M12 4v16M4 12h16" />
      <circle cx="12" cy="12" r="2.5" />
    </>
  ),
  artifacts: <path d="M12 3l7 4v10l-7 4-7-4V7z" />,
  battles: <path d="M5 5l14 14M19 5L5 19" />,
  lands: <path d="M3 18l6-10 4 6 3-4 5 8z" />,
  other: <circle cx="12" cy="12" r="3" />,
};

export function CategoryIcon({ category }: { category: DeckCategory }) {
  return (
    <svg
      className={styles.groupIcon}
      viewBox="0 0 24 24"
      aria-hidden="true"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.7"
      strokeLinecap="round"
      strokeLinejoin="round"
    >
      {CATEGORY_ICONS[category]}
    </svg>
  );
}

function WarningBadge({
  issues,
  variant = 'row',
}: {
  issues: DeckIssue[];
  variant?: 'row' | 'stack';
}) {
  const { t } = useTranslation();
  if (issues.length === 0) return null;

  const labels = issues.map((issue) =>
    t(`issues.${issue.code}`, { defaultValue: issue.message }),
  );
  const hasError = issues.some((issue) => issue.severity === 'error');
  const className = variant === 'stack' ? styles.stackWarning : styles.rowWarning;
  const stack = variant === 'stack';

  return (
    <span
      className={`${className} ${hasError ? styles.warningError : ''}`}
      tabIndex={0}
      role="img"
      aria-label={labels.join(' ')}
      title={stack ? labels.join(' ') : undefined}
    >
      <span aria-hidden="true">⚠</span>
      {stack ? null : (
        <span className={styles.warningTooltip} role="tooltip" aria-hidden="true">
          {labels.map((label, index) => (
            <span key={`${label}-${index}`}>{label}</span>
          ))}
        </span>
      )}
    </span>
  );
}

/** Visual sideboard columns are flat: alphabetical, with no type grouping. */
function sortCardsByName(cards: DeckCard[]): DeckCard[] {
  return [...cards].sort((a, b) =>
    (a.card_name ?? '').localeCompare(b.card_name ?? ''),
  );
}

function issuesForCard(issues: DeckIssue[], card: DeckCard): DeckIssue[] {
  return issues.filter((issue) => {
    if (issue.deck_content_id != null) {
      return card.id != null && issue.deck_content_id === card.id;
    }
    if (issue.card_id != null) {
      return (
        issue.card_id === card.card_id &&
        (issue.section == null || issue.section === card.section)
      );
    }
    return false;
  });
}

/** Flattens the three boards into the rows accepted by `PUT /decks/{id}`. */
function deckContentsFrom(deck: CompleteDeck) {
  return [
    ...deck.main_board,
    ...(deck.side_board ?? []),
    ...(deck.maybe_board ?? []),
  ].map((card) => ({
    card_id: card.card_id,
    quantity: card.quantity,
    section: card.section,
    finish: card.finish ?? 'nonfoil',
  }));
}

function CardRow({
  card,
  section,
  editable,
  pending,
  isCommanderFormat,
  isCommanderRow,
  onAdd,
  onRemove,
  onChangePrinting,
  onMove,
  issues,
}: {
  card: DeckCard;
  section: DeckSection;
  editable: boolean;
  pending: boolean;
  isCommanderFormat: boolean;
  isCommanderRow: boolean;
  onAdd: () => void;
  onRemove: () => void;
  onChangePrinting?: () => void;
  onMove: (section: DeckSection) => void;
  issues: DeckIssue[];
}) {
  const { t } = useTranslation();
  const name = card.card_name ?? `#${card.card_id}`;
  const finish = card.finish ?? 'nonfoil';
  const preview = useCardHoverPreview({
    imageUrl: card.image_url,
    layout: card.layout,
    alt: name,
  });

  return (
    <li
      className={`${styles.row} ${editable ? styles.rowEditable : ''}`}
      onMouseEnter={preview.show}
      onMouseMove={preview.track}
      onMouseLeave={preview.hide}
    >
      <span className={styles.dot} aria-hidden="true">
        •
      </span>
      {editable ? (
        <span className={styles.stepper}>
          <button
            className={styles.stepButton}
            type="button"
            aria-label={t('deckPage.removeCopy', { name })}
            disabled={pending}
            onClick={onRemove}
          >
            −
          </button>
          <span className={styles.stepQty} aria-live="polite">
            {card.quantity}
          </span>
          <button
            className={styles.stepButton}
            type="button"
            aria-label={t('deckPage.addCopy', { name })}
            disabled={pending}
            onClick={onAdd}
          >
            +
          </button>
        </span>
      ) : (
        <span className={styles.qty}>{card.quantity}</span>
      )}
      <span className={styles.nameCell}>
        <Link className={styles.cardName} to={`/cards/${card.card_id}`}>
          {name}
        </Link>
        {finish !== 'nonfoil' ? (
          <span className={styles.finishBadge}>{t(`deckPage.finishes.${finish}`)}</span>
        ) : null}
        <WarningBadge issues={issuesForCard(issues, card)} />
        {editable && onChangePrinting ? (
          <DeckRowMenu
            cardName={name}
            section={section}
            isCommanderFormat={isCommanderFormat}
            isCommanderRow={isCommanderRow}
            disabled={pending}
            triggerClassName={styles.rowAction}
            onChangePrinting={onChangePrinting}
            onMove={onMove}
          />
        ) : null}
      </span>
      <ManaCost value={card.mana_cost} className={styles.mana} />
      {preview.node}
    </li>
  );
}

function BoardColumn({
  boardKey,
  label,
  cards,
  empty = false,
  editable,
  pendingKey,
  onEdit,
  onChangePrinting,
  onMove,
  isCommanderFormat,
  issues,
  flat = false,
  splitGroups = false,
  note,
}: {
  boardKey: BoardKey;
  label: string;
  cards: DeckCard[];
  empty?: boolean;
  editable: boolean;
  pendingKey: string | null;
  onEdit: (card: DeckCard, section: DeckSection, delta: 1 | -1) => void;
  onChangePrinting: (card: DeckCard) => void;
  onMove: (card: DeckCard, section: DeckSection) => void;
  isCommanderFormat: boolean;
  issues: DeckIssue[];
  flat?: boolean;
  splitGroups?: boolean;
  note?: ReactNode;
}) {
  const { t } = useTranslation();
  if (cards.length === 0 && !empty) return null;

  const section: DeckSection =
    boardKey === 'main_board' || boardKey === 'commander'
      ? 'main'
      : boardKey === 'side_board'
        ? 'sideboard'
        : 'maybeboard';
  const groups = flat
    ? [{ category: null, cards: sortCardsByName(cards) }]
    : groupCards(cards);

  return (
    <section className={styles.board} aria-labelledby={`board-${boardKey}`}>
      <h2 className={styles.boardHead} id={`board-${boardKey}`}>
        {label}
        {' '}
        <span>({sumQuantities(cards)})</span>
      </h2>
      {note ? <p className={styles.boardNote}>{note}</p> : null}
      {cards.length === 0 ? (
        <p className={styles.boardEmpty}>{t('deckPage.emptyBoard')}</p>
      ) : (
        <div className={splitGroups ? styles.groupsSplit : undefined}>
          {groups.map((group) => (
            <div className={styles.group} key={group.category ?? 'flat'}>
              {group.category ? (
                <h3 className={styles.groupTitle}>
                  <CategoryIcon category={group.category} />
                  <span className={styles.groupLabel}>
                    {t(`deckPage.categories.${group.category}`)}
                  </span>
                  {' '}
                  <span className={styles.groupCount}>[{sumQuantities(group.cards)}]</span>
                </h3>
              ) : null}
              <ul className={styles.rows}>
                {group.cards.map((card, index) => (
                  <CardRow
                    key={rowKey(card, index)}
                    card={card}
                    section={section}
                    editable={editable}
                    pending={pendingKey != null}
                    isCommanderFormat={isCommanderFormat}
                    isCommanderRow={boardKey === 'commander'}
                    onAdd={() => onEdit(card, section, 1)}
                    onRemove={() => onEdit(card, section, -1)}
                    onChangePrinting={
                      editable ? () => onChangePrinting(card) : undefined
                    }
                    onMove={(destination) => onMove(card, destination)}
                    issues={issues}
                  />
                ))}
              </ul>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}

function VisualColumn({
  title,
  cards,
  label,
  section,
  editable,
  pending,
  onEdit,
  onChangePrinting,
  onMove,
  isCommanderFormat,
  commanderIds,
  issues,
}: {
  title: string;
  cards: DeckCard[];
  label: string;
  section: DeckSection;
  editable: boolean;
  pending: boolean;
  onEdit: (card: DeckCard, section: DeckSection, delta: 1 | -1) => void;
  onChangePrinting: (card: DeckCard) => void;
  onMove: (card: DeckCard, section: DeckSection) => void;
  isCommanderFormat: boolean;
  commanderIds: Set<number>;
  issues: DeckIssue[];
}) {
  const { t } = useTranslation();

  return (
    <section className={styles.column} aria-label={`${label}: ${title}`}>
      <div className={styles.columnHead}>
        <h2>{title}</h2>
        <span>{sumQuantities(cards)}</span>
      </div>
      <div className={styles.stack}>
        {cards.map((card, index) => {
          const name = card.card_name ?? `#${card.card_id}`;
          const finish = card.finish ?? 'nonfoil';
          return (
            <div className={styles.stackCard} key={rowKey(card, index)}>
              <Link
                className={styles.stackLink}
                to={`/cards/${card.card_id}`}
                aria-label={t('deckPage.visualCard', { count: card.quantity, name })}
                title={`${card.quantity}× ${name}`}
              >
                {card.image_url ? (
                  <img src={card.image_url} alt="" loading="lazy" decoding="async" />
                ) : (
                  <span className={styles.stackFallback}>{name}</span>
                )}
              </Link>
              {editable ? (
                <span className={styles.stackStepper}>
                  <button
                    className={styles.stackStepButton}
                    type="button"
                    aria-label={t('deckPage.removeCopy', { name })}
                    disabled={pending}
                    onClick={() => onEdit(card, section, -1)}
                  >
                    −
                  </button>
                  <span className={styles.stackStepQty} aria-live="polite">
                    {card.quantity}
                    {finish !== 'nonfoil' ? (
                      <span
                        className={styles.stackFinishMark}
                        aria-label={t(`deckPage.finishes.${finish}`)}
                        title={t(`deckPage.finishes.${finish}`)}
                      >
                        {finish === 'foil' ? 'F' : 'E'}
                      </span>
                    ) : null}
                  </span>
                  <button
                    className={styles.stackStepButton}
                    type="button"
                    aria-label={t('deckPage.addCopy', { name })}
                    disabled={pending}
                    onClick={() => onEdit(card, section, 1)}
                  >
                    +
                  </button>
                </span>
              ) : (
                <span className={styles.stackQty} aria-hidden="true">
                  {card.quantity}
                </span>
              )}
              {editable ? (
                <DeckRowMenu
                  cardName={name}
                  section={section}
                  isCommanderFormat={isCommanderFormat}
                  isCommanderRow={commanderIds.has(card.card_id)}
                  disabled={pending}
                  triggerClassName={styles.stackPrinting}
                  onChangePrinting={() => onChangePrinting(card)}
                  onMove={(destination) => onMove(card, destination)}
                />
              ) : null}
              <WarningBadge issues={issuesForCard(issues, card)} variant="stack" />
            </div>
          );
        })}
      </div>
    </section>
  );
}

export function DeckBody({
  deck,
  view,
  commanderIds,
  editable,
  pendingKey,
  onEdit,
  onChangePrinting,
  onMove,
  isCommanderFormat,
  issues,
  isCommander,
}: {
  deck: CompleteDeck;
  view: View;
  commanderIds: Set<number>;
  editable: boolean;
  pendingKey: string | null;
  onEdit: (card: DeckCard, section: DeckSection, delta: 1 | -1) => void;
  onChangePrinting: (card: DeckCard) => void;
  onMove: (card: DeckCard, section: DeckSection) => void;
  isCommanderFormat: boolean;
  issues: DeckIssue[];
  isCommander: boolean;
}) {
  const { t } = useTranslation();
  const main = deck.main_board;
  const side = deck.side_board ?? [];
  const maybe = deck.maybe_board ?? [];
  const commanders = main.filter((card) => commanderIds.has(card.card_id));
  const restMain = main.filter((card) => !commanderIds.has(card.card_id));
  const showSideboard = !isCommander || side.length > 0;
  const showSecondary = showSideboard || maybe.length > 0;
  const layoutClass = showSecondary
    ? styles.listLayout
    : `${styles.listLayout} ${styles.listLayoutSingle}`;

  if (main.length + side.length + maybe.length === 0) {
    return (
      <div className={`panel panel-inner ${styles.empty}`}>
        <p className="lede">{t('decks.noCards')}</p>
      </div>
    );
  }

  if (view === 'list') {
    return (
      <div className={`panel ${styles.listPanel}`}>
        {commanders.length > 0 ? (
          <div className={styles.commanderBlock}>
            <BoardColumn
              boardKey="commander"
              label={t('deckPage.commanderBoard', { count: commanders.length })}
              cards={commanders}
              editable={editable}
              pendingKey={pendingKey}
              onEdit={onEdit}
              onChangePrinting={onChangePrinting}
              onMove={onMove}
              isCommanderFormat={isCommanderFormat}
              issues={issues}
              flat
            />
          </div>
        ) : null}
        <div className={layoutClass}>
          <BoardColumn
            boardKey="main_board"
            label={t('decks.main')}
            cards={restMain}
            editable={editable}
            pendingKey={pendingKey}
            onEdit={onEdit}
            onChangePrinting={onChangePrinting}
            onMove={onMove}
            isCommanderFormat={isCommanderFormat}
            issues={issues}
            splitGroups={isCommander && !showSecondary}
          />
          {showSecondary ? (
            <div className={styles.sideColumn}>
              {showSideboard ? (
                <BoardColumn
                  boardKey="side_board"
                  label={t('decks.sideboard')}
                  cards={side}
                  empty
                  editable={editable}
                  pendingKey={pendingKey}
                  onEdit={onEdit}
                  onChangePrinting={onChangePrinting}
                  onMove={onMove}
                  isCommanderFormat={isCommanderFormat}
                  issues={issues}
                  flat
                  note={isCommander ? t('deckPage.commanderSideboardNote') : undefined}
                />
              ) : null}
              <BoardColumn
                boardKey="maybe_board"
                label={t('decks.maybeboard')}
                cards={maybe}
                editable={editable}
                pendingKey={pendingKey}
                onEdit={onEdit}
                onChangePrinting={onChangePrinting}
                onMove={onMove}
                isCommanderFormat={isCommanderFormat}
                issues={issues}
                flat
              />
            </div>
          ) : null}
        </div>
      </div>
    );
  }

  const columns = [
    ...(commanders.length > 0
      ? [
          {
            key: 'commander',
            title: t('deckPage.commanderBoard', { count: commanders.length }),
            cards: commanders,
            label: t('deckPage.commanderBoard', { count: commanders.length }),
            section: 'main' as DeckSection,
          },
        ]
      : []),
    ...groupCards(restMain).map((group) => ({
      key: `main-${group.category}`,
      title: t(`deckPage.categories.${group.category}`),
      cards: group.cards,
      label: t('decks.main'),
      section: 'main' as DeckSection,
    })),
    ...(side.length > 0
      ? [
          {
            key: 'side-board',
            title: t('decks.sideboard'),
            cards: sortCardsByName(side),
            label: t('decks.sideboard'),
            section: 'sideboard' as DeckSection,
          },
        ]
      : []),
    ...(maybe.length > 0
      ? [
          {
            key: 'maybe-board',
            title: t('decks.maybeboard'),
            cards: sortCardsByName(maybe),
            label: t('decks.maybeboard'),
            section: 'maybeboard' as DeckSection,
          },
        ]
      : []),
  ];

  return (
    <div className={styles.visual}>
      {columns.map((column) => (
        <VisualColumn
          key={column.key}
          title={column.title}
          cards={column.cards}
          label={column.label}
          section={column.section}
          editable={editable}
          pending={pendingKey != null}
          onEdit={onEdit}
          onChangePrinting={onChangePrinting}
          onMove={onMove}
          isCommanderFormat={isCommanderFormat}
          commanderIds={commanderIds}
          issues={issues}
        />
      ))}
    </div>
  );
}

export function CompanionChip({
  cardId,
  card,
  failed = false,
  canEdit,
  pending,
  issues,
  onRemove,
}: {
  cardId: number;
  card?: Card;
  failed?: boolean;
  canEdit: boolean;
  pending: boolean;
  issues: DeckIssue[];
  onRemove: () => void;
}) {
  const { t } = useTranslation();
  return (
    <span className={styles.companionChip}>
      {card ? (
        <Link className={styles.companionChipMain} to={`/cards/${cardId}`} title={card.card_name}>
          <span className={styles.companionChipLabel}>{t('deckPage.companionBoard')}:</span>
          <span className={styles.companionChipName}>{card.card_name}</span>
        </Link>
      ) : failed ? (
        <span className={styles.companionChipText} title={t('deckPage.companionUnavailable')}>
          {t('deckPage.companionBoard')}
        </span>
      ) : (
        <span className={styles.companionChipText}>{t('common.loading')}</span>
      )}
      {card ? <WarningBadge issues={issues} /> : null}
      {canEdit ? (
        <button
          className={styles.companionRemove}
          type="button"
          aria-label={t('deckPage.removeCompanion')}
          title={t('deckPage.removeCompanion')}
          disabled={pending}
          onClick={onRemove}
        >
          ×
        </button>
      ) : null}
    </span>
  );
}

function CompanionOption({
  card,
  active,
  onSelect,
}: {
  card: Card;
  active: boolean;
  onSelect: () => void;
}) {
  const preview = useCardHoverPreview({
    imageUrl: card.image_url,
    layout: card.layout,
    alt: card.card_name ?? '',
  });
  return (
    <>
      <button
        className={`${styles.addResult} ${active ? styles.companionOptionActive : ''}`}
        type="button"
        role="option"
        aria-selected={active}
        onClick={onSelect}
        onMouseEnter={preview.show}
        onMouseMove={preview.track}
        onMouseLeave={preview.hide}
      >
        <CardArtwork
          className={styles.addThumb}
          imageUrl={card.image_url}
          layout={card.layout}
          size="small"
          alt=""
          fallbackLabel={card.card_name?.slice(0, 1)}
        />
        <span className={styles.addText}>
          <span className={styles.addName}>{card.card_name}</span>
          <span className={styles.addType}>{card.type_line}</span>
        </span>
        <ManaCost value={card.mana_cost} className={styles.addMana} />
      </button>
      {preview.node}
    </>
  );
}

function CompanionSelect({
  options,
  currentId,
  currentCard,
  failed = false,
  loading,
  pending,
  issues,
  onSelect,
}: {
  options: Card[];
  currentId: number | null;
  currentCard?: Card;
  failed?: boolean;
  loading: boolean;
  pending: boolean;
  issues: DeckIssue[];
  onSelect: (cardId: number | null) => void;
}) {
  const { t } = useTranslation();
  const wrapRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);
  const triggerPreview = useCardHoverPreview({
    imageUrl: currentCard?.image_url,
    layout: currentCard?.layout,
    alt: currentCard?.card_name ?? '',
  });

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: PointerEvent) => {
      if (!wrapRef.current?.contains(event.target as Node)) setOpen(false);
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      setOpen(false);
      triggerRef.current?.focus();
    };
    document.addEventListener('pointerdown', onPointerDown, true);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown, true);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  useEffect(() => {
    if (pending || loading) setOpen(false);
  }, [pending, loading]);

  const choose = (cardId: number | null) => {
    setOpen(false);
    onSelect(cardId);
  };

  const label = currentCard?.card_name
    ? `${t('deckPage.companionBoard')}: ${currentCard.card_name}`
    : t('deckPage.companionBoard');

  return (
    <div className={`filter-field ${styles.companionSelect}`} ref={wrapRef}>
      <span className={`filter-label ${styles.companionSelectLabel}`}>
        {t('deckPage.companionBoard')}
        {currentId != null ? <WarningBadge issues={issues} /> : null}
      </span>
      <button
        ref={triggerRef}
        className={styles.companionTrigger}
        type="button"
        aria-label={label}
        aria-haspopup="listbox"
        aria-expanded={open}
        disabled={pending || loading}
        onClick={() => setOpen((value) => !value)}
        onMouseEnter={triggerPreview.show}
        onMouseMove={triggerPreview.track}
        onMouseLeave={triggerPreview.hide}
      >
        {currentCard ? (
          <>
            <CardArtwork
              className={styles.companionTriggerThumb}
              imageUrl={currentCard.image_url}
              layout={currentCard.layout}
              size="small"
              alt=""
              fallbackLabel={currentCard.card_name?.slice(0, 1)}
            />
            <span className={styles.companionTriggerName}>{currentCard.card_name}</span>
            <ManaCost value={currentCard.mana_cost} className={styles.companionTriggerMana} />
          </>
        ) : (
          <span className={styles.companionTriggerEmpty}>
            {currentId != null
              ? failed
                ? t('deckPage.companionBoard')
                : t('common.loading')
              : loading
                ? t('common.loading')
                : t('deckPage.noCompanion')}
          </span>
        )}
        <span className={styles.companionChevron} aria-hidden="true">
          ▾
        </span>
      </button>
      {triggerPreview.node}
      {open ? (
        <div className={styles.companionMenu} role="listbox" aria-label={t('deckPage.companionBoard')}>
          <ul className={styles.companionMenuList}>
            <li>
              <button
                className={`${styles.companionNoneOption} ${currentId == null ? styles.companionOptionActive : ''}`}
                type="button"
                role="option"
                aria-selected={currentId == null}
                onClick={() => choose(null)}
              >
                {t('deckPage.noCompanion')}
              </button>
            </li>
            {options.map((card) => (
              <li key={card.id ?? card.card_name}>
                <CompanionOption
                  card={card}
                  active={currentId === card.id}
                  onSelect={() => choose(card.id ?? null)}
                />
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  );
}

export function DeckPage() {
  const { t, i18n } = useTranslation();
  const messageFor = useErrorMessage();
  const navigate = useNavigate();
  const params = useParams();
  const [searchParams] = useSearchParams();
  const fromReviews = searchParams.get('from') === 'reviews';
  const { status: sessionStatus, user } = useSession();
  const deckId = Number(params.id);
  const valid = Number.isInteger(deckId) && deckId > 0;
  const [view, setView] = useState<View>('list');
  const [statsOpen, setStatsOpen] = useState(false);
  const [editOpen, setEditOpen] = useState(false);
  const [commanderOpen, setCommanderOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [printingCard, setPrintingCard] = useState<DeckCard | null>(null);
  const [exportOpen, setExportOpen] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [shareOpen, setShareOpen] = useState(false);
  const [shareCopied, setShareCopied] = useState(false);
  const [shareFailed, setShareFailed] = useState(false);
  const shareTimer = useRef<number | null>(null);

  useEffect(
    () => () => {
      if (shareTimer.current != null) window.clearTimeout(shareTimer.current);
    },
    [],
  );

  const deck = useQuery({
    queryKey: ['deck', deckId],
    queryFn: () => getDeck(deckId),
    enabled: valid && sessionStatus !== 'loading',
  });

  const companionId = deck.data?.companion_card_id ?? null;
  const companionDetail = useQuery({
    queryKey: ['card', companionId],
    queryFn: () => getCard(companionId as number),
    enabled: companionId != null,
  });

  const formats = useQuery({
    queryKey: ['formats'],
    queryFn: listFormats,
  });

  const formatRules = formats.data?.find((format) => format.id === deck.data?.format);
  const companionFormat = formatAllowsCompanion(formatRules?.format_name);
  const tracksLegality = formatRules?.tracks_legality ?? true;
  const isOwner =
    sessionStatus === 'authenticated' &&
    user?.id != null &&
    deck.data?.user_id != null &&
    user.id === deck.data.user_id;
  const canManageDeck = isOwner && deck.data?.status !== 'published';
  const companionOptions = useQuery({
    queryKey: ['companion-options', tracksLegality ? (deck.data?.format ?? null) : null],
    queryFn: () =>
      searchCards({
        keywords: 'companion',
        unique: true,
        formatId: tracksLegality ? (deck.data?.format ?? undefined) : undefined,
        pageSize: 24,
        pageNumber: 0,
      }),
    enabled: Boolean(deck.data && companionFormat && canManageDeck),
  });

  const folders = useQuery({
    queryKey: ['folders', user?.id ?? null],
    queryFn: listFolders,
    enabled: sessionStatus === 'authenticated' && user?.id != null,
  });

  const queryClient = useQueryClient();
  const [pendingKey, setPendingKey] = useState<string | null>(null);
  const [editError, setEditError] = useState<unknown>(null);
  const [lastRemoved, setLastRemoved] = useState<{
    card: DeckCard;
    section: DeckSection;
    finish: DeckFinish;
  } | null>(null);

  useEffect(() => {
    if (!editError) return;
    if (isApiError(editError) && editError.code === 'STALE_DECK_VERSION') return;
    const timer = window.setTimeout(() => setEditError(null), 5000);
    return () => window.clearTimeout(timer);
  }, [editError]);

  const saveCompanion = useMutation({
    mutationFn: (cardId: number | null) =>
      setDeckCompanion(deckId, cardId, deck.data?.version),
    onMutate: () => setEditError(null),
    onSuccess: (updated) => {
      queryClient.setQueryData(['deck', deckId], completeDeckFrom(updated));
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['deck', deckId] });
    },
    onError: (error) => setEditError(error),
  });

  const editCards = useMutation({
    mutationFn: (variables: CardEditVariables) => {
      const version = deck.data?.version;
      if (variables.operation === 'add') {
        return addCardToDeck(
          deckId,
          {
            card_id: variables.cardId,
            quantity: variables.quantity,
            section: variables.section,
            finish: variables.finish,
          },
          version,
        );
      }
      if (variables.operation === 'remove') {
        return removeCardFromDeck(
          deckId,
          variables.cardId,
          1,
          variables.section,
          variables.finish,
          version,
        );
      }
      return setCardQuantity(
        deckId,
        variables.cardId,
        variables.quantity,
        variables.section,
        variables.finish,
        version,
      );
    },
    onMutate: () => setEditError(null),
    onSuccess: (updated, variables) => {
      queryClient.setQueryData(['deck', deckId], completeDeckFrom(updated));
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      const decreased =
        variables.operation === 'remove' ||
        (variables.operation === 'quantity' && variables.quantity < variables.card.quantity);
      if (decreased && 'card' in variables) {
        setLastRemoved({
          card: variables.card,
          section: variables.section,
          finish: variables.finish,
        });
      } else {
        setLastRemoved(null);
      }
    },
    onError: (error) => setEditError(error),
    onSettled: () => setPendingKey(null),
  });

  const lifecycle = useMutation({
    mutationFn: (action: 'submit' | 'unpublish') =>
      action === 'submit'
        ? submitDeck(deckId, deck.data?.version)
        : unpublishDeck(deckId, deck.data?.version),
    onMutate: () => setEditError(null),
    onSuccess: (updated) => {
      queryClient.setQueryData(['deck', deckId], completeDeckFrom(updated));
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
    onError: (error) => setEditError(error),
  });

  const changePrinting = useMutation({
    mutationFn: ({ row, printing }: { row: DeckCard; printing: CardPrinting }) => {
      const current = deck.data;
      if (!current || current.format == null) {
        return Promise.reject(new Error('Deck not loaded'));
      }
      const finish = row.finish ?? 'nonfoil';
      const contents = deckContentsFrom(current);
      const swapped = contents.map((card) =>
        card.card_id === row.card_id &&
        card.section === row.section &&
        card.finish === finish
          ? { ...card, card_id: printing.id }
          : card,
      );
      const commanders = (current.commander_card_ids ?? []).map((id) =>
        id === row.card_id ? printing.id : id,
      );
      return updateDeck(
        deckId,
        {
          deck_name: current.deck_name,
          format: current.format,
          description: current.description ?? undefined,
          tournament: current.tournament ?? undefined,
          parent_deck_id: current.parent_deck_id ?? undefined,
          commander_card_ids: commanders,
          deck_contents: swapped,
        },
        current.version,
      );
    },
    onMutate: () => setEditError(null),
    onSuccess: (updated) => {
      queryClient.setQueryData(['deck', deckId], completeDeckFrom(updated));
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      setPrintingCard(null);
    },
    onError: (error) => setEditError(error),
  });

  const moveCard = useMutation({
    mutationFn: ({ row, section }: { row: DeckCard; section: DeckSection }) => {
      const current = deck.data;
      if (!current || current.format == null) {
        return Promise.reject(new Error('Deck not loaded'));
      }
      if ((current.commander_card_ids ?? []).includes(row.card_id)) {
        return Promise.reject(new Error('Commander must stay in the main board'));
      }
      const finish = row.finish ?? 'nonfoil';
      return moveCardInDeck(
        deckId,
        {
          card_id: row.card_id,
          from_section: row.section,
          from_finish: finish,
          to_section: section,
          to_finish: finish,
        },
        current.version,
      );
    },
    onMutate: () => setEditError(null),
    onSuccess: (updated) => {
      queryClient.setQueryData(['deck', deckId], completeDeckFrom(updated));
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
    },
    onError: (error) => setEditError(error),
  });

  const duplicate = useMutation({
    mutationFn: () => duplicateDeck(deckId),
    onMutate: () => setEditError(null),
    onSuccess: (copy) => {
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      if (copy.id != null) navigate(`/decks/${copy.id}`);
    },
    onError: (error) => setEditError(error),
  });

  const notFound = useMemo(() => {
    const error = deck.error;
    return isApiError(error) && error.status === 404;
  }, [deck.error]);

  const back = (to = fromReviews ? '/reviews' : '/decks') => (
    <Link className={styles.back} to={to}>
      <span aria-hidden="true">←</span> {fromReviews ? t('reviews.back') : t('deckPage.back')}
    </Link>
  );
  const pageClass = 'page';

  if (!valid) {
    return (
      <section className={pageClass}>
        {back()}
        <div className="panel panel-inner">
          <h1 className={styles.title}>{t('deckPage.notFoundTitle')}</h1>
          <p className="lede">{t('deckPage.notFoundText')}</p>
        </div>
      </section>
    );
  }

  if (deck.isPending) {
    return (
      <section className={pageClass}>
        {back()}
        <p className="lede" role="status">
          {t('deckPage.loading')}
        </p>
      </section>
    );
  }

  if (deck.isError) {
    return (
      <section className={pageClass}>
        {back()}
        <div className="panel panel-inner">
          <h1 className={styles.title}>
            {notFound ? t('deckPage.notFoundTitle') : t('deckPage.errorTitle')}
          </h1>
          <FormAlert tone="error">
            {notFound ? t('deckPage.notFoundText') : messageFor(deck.error)}
          </FormAlert>
        </div>
      </section>
    );
  }

  const data = deck.data;
  const formatName =
    formats.data?.find((format) => format.id === data.format)?.format_name ??
    (data.format != null ? `#${data.format}` : '—');
  const folderLabel =
    data.folder_id != null
      ? folders.data?.find((folder) => folder.id === data.folder_id)?.name ?? ''
      : '';
  const status = data.status ?? 'draft';
  const stats = deckStats(data.main_board);
  const averageMana = new Intl.NumberFormat(i18n.language, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(stats.averageMana);
  const curveMax = Math.max(1, ...stats.curve);
  const commanderIds = new Set(data.commander_card_ids ?? []);
  const hasCards =
    data.main_board.length + (data.side_board?.length ?? 0) + (data.maybe_board?.length ?? 0) > 0;
  const companionDeckCards = [...data.main_board, ...(data.side_board ?? [])];
  const companionDeckCardIds = new Set(companionDeckCards.map((card) => card.card_id));
  const companionDeckOracleIds = new Set(
    companionDeckCards
      .map((card) => card.oracle_id)
      .filter((id): id is string => Boolean(id)),
  );
  const companionChoices = (companionOptions.data?.cards ?? []).filter((card) => {
    if (card.id == null) return false;
    if (Boolean(formatRules?.requires_commander) && (card.card_name ?? '').toLowerCase().includes('lutri')) {
      return false;
    }
    if (companionDeckCardIds.has(card.id)) return false;
    return !(card.oracle_id && companionDeckOracleIds.has(card.oracle_id));
  });
  const currentCompanionId = data.companion_card_id ?? null;
  const isCommander = commanderIds.size > 0 || Boolean(formatRules?.requires_commander);
  const absolute = data.last_modification
    ? formatDate(data.last_modification, { dateStyle: 'medium', timeStyle: 'short' })
    : '';
  const canEdit = canManageDeck;
  const isAdmin = user?.role === 'ADMIN';
  const needsCommander = isCommander && commanderIds.size === 0;
  const issues = data.issues ?? [];
  const companionIssues = issues.filter(
    (issue) =>
      issue.code === 'COMPANION_RULE_VIOLATION' ||
      (data.companion_card_id != null && issue.card_id === data.companion_card_id),
  );
  const hasErrors = issues.some((issue) => issue.severity === 'error');
  const issueLabels = issues.map((issue) =>
    t(`issues.${issue.code}`, { defaultValue: issue.message }),
  );
  const issueSummary = Array.from(
    issueLabels.reduce<Map<string, number>>((counts, label) => {
      counts.set(label, (counts.get(label) ?? 0) + 1);
      return counts;
    }, new Map()),
  );
  const issueSummaryLabel = issueSummary
    .map(([label, count]) => (count > 1 ? `${count} × ${label}` : label))
    .join(' ');

  const headerItems = canEdit
    ? [
        {
          label: t('deckPage.privateLink'),
          onClick: () => setShareOpen(true),
        },
        ...(isCommander
          ? [
              {
                label: needsCommander
                  ? t('deckPage.chooseCommander')
                  : t('deckPage.changeCommander'),
                onClick: () => setCommanderOpen(true),
              },
            ]
          : []),
        {
          label: t('deckPage.importList'),
          onClick: () => setImportOpen(true),
        },
        {
          label: t('deckPage.exportList'),
          onClick: () => setExportOpen(true),
        },
        ...(status === 'pending_review'
          ? [
              {
                label: t('deckPage.cancelSubmission'),
                onClick: () => lifecycle.mutate('unpublish'),
              },
            ]
          : []),
        {
          label: t('decks.deleteTitle'),
          onClick: () => setDeleteOpen(true),
          danger: true,
        },
      ]
    : [];

  const changeCard = (card: DeckCard, section: DeckSection, delta: 1 | -1) => {
    if (!canEdit || pendingKey != null) return;
    const finish = card.finish ?? 'nonfoil';
    setPendingKey(`${section}-${card.card_id}-${finish}`);
    if (delta < 0 && card.quantity <= 1) {
      editCards.mutate({ operation: 'remove', cardId: card.card_id, section, finish, card });
    } else {
      editCards.mutate({
        operation: 'quantity',
        cardId: card.card_id,
        section,
        finish,
        quantity: card.quantity + delta,
        card,
      });
    }
  };

  const addCard = (
    cardId: number,
    section: DeckSection,
    quantity: number,
    finish: DeckFinish,
  ) => {
    if (!canEdit || pendingKey != null) return;
    setPendingKey(`add-${cardId}-${section}-${finish}`);
    editCards.mutate({ operation: 'add', cardId, section, quantity, finish });
  };

  const reloadDeck = () => {
    setEditError(null);
    void deck.refetch();
  };

  const dismissEditError = () => {
    setEditError(null);
    setShareFailed(false);
  };

  const shareDeck = async () => {
    setShareFailed(false);
    const url = `${window.location.origin}/decks/${deckId}`;
    try {
      if (typeof navigator.share === 'function') {
        try {
          await navigator.share({ title: data.deck_name, url });
          return;
        } catch (cause) {
          if (cause instanceof DOMException && cause.name === 'AbortError') return;
        }
      }
      await navigator.clipboard.writeText(url);
      setShareCopied(true);
      if (shareTimer.current != null) window.clearTimeout(shareTimer.current);
      shareTimer.current = window.setTimeout(() => setShareCopied(false), 2000);
    } catch {
      setShareFailed(true);
    }
  };

  const undoRemove = () => {
    if (!lastRemoved || pendingKey != null) return;
    setPendingKey(`undo-${lastRemoved.card.card_id}-${lastRemoved.finish}`);
    editCards.mutate({
      operation: 'add',
      cardId: lastRemoved.card.card_id,
      section: lastRemoved.section,
      quantity: 1,
      finish: lastRemoved.finish,
    });
  };

  const staleConflict =
    !shareFailed && isApiError(editError) && editError.code === 'STALE_DECK_VERSION';

  return (
    <section className={pageClass}>
      <div className={styles.deckPage}>
        {back(fromReviews ? '/reviews' : data.folder_id != null ? `/decks?folder=${data.folder_id}` : '/decks')}

        <header className={styles.head}>
          <div className={styles.titleRow}>
            <h1 className={styles.title}>{data.deck_name}</h1>
            <div className={styles.headActions}>
              {canEdit ? (
                <button
                  className="button ghost"
                  type="button"
                  onClick={() => setEditOpen(true)}
                >
                  {t('decks.edit')}
                </button>
              ) : null}
              {!canEdit && data.companion_card_id != null ? (
                <CompanionChip
                  cardId={data.companion_card_id}
                  card={companionDetail.data}
                  failed={companionDetail.isError}
                  canEdit={false}
                  pending={saveCompanion.isPending}
                  issues={companionIssues}
                  onRemove={() => saveCompanion.mutate(null)}
                />
              ) : null}
              {canEdit && status === 'draft' && !needsCommander ? (
                <button
                  className={`button primary ${styles.submitButton}`}
                  type="button"
                  disabled={lifecycle.isPending}
                  onClick={() => lifecycle.mutate('submit')}
                >
                  {issues.length > 0 ? (
                    <span
                      className={`${styles.submitIssues} ${hasErrors ? styles.submitIssuesError : ''}`}
                      role="img"
                      aria-label={`${t('deckPage.issuesTitle', { count: issues.length })}. ${issueSummaryLabel}`}
                    >
                      <span aria-hidden="true">⚠</span>
                      <span className={styles.issueCount} aria-hidden="true">
                        {issues.length}
                      </span>
                      <span className={styles.issueTooltip} role="tooltip" aria-hidden="true">
                        <strong>{t('deckPage.issuesTitle', { count: issues.length })}</strong>
                        {issueSummary.slice(0, 6).map(([label, count], index) => (
                          <span key={`${label}-${index}`}>
                            {count > 1 ? `${count} × ${label}` : label}
                          </span>
                        ))}
                        {issueSummary.length > 6 ? (
                          <span>{t('deckPage.moreIssues', { count: issueSummary.length - 6 })}</span>
                        ) : null}
                      </span>
                    </span>
                  ) : null}
                  {lifecycle.isPending && lifecycle.variables === 'submit'
                    ? t('deckPage.submitting')
                    : t('deckPage.submitReview')}
                </button>
              ) : issues.length > 0 ? (
                <span
                  className={`${styles.issueBadge} ${hasErrors ? styles.warningError : ''}`}
                  tabIndex={0}
                  role="img"
                  aria-label={`${t('deckPage.issuesTitle', { count: issues.length })}. ${issueSummaryLabel}`}
                >
                  <span aria-hidden="true">⚠</span>
                  <span className={styles.issueCount} aria-hidden="true">
                    {issues.length}
                  </span>
                  <span className={styles.issueTooltip} role="tooltip" aria-hidden="true">
                    <strong>{t('deckPage.issuesTitle', { count: issues.length })}</strong>
                    {issueSummary.slice(0, 6).map(([label, count], index) => (
                      <span key={`${label}-${index}`}>
                        {count > 1 ? `${count} × ${label}` : label}
                      </span>
                    ))}
                    {issueSummary.length > 6 ? (
                      <span>{t('deckPage.moreIssues', { count: issueSummary.length - 6 })}</span>
                    ) : null}
                  </span>
                </span>
              ) : null}
              {isAdmin && status === 'pending_review' && user?.id !== data.user_id ? (
                <DeckReviewButtons deckId={deckId} version={data.version} />
              ) : null}
              {!canEdit && status === 'published' ? (
                <>
                  {sessionStatus === 'authenticated' && user != null ? (
                    <button
                      className="button primary"
                      type="button"
                      disabled={duplicate.isPending}
                      onClick={() => duplicate.mutate()}
                    >
                      {duplicate.isPending
                        ? t('decks.duplicating')
                        : t(
                            user?.id === data.user_id
                              ? 'decks.duplicate'
                              : 'deckPage.duplicateToLibrary',
                          )}
                    </button>
                  ) : (
                    <button
                      className="button primary"
                      type="button"
                      onClick={() =>
                        navigate('/login', { state: { from: `/decks/${deckId}` } })
                      }
                    >
                      {t('deckPage.signInToCopy')}
                    </button>
                  )}
                  <button
                    className="button ghost"
                    type="button"
                    onClick={() => void shareDeck()}
                  >
                    {shareCopied ? t('deckPage.shareCopied') : t('deckPage.share')}
                  </button>
                </>
              ) : null}
              {canEdit ? (
                <DeckHeaderMenu items={headerItems} />
              ) : (
                <button
                  className="button ghost"
                  type="button"
                  onClick={() => setExportOpen(true)}
                >
                  {t('deckPage.export')}
                </button>
              )}
            </div>
          </div>
          <div className={styles.meta}>
            <StatusBadge tone={status === 'published' ? 'legal' : 'warning'}>
              {t(`decks.${status}`)}
            </StatusBadge>
            <span>{formatName}</span>
            {folderLabel ? <span>{t('decks.folderValue', { name: folderLabel })}</span> : null}
            {data.last_modification ? (
              <span title={absolute}>
                {t('decks.updated', { date: formatRelativeDate(data.last_modification) })}
              </span>
            ) : null}
          </div>
          {data.review_note && status === 'draft' ? (
            <div className={styles.reviewNote}>
              <strong>{t('deckPage.reviewNote')}</strong>
              <p>{data.review_note}</p>
            </div>
          ) : null}
          {data.description ? (
            <div className={styles.descriptionBlock}>
              <span className={styles.descriptionLabel}>{t('decks.description')}</span>
              <p className={styles.description}>{data.description}</p>
            </div>
          ) : null}
        </header>

        {canEdit && needsCommander ? (
          <section className={`panel panel-inner ${styles.commanderOnboarding}`}>
            <h2 className={styles.commanderOnboardingTitle}>
              {t('deckPage.commanderOnboardingTitle')}
            </h2>
            <p className="lede">{t('deckPage.commanderOnboardingText')}</p>
            <button
              className="button primary"
              type="button"
              onClick={() => setCommanderOpen(true)}
            >
              {t('deckPage.chooseCommander')}
            </button>
          </section>
        ) : null}

        {canEdit && !needsCommander ? (
          <DeckAddCards
            disabled={pendingKey != null}
            isCommander={isCommander}
            onAdd={addCard}
            companionControl={
              companionFormat && canEdit ? (
                <CompanionSelect
                  options={companionChoices}
                  currentId={currentCompanionId}
                  currentCard={companionDetail.data}
                  failed={companionDetail.isError}
                  loading={companionOptions.isPending}
                  pending={saveCompanion.isPending}
                  issues={companionIssues}
                  onSelect={(cardId) => saveCompanion.mutate(cardId)}
                />
              ) : data.companion_card_id != null ? (
                <CompanionChip
                  cardId={data.companion_card_id}
                  card={companionDetail.data}
                  failed={companionDetail.isError}
                  canEdit={canEdit}
                  pending={saveCompanion.isPending}
                  issues={companionIssues}
                  onRemove={() => saveCompanion.mutate(null)}
                />
              ) : null
            }
          />
        ) : null}

        {editError || shareFailed ? (
          <div className={styles.editToast}>
            <FormAlert tone="error">
              {shareFailed ? t('deckPage.shareFailed') : messageFor(editError)}
            </FormAlert>
            {staleConflict ? (
              <button className="button" type="button" onClick={reloadDeck}>
                {t('deckPage.reloadDeck')}
              </button>
            ) : null}
            <button
              className={styles.editToastClose}
              type="button"
              aria-label={t('common.close')}
              title={t('common.close')}
              onClick={dismissEditError}
            >
              ×
            </button>
          </div>
        ) : null}

        {lastRemoved ? (
          <div className={styles.undo} role="status">
            <span>
              {t('deckPage.undoRemove', { name: lastRemoved.card.card_name ?? '' })}
            </span>
            <button
              className="button ghost"
              type="button"
              disabled={pendingKey != null}
              onClick={undoRemove}
            >
              {t('deckPage.undo')}
            </button>
            <button
              className={styles.undoClose}
              type="button"
              aria-label={t('common.close')}
              title={t('common.close')}
              onClick={() => setLastRemoved(null)}
            >
              ×
            </button>
          </div>
        ) : null}

        <div className={styles.stats}>
          <span>{t('deckPage.cardCount', { count: stats.total })}</span>
          <button
            className={styles.statsToggle}
            type="button"
            aria-expanded={statsOpen}
            aria-controls="deck-stats-panel"
            onClick={() => setStatsOpen((open) => !open)}
          >
            {t('deckPage.stats')}
            <span
              className={`${styles.statsChevron} ${statsOpen ? styles.statsChevronOpen : ''}`}
              aria-hidden="true"
            >
              ▾
            </span>
          </button>
          <span className={styles.statWithHint}>
            {t('deckPage.averageMana', { value: averageMana })}
            <span
              className={styles.statHint}
              tabIndex={0}
              role="note"
              aria-label={t('deckPage.averageManaHint')}
            >
              <span aria-hidden="true">ⓘ</span>
              <span className={styles.statTooltip} role="tooltip" aria-hidden="true">
                {t('deckPage.averageManaHint')}
              </span>
            </span>
          </span>
          <div className={styles.statsEnd}>
            <span className={styles.colors}>
              {COLORS.map((color) => (
                <span key={color} className={styles.colorChip} data-color={color}>
                  <ManaCost value={`{${color}}`} />
                  <span>{stats.colors[color]}</span>
                </span>
              ))}
            </span>
            {hasCards ? (
              <div className="segmented-control" role="group" aria-label={t('deckPage.viewLabel')}>
                <button
                  className="segment-button"
                  type="button"
                  aria-pressed={view === 'list'}
                  onClick={() => setView('list')}
                >
                  {t('deckPage.listView')}
                </button>
                <button
                  className="segment-button"
                  type="button"
                  aria-pressed={view === 'visual'}
                  onClick={() => setView('visual')}
                >
                  {t('deckPage.visualView')}
                </button>
              </div>
            ) : null}
          </div>
        </div>

        {statsOpen ? (
          <div className={styles.statsPanel} id="deck-stats-panel">
            <ul className={styles.statsGrid}>
              {DECK_CATEGORIES.filter((category) => stats.categories[category] > 0).map(
                (category) => (
                  <li key={category} className={styles.statsItem}>
                    <CategoryIcon category={category} />
                    <span className={styles.statsItemLabel}>
                      {t(`deckPage.categories.${category}`)}
                    </span>
                    <span className={styles.statsItemCount}>
                      {stats.categories[category]}
                    </span>
                  </li>
                ),
              )}
            </ul>
            {stats.curve.some((count) => count > 0) ? (
              <div className={styles.curve}>
                <h3 className={styles.curveTitle}>{t('deckPage.manaCurve')}</h3>
                <ol className={styles.curveBars}>
                  {stats.curve.map((count, cmc) => (
                    <li key={cmc} className={styles.curveBar}>
                      <span className={styles.curveCount}>{count}</span>
                      <span className={styles.curveTrack} aria-hidden="true">
                        <span
                          className={styles.curveFill}
                          style={{ blockSize: `${Math.round((count / curveMax) * 100)}%` }}
                        />
                      </span>
                      <span className={styles.curveLabel}>{cmc === 7 ? '7+' : cmc}</span>
                    </li>
                  ))}
                </ol>
              </div>
            ) : null}
          </div>
        ) : null}

        {needsCommander ? null : (
          <DeckBody
            deck={data}
            view={view}
            commanderIds={commanderIds}
            editable={canEdit}
            pendingKey={pendingKey}
            onEdit={changeCard}
            onChangePrinting={setPrintingCard}
            onMove={(card, section) => moveCard.mutate({ row: card, section })}
            isCommanderFormat={isCommander}
            issues={issues}
            isCommander={isCommander}
          />
        )}
      </div>

      {editOpen ? (
        <DeckEditDialog
          deckId={deckId}
          onClose={() => setEditOpen(false)}
          onSaved={() => void queryClient.invalidateQueries({ queryKey: ['deck', deckId] })}
        />
      ) : null}

      {commanderOpen ? (
        <CommanderPickerDialog deck={data} onClose={() => setCommanderOpen(false)} />
      ) : null}

      {printingCard ? (
        <DeckPrintingDialog
          card={printingCard}
          onClose={() => setPrintingCard(null)}
          onSelect={(printing) =>
            changePrinting.mutate({ row: printingCard, printing })
          }
        />
      ) : null}

      {exportOpen ? (
        <DeckExportDialog
          deck={data}
          commander={isCommander}
          companion={companionDetail.data ?? null}
          onClose={() => setExportOpen(false)}
        />
      ) : null}

      {importOpen ? (
        <DeckImportDialog
          target="existing"
          deck={data}
          commander={isCommander}
          onClose={() => setImportOpen(false)}
          onImported={(updated) => {
            queryClient.setQueryData(['deck', deckId], updated);
            void queryClient.invalidateQueries({ queryKey: ['decks'] });
            setImportOpen(false);
          }}
        />
      ) : null}

      {shareOpen ? (
        <DeckShareDialog deckId={deckId} onClose={() => setShareOpen(false)} />
      ) : null}

      {deleteOpen ? (
        <DeckDeleteDialog
          deckId={deckId}
          deckName={data.deck_name}
          version={data.version}
          onClose={() => setDeleteOpen(false)}
          onDeleted={() => {
            setDeleteOpen(false);
            navigate(
              data.folder_id != null ? `/decks?folder=${data.folder_id}` : '/decks',
            );
          }}
        />
      ) : null}
    </section>
  );
}
