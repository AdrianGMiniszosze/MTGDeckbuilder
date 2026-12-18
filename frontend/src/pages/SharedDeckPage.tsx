import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { getCard } from '../api/cards';
import {
  copySharedDeck,
  getSharedDeck,
  type CompleteDeck,
  type DeckCard,
  type DeckSection,
  type SharedCard,
  type SharedDeck,
} from '../api/decks';
import { isApiError } from '../api/errors';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { ManaCost } from '../components/ManaCost';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import { DECK_CATEGORIES, deckStats } from '../utils/deckView';
import { CategoryIcon, CompanionChip, DeckBody } from './DeckPage';
import deckStyles from './DeckPage.module.css';
import styles from './SharedDeckPage.module.css';

const COLORS = ['W', 'U', 'B', 'R', 'G'] as const;
type View = 'list' | 'visual';

function toDeckCard(card: SharedCard, section: DeckSection): DeckCard {
  return {
    card_id: card.card_id,
    quantity: card.quantity,
    section,
    finish: card.finish ?? 'nonfoil',
    card_name: card.card_name,
    mana_cost: card.mana_cost ?? null,
    cmc: card.cmc,
    type_line: card.type_line,
    card_type: card.card_type,
    rarity: card.rarity as DeckCard['rarity'],
    power: card.power ?? null,
    toughness: card.toughness ?? null,
    image_url: card.image_url,
    art_crop_url: card.art_crop_url ?? null,
    layout: card.layout ?? null,
    set_code: card.set_code ?? null,
    collector_number: card.collector_number ?? null,
    copies_limit: card.copies_limit ?? null,
    oracle_id: card.oracle_id ?? null,
  };
}

function toCompleteDeck(shared: SharedDeck): CompleteDeck {
  return {
    id: 0,
    user_id: 0,
    deck_name: shared.deck_name,
    format: shared.format,
    description: shared.description,
    tournament: shared.tournament,
    cover_card_id: shared.cover_card_id ?? null,
    cover_art_crop_url: shared.cover_art_crop_url ?? null,
    commander_card_ids: shared.commander_card_ids ?? [],
    companion_card_id: shared.companion_card_id ?? null,
    main_board: shared.main_board.map((card) => toDeckCard(card, 'main')),
    side_board: shared.side_board.map((card) => toDeckCard(card, 'sideboard')),
    maybe_board: shared.maybe_board.map((card) => toDeckCard(card, 'maybeboard')),
    validation_status: shared.validation_status,
    issue_count: shared.issue_count,
    issues: shared.issues ?? [],
  };
}

export function SharedDeckPage() {
  const { t, i18n } = useTranslation();
  const messageFor = useErrorMessage();
  const navigate = useNavigate();
  const location = useLocation();
  const { token = '' } = useParams();
  const { status: sessionStatus, user } = useSession();
  const queryClient = useQueryClient();
  const [view, setView] = useState<View>('list');
  const [statsOpen, setStatsOpen] = useState(false);

  const sharedQuery = useQuery({
    queryKey: ['shared-deck', token],
    queryFn: () => getSharedDeck(token),
    enabled: token.length > 0,
    retry: false,
  });

  const data = sharedQuery.data;
  const formats = useQuery({
    queryKey: ['formats'],
    queryFn: listFormats,
    enabled: Boolean(data),
  });
  const companionId = data?.companion_card_id ?? null;
  const companionDetail = useQuery({
    queryKey: ['card', companionId],
    queryFn: () => getCard(companionId as number),
    enabled: companionId != null,
  });
  const copy = useMutation({
    mutationFn: () => copySharedDeck(token),
    onSuccess: (copied) => {
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      if (copied.id != null) navigate(`/decks/${copied.id}`);
    },
  });

  if (!token || sharedQuery.isError) {
    const error = sharedQuery.error;
    const notFound = !token || (isApiError(error) && error.status === 404);
    return (
      <section className="page">
        <Link className={deckStyles.back} to="/">
          <span aria-hidden="true">←</span> {t('common.backHome')}
        </Link>
        <div className="panel panel-inner">
          <h1 className={deckStyles.title}>
            {notFound ? t('sharedDeck.notFoundTitle') : t('sharedDeck.errorTitle')}
          </h1>
          <FormAlert tone="error">
            {notFound ? t('sharedDeck.notFoundText') : messageFor(error)}
          </FormAlert>
          {!notFound ? (
            <button
              className="button"
              type="button"
              onClick={() => void sharedQuery.refetch()}
            >
              {t('common.retry')}
            </button>
          ) : null}
        </div>
      </section>
    );
  }

  if (sharedQuery.isPending || !data) {
    return (
      <section className="page">
        <p className="lede" role="status">
          {t('sharedDeck.loading')}
        </p>
      </section>
    );
  }

  const deck = toCompleteDeck(data);
  const stats = deckStats(deck.main_board);
  const averageMana = new Intl.NumberFormat(i18n.language, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(stats.averageMana);
  const curveMax = Math.max(1, ...stats.curve);
  const commanderIds = new Set(data.commander_card_ids ?? []);
  const issues = data.issues ?? [];
  const formatRules =
    formats.data?.find((format) => format.id === data.format) ??
    formats.data?.find((format) => format.format_name === data.format_name);
  const isCommander =
    commanderIds.size > 0 ||
    Boolean(formatRules?.requires_commander) ||
    (data.format_name ?? '').toLowerCase() === 'commander';
  const hasCards =
    deck.main_board.length +
      (deck.side_board?.length ?? 0) +
      (deck.maybe_board?.length ?? 0) >
    0;
  const companionIssues = issues.filter(
    (issue) =>
      issue.code === 'COMPANION_RULE_VIOLATION' ||
      (data.companion_card_id != null && issue.card_id === data.companion_card_id),
  );
  const hasErrors = issues.some((issue) => issue.severity === 'error');
  const issueLabels = issues.map((issue) =>
    t(`issues.${issue.code}`, { defaultValue: issue.message }),
  );
  const formatLabel = data.format_name ?? `#${data.format}`;

  return (
    <section className="page">
      <div className={deckStyles.deckPage}>
        <Link className={deckStyles.back} to="/">
          <span aria-hidden="true">←</span> {t('common.backHome')}
        </Link>

        <header className={deckStyles.head}>
          <div className={deckStyles.titleRow}>
            <h1 className={deckStyles.title}>{data.deck_name}</h1>
            <div className={deckStyles.headActions}>
              {companionId != null ? (
                <CompanionChip
                  cardId={companionId}
                  card={companionDetail.data}
                  failed={companionDetail.isError}
                  canEdit={false}
                  pending={false}
                  issues={companionIssues}
                  onRemove={() => undefined}
                />
              ) : null}
              {sessionStatus === 'authenticated' && user != null ? (
                <button
                  className="button primary"
                  type="button"
                  disabled={copy.isPending}
                  onClick={() => copy.mutate()}
                >
                  {copy.isPending ? t('sharedDeck.copying') : t('sharedDeck.copy')}
                </button>
              ) : (
                <button
                  className="button primary"
                  type="button"
                  onClick={() =>
                    navigate('/login', { state: { from: location.pathname } })
                  }
                >
                  {t('sharedDeck.signIn')}
                </button>
              )}
            </div>
          </div>
          <div className={deckStyles.meta}>
            {data.owner_username ? (
              <span>{t('sharedDeck.owner', { name: data.owner_username })}</span>
            ) : null}
            <span>{formatLabel}</span>
            {data.tournament ? <span>{data.tournament}</span> : null}
            {issues.length > 0 ? (
              <span
                className={`${deckStyles.issueBadge} ${hasErrors ? deckStyles.warningError : ''}`}
                tabIndex={0}
                role="img"
                aria-label={`${t('deckPage.issuesTitle', { count: issues.length })}. ${issueLabels.join(' ')}`}
                title={issueLabels.join(' ')}
              >
                <span aria-hidden="true">⚠</span>
                <span className={deckStyles.issueCount} aria-hidden="true">
                  {issues.length}
                </span>
              </span>
            ) : null}
          </div>
          {data.description ? (
            <div className={deckStyles.descriptionBlock}>
              <span className={deckStyles.descriptionLabel}>
                {t('decks.description')}
              </span>
              <p className={deckStyles.description}>{data.description}</p>
            </div>
          ) : null}
        </header>

        {copy.isError ? (
          <div className={styles.copyError}>
            <FormAlert tone="error">{messageFor(copy.error)}</FormAlert>
          </div>
        ) : null}

        <div className={deckStyles.stats}>
          <span>{t('deckPage.cardCount', { count: stats.total })}</span>
          <button
            className={deckStyles.statsToggle}
            type="button"
            aria-expanded={statsOpen}
            aria-controls="shared-deck-stats-panel"
            onClick={() => setStatsOpen((open) => !open)}
          >
            {t('deckPage.stats')}
            <span
              className={`${deckStyles.statsChevron} ${statsOpen ? deckStyles.statsChevronOpen : ''}`}
              aria-hidden="true"
            >
              ▾
            </span>
          </button>
          <span className={deckStyles.statWithHint}>
            {t('deckPage.averageMana', { value: averageMana })}
            <span
              className={deckStyles.statHint}
              tabIndex={0}
              role="note"
              aria-label={t('deckPage.averageManaHint')}
            >
              <span aria-hidden="true">ⓘ</span>
              <span className={deckStyles.statTooltip} role="tooltip" aria-hidden="true">
                {t('deckPage.averageManaHint')}
              </span>
            </span>
          </span>
          <div className={deckStyles.statsEnd}>
            <span className={deckStyles.colors}>
              {COLORS.map((color) => (
                <span key={color} className={deckStyles.colorChip} data-color={color}>
                  <ManaCost value={`{${color}}`} />
                  <span>{stats.colors[color]}</span>
                </span>
              ))}
            </span>
            {hasCards ? (
              <div
                className="segmented-control"
                role="group"
                aria-label={t('deckPage.viewLabel')}
              >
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
          <div className={deckStyles.statsPanel} id="shared-deck-stats-panel">
            <ul className={deckStyles.statsGrid}>
              {DECK_CATEGORIES.filter((category) => stats.categories[category] > 0).map(
                (category) => (
                  <li key={category} className={deckStyles.statsItem}>
                    <CategoryIcon category={category} />
                    <span className={deckStyles.statsItemLabel}>
                      {t(`deckPage.categories.${category}`)}
                    </span>
                    <span className={deckStyles.statsItemCount}>
                      {stats.categories[category]}
                    </span>
                  </li>
                ),
              )}
            </ul>
            {stats.curve.some((count) => count > 0) ? (
              <div className={deckStyles.curve}>
                <h3 className={deckStyles.curveTitle}>{t('deckPage.manaCurve')}</h3>
                <ol className={deckStyles.curveBars}>
                  {stats.curve.map((count, cmc) => (
                    <li key={cmc} className={deckStyles.curveBar}>
                      <span className={deckStyles.curveCount}>{count}</span>
                      <span className={deckStyles.curveTrack} aria-hidden="true">
                        <span
                          className={deckStyles.curveFill}
                          style={{ blockSize: `${Math.round((count / curveMax) * 100)}%` }}
                        />
                      </span>
                      <span className={deckStyles.curveLabel}>
                        {cmc === 7 ? '7+' : cmc}
                      </span>
                    </li>
                  ))}
                </ol>
              </div>
            ) : null}
          </div>
        ) : null}

        <DeckBody
          deck={deck}
          view={view}
          commanderIds={commanderIds}
          editable={false}
          pendingKey={null}
          onEdit={() => undefined}
          onChangePrinting={() => undefined}
          onMove={() => undefined}
          isCommanderFormat={isCommander}
          issues={issues}
          isCommander={isCommander}
        />
      </div>
    </section>
  );
}
