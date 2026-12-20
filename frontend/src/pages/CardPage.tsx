import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate, useNavigationType, useParams } from 'react-router';
import {
  getCard,
  getCardLegalities,
  getCardRulings,
  type CardFace,
  type CardLegality,
  type CardPrinting,
} from '../api/cards';
import { isApiError } from '../api/errors';
import { AddToDeckPanel } from '../components/AddToDeckPanel';
import { AddToCollectionPanel } from '../components/AddToCollectionPanel';
import { CardArtwork } from '../components/CardArtwork';
import { CardPrintings } from '../components/CardPrintings';
import { CardTagsBlock } from '../components/CardTagsBlock';
import { FormAlert } from '../components/FormAlert';
import { ManaCost, ManaText } from '../components/ManaCost';
import { formatDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './CardPage.module.css';

type TabKey = 'card' | 'rulings';
type LegalityStatus = CardLegality['status'];

const LEGALITY_META: Record<LegalityStatus, { icon: string; className: string }> = {
  legal: { icon: '✓', className: styles.legal },
  not_legal: { icon: '⊘', className: styles.notLegal },
  banned: { icon: '!', className: styles.banned },
  restricted: { icon: '◆', className: styles.restricted },
};

/** Legal first, then restricted, banned and not legal; alphabetical within a group. */
const LEGALITY_ORDER: Record<LegalityStatus, number> = {
  legal: 0,
  restricted: 1,
  banned: 2,
  not_legal: 3,
};

function isNotFound(error: unknown): boolean {
  return isApiError(error) && (error.code === 'CARD_NOT_FOUND' || error.status === 404);
}

function FaceDetails({
  face,
  active = false,
  showActive = false,
}: {
  face: CardFace;
  active?: boolean;
  showActive?: boolean;
}) {
  const { t } = useTranslation();
  const hasStats = Boolean(face.power || face.toughness || face.loyalty || face.defense);

  return (
    <div
      className={`${styles.faceBlock} ${active ? styles.faceActive : ''}`}
      aria-current={active ? 'true' : undefined}
    >
      <div className={styles.faceHead}>
        <h3 className={styles.faceName}>{face.name}</h3>
        <ManaCost value={face.mana_cost} />
        {showActive && active ? (
          <span className={styles.shownBadge}>{t('cardPage.shownFace')}</span>
        ) : null}
      </div>
      {face.type_line ? <p className={styles.faceType}>{face.type_line}</p> : null}
      {face.oracle_text ? (
        <p className={styles.faceText}>
          <ManaText value={face.oracle_text} />
        </p>
      ) : (
        <p className={styles.note}>{t('cardPage.noText')}</p>
      )}
      {hasStats ? (
        <div className={styles.faceStats}>
          {face.power && face.toughness ? (
            <span>
              {face.power}/{face.toughness}
            </span>
          ) : null}
          {face.loyalty ? (
            <span>
              {t('cardPage.loyalty')} {face.loyalty}
            </span>
          ) : null}
          {face.defense ? (
            <span>
              {t('cardPage.defense')} {face.defense}
            </span>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}

function CardPageSkeleton() {
  const { t } = useTranslation();

  return (
    <div className={styles.layout} aria-busy="true">
      <span className={`${styles.artSkeleton} ${styles.skeleton}`} aria-hidden="true" />
      <div className={styles.body}>
        <span className={`${styles.line} ${styles.lineTitle} ${styles.skeleton}`} aria-hidden="true" />
        <span className={`${styles.line} ${styles.lineShort} ${styles.skeleton}`} aria-hidden="true" />
        <span className={`${styles.line} ${styles.skeleton}`} aria-hidden="true" />
        <span className={`${styles.blockSkeleton} ${styles.skeleton}`} aria-hidden="true" />
        <span className="sr-only">{t('cardPage.loading')}</span>
      </div>
    </div>
  );
}

export function CardPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const params = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const navigationType = useNavigationType();
  const headingId = useId();
  const tabsId = useId();

  const parsedId = Number(params.id);
  const cardId = Number.isInteger(parsedId) && parsedId > 0 ? parsedId : null;

  const cardQuery = useQuery({
    queryKey: ['card', cardId],
    queryFn: () => getCard(cardId as number),
    enabled: cardId != null,
    // A printing swap keeps the current card visible while the new printing
    // loads; only real navigations fall back to the skeleton.
    placeholderData: navigationType === 'REPLACE' ? keepPreviousData : undefined,
  });

  const identity = cardQuery.data?.oracle_id ?? cardId;
  const legalities = useQuery({
    queryKey: ['card', cardId, 'legalities'],
    queryFn: () => getCardLegalities(cardId as number),
    enabled: cardId != null && cardQuery.data != null,
  });
  const rulings = useQuery({
    queryKey: ['card', identity, 'rulings'],
    queryFn: () => getCardRulings(cardId as number),
    enabled: cardId != null && cardQuery.data != null,
  });

  const [faceIndex, setFaceIndex] = useState(0);
  const [tab, setTab] = useState<TabKey>('card');
  const [pendingPrinting, setPendingPrinting] = useState<CardPrinting | null>(null);
  const cardTabRef = useRef<HTMLButtonElement>(null);
  const rulingsTabRef = useRef<HTMLButtonElement>(null);

  const loadedCard = cardQuery.data ?? null;
  const card =
    loadedCard && pendingPrinting && pendingPrinting.id !== loadedCard.id
      ? {
          ...loadedCard,
          id: pendingPrinting.id,
          set_name: pendingPrinting.set_name,
          set_code: pendingPrinting.set_code,
          collector_number: pendingPrinting.collector_number,
          released_at: pendingPrinting.released_at,
          rarity: pendingPrinting.rarity,
          image_url: pendingPrinting.image_url,
        }
      : loadedCard;
  const layout = card?.layout?.toLowerCase() ?? null;
  const faces = card?.card_faces ?? [];
  const isMultiFace = faces.length > 1;
  const sameSideMultipart =
    layout !== null && ['split', 'adventure', 'prepare'].includes(layout);
  const canFlip = isMultiFace && !sameSideMultipart;
  const showAllFaces = sameSideMultipart || layout === 'modal_dfc';
  const activeFace = faces[faceIndex] ?? faces[0] ?? null;
  const heroFace =
    pendingPrinting && faceIndex === 0 && activeFace
      ? { ...activeFace, image_url: pendingPrinting.image_url }
      : activeFace;
  const displayType = activeFace?.type_line ?? card?.type_line ?? '';
  const displayText = activeFace?.oracle_text ?? card?.card_text ?? '';
  const displayPower = activeFace?.power ?? card?.power;
  const displayToughness = activeFace?.toughness ?? card?.toughness;
  const colorIdentity = card?.color_identity?.trim() ?? '';
  const colorIdentityValue = colorIdentity
    ? Array.from(colorIdentity)
        .map((color) => `{${color}}`)
        .join('')
    : '';
  const colorIdentityNames = colorIdentity
    ? Array.from(colorIdentity)
        .map((color) => t(`mana.${color}`))
        .join(', ')
    : '';
  const setMeta = [
    card?.set_code?.toUpperCase(),
    card?.collector_number ? `#${card.collector_number}` : null,
    card?.released_at?.slice(0, 4),
  ]
    .filter(Boolean)
    .join(' · ');
  const hasRulings = (rulings.data?.length ?? 0) > 0;
  const loyalty = isMultiFace ? null : (activeFace?.loyalty ?? card?.loyalty ?? null);
  const defense = isMultiFace ? null : (activeFace?.defense ?? null);
  const loyaltyValue = loyalty?.trim() ? loyalty : null;
  const defenseValue = defense?.trim() ? defense : null;
  const isSplit = layout === 'split';
  const sortedLegalities = legalities.data
    ? [...legalities.data].sort(
        (a, b) =>
          LEGALITY_ORDER[a.status] - LEGALITY_ORDER[b.status] ||
          a.format_name.localeCompare(b.format_name),
      )
    : [];
  const faceBlocks = showAllFaces ? faces : activeFace ? [activeFace] : [];

  useEffect(() => {
    if (navigationType === 'REPLACE') return;
    setPendingPrinting(null);
    setFaceIndex(0);
    setTab('card');
    window.scrollTo({ top: 0, behavior: 'auto' });
  }, [cardId, navigationType]);

  useEffect(() => {
    if (pendingPrinting && cardQuery.data?.id === pendingPrinting.id) {
      setPendingPrinting(null);
    }
  }, [cardQuery.data, pendingPrinting]);

  useEffect(() => {
    if (tab === 'rulings' && !hasRulings) setTab('card');
  }, [hasRulings, tab]);

  useEffect(() => {
    if (!card) return;
    document.title = `${card.card_name} · ${t('common.appName')}`;
    return () => {
      document.title = t('common.appName');
    };
  }, [card, t]);

  const goBack = () => {
    if (location.key !== 'default') navigate(-1);
    else navigate('/');
  };

  const selectTab = (next: TabKey) => {
    setTab(next);
    const target = next === 'card' ? cardTabRef.current : rulingsTabRef.current;
    target?.focus();
  };

  const onTabKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (!hasRulings) return;
    if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
      event.preventDefault();
      selectTab(tab === 'card' ? 'rulings' : 'card');
    } else if (event.key === 'Home') {
      event.preventDefault();
      selectTab('card');
    } else if (event.key === 'End') {
      event.preventDefault();
      selectTab('rulings');
    }
  };

  const backButton = (
    <button className={`button ghost ${styles.back}`} type="button" onClick={goBack}>
      <span aria-hidden="true">←</span> {t('cardPage.back')}
    </button>
  );

  if (cardId == null || (cardQuery.isError && isNotFound(cardQuery.error))) {
    return (
      <section className={`page ${styles.cardPage}`}>
        <div className={styles.topbar}>{backButton}</div>
        <div className={styles.state}>
          <p className="eyebrow">{t('cardPage.eyebrow')}</p>
          <h1>{t('cardPage.notFoundTitle')}</h1>
          <p className="lede">{t('cardPage.notFoundText')}</p>
          <div className={styles.stateActions}>
            <Link className="button primary" to="/explore">
              {t('cardPage.backToExplore')}
            </Link>
            <Link className="button" to="/">
              {t('common.backHome')}
            </Link>
          </div>
        </div>
      </section>
    );
  }

  if (cardQuery.isPending) {
    return (
      <section className={`page ${styles.cardPage}`}>
        <div className={styles.topbar}>{backButton}</div>
        <CardPageSkeleton />
      </section>
    );
  }

  if (cardQuery.isError || !card) {
    return (
      <section className={`page ${styles.cardPage}`}>
        <div className={styles.topbar}>{backButton}</div>
        <div className={styles.state}>
          <p className="eyebrow">{t('cardPage.eyebrow')}</p>
          <h1>{t('cardPage.errorTitle')}</h1>
          <FormAlert tone="error">{messageFor(cardQuery.error)}</FormAlert>
          <div className={styles.stateActions}>
            <button className="button primary" type="button" onClick={() => cardQuery.refetch()}>
              {t('common.retry')}
            </button>
            <Link className="button" to="/">
              {t('common.backHome')}
            </Link>
          </div>
        </div>
      </section>
    );
  }

  const cardContent = (
    <>
      <CardTagsBlock
        cardId={cardId}
        identity={cardQuery.data?.oracle_id ?? cardId}
      />

      <section className={styles.section} aria-labelledby={`${headingId}-rules`}>
        <h2 className={styles.sectionTitle} id={`${headingId}-rules`}>
          {t('cardPage.rules')}
        </h2>
        {isMultiFace ? (
          <>
            <div className={styles.faceList}>
              {faceBlocks.map((block, index) => (
                <FaceDetails
                  key={block.face_index}
                  face={block}
                  active={showAllFaces && layout === 'modal_dfc' && index === faceIndex}
                  showActive={layout === 'modal_dfc'}
                />
              ))}
            </div>
            {card.flavor_text ? <p className={styles.flavor}>{card.flavor_text}</p> : null}
          </>
        ) : displayText ? (
          <p className={styles.rules}>
            <ManaText value={displayText} />
          </p>
        ) : (
          <p className={styles.note}>{t('cardPage.noText')}</p>
        )}
        {!isMultiFace && displayPower && displayToughness ? (
          <p className={styles.stats}>
            {displayPower}/{displayToughness}
          </p>
        ) : null}
        {!isMultiFace && card.flavor_text ? (
          <p className={styles.flavor}>{card.flavor_text}</p>
        ) : null}
      </section>

      <CardPrintings card={card} onPrintingSelect={setPendingPrinting} />

      <section className={styles.section} aria-labelledby={`${headingId}-legalities`}>
        <h2 className={styles.sectionTitle} id={`${headingId}-legalities`}>
          {t('cardPage.legalities')}
        </h2>
        {legalities.isPending ? (
          <p className={styles.note} role="status">
            {t('common.loading')}
          </p>
        ) : legalities.isError ? (
          <div className={styles.inlineError}>
            <FormAlert tone="error">{messageFor(legalities.error)}</FormAlert>
            <button className="button" type="button" onClick={() => legalities.refetch()}>
              {t('common.retry')}
            </button>
          </div>
        ) : sortedLegalities.length === 0 ? (
          <p className={styles.note}>{t('cardPage.noLegalities')}</p>
        ) : (
          <ul className={styles.legalityList}>
            {sortedLegalities.map((item) => {
              const meta = LEGALITY_META[item.status];
              return (
                <li key={item.format_id} className={`${styles.legalityItem} ${meta.className}`}>
                  <span className={styles.legalityFormat}>{item.format_name}</span>
                  <span className={styles.legalityStatus}>
                    <span aria-hidden="true">{meta.icon}</span> {t(`legality.${item.status}`)}
                  </span>
                </li>
              );
            })}
          </ul>
        )}
      </section>

      {rulings.isError ? (
        <div className={styles.inlineError}>
          <FormAlert tone="error">{t('cardPage.rulingsError')}</FormAlert>
          <button className="button" type="button" onClick={() => rulings.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : null}
    </>
  );

  const rulingsContent = (
    <ul className={styles.rulingList}>
      {(rulings.data ?? []).map((ruling, index) => (
        <li key={`${ruling.published_at}-${index}`} className={styles.ruling}>
          <p className={styles.rulingMeta}>
            <time dateTime={ruling.published_at}>
              {formatDate(ruling.published_at, { dateStyle: 'medium' })}
            </time>
            <span aria-hidden="true"> · </span>
            <span className={styles.rulingSource}>{ruling.source}</span>
          </p>
          <p className={styles.rulingText}>{ruling.comment}</p>
        </li>
      ))}
    </ul>
  );

  return (
    <section className={`page ${styles.cardPage}`}>
      <div className={styles.topbar}>
        {backButton}
      </div>

      <div className={styles.layout}>
        <aside className={styles.media}>
          <div className={`${styles.artFrame} ${isSplit ? styles.artFrameSplit : ''}`}>
            <CardArtwork
              imageUrl={card.image_url}
              faceImageUrl={heroFace?.image_url}
              layout={card.layout}
              faceIndex={faceIndex}
              size="large"
              fullSplit={isSplit}
              alt={
                canFlip && activeFace
                  ? `${card.card_name} — ${activeFace.name}`
                  : card.card_name
              }
              fallbackLabel={card.card_name}
            />
            {canFlip && activeFace ? (
              <button
                className={styles.flipButton}
                type="button"
                aria-label={t('cardPage.flipTo', {
                  name: faces[(faceIndex + 1) % faces.length]?.name ?? '',
                })}
                title={t('cardPage.flipTo', {
                  name: faces[(faceIndex + 1) % faces.length]?.name ?? '',
                })}
                onClick={() => setFaceIndex((current) => (current + 1) % faces.length)}
              >
                <svg
                  className={styles.flipIcon}
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  aria-hidden="true"
                >
                  <path d="M4 8h11a4 4 0 0 1 4 4v1" />
                  <path d="m15 5 4 4-4 4" />
                  <path d="M20 16H9a4 4 0 0 1-4-4v-1" />
                  <path d="m9 19-4-4 4-4" />
                </svg>
              </button>
            ) : null}
          </div>
          {canFlip && activeFace ? (
            <p className={styles.faceCaption}>{activeFace.name}</p>
          ) : null}
          <p className={styles.printingLine}>
            {card.set_name ? (
              card.card_set != null ? (
                <Link className={styles.setLink} to={`/explore?set_id=${card.card_set}`}>
                  {card.set_name}
                </Link>
              ) : (
                card.set_name
              )
            ) : null}
            {card.set_name && setMeta ? ' · ' : null}
            {setMeta}
          </p>
        </aside>

        <div className={styles.body}>
          <header className={styles.head}>
            <h1 className={styles.title}>{card.card_name}</h1>
            {!isMultiFace ? <p className={styles.type}>{displayType}</p> : null}
            <div className={styles.metaRow}>
              {!isMultiFace ? <ManaCost value={activeFace?.mana_cost ?? card.mana_cost} /> : null}
              <span className={styles.rarity}>{t(`rarity.${card.rarity}`)}</span>
              <span className={styles.identity}>
                <span className={styles.identityLabel}>{t('cardPage.colorIdentity')}</span>
                {colorIdentityValue ? (
                  <ManaCost value={colorIdentityValue} ariaLabel={colorIdentityNames} />
                ) : (
                  <span className={styles.identityNone}>{t('cardPage.colorless')}</span>
                )}
              </span>
            </div>
            {loyaltyValue || defenseValue ? (
              <div className={styles.vitals}>
                {loyaltyValue ? (
                  <span className={styles.vital}>
                    <span className={styles.vitalLabel}>{t('cardPage.loyalty')}</span>
                    <span className={styles.vitalValue}>{loyaltyValue}</span>
                  </span>
                ) : null}
                {defenseValue ? (
                  <span className={styles.vital}>
                    <span className={styles.vitalLabel}>{t('cardPage.defense')}</span>
                    <span className={styles.vitalValue}>{defenseValue}</span>
                  </span>
                ) : null}
              </div>
            ) : null}
          </header>

          <AddToDeckPanel cardId={card.id ?? null} cardName={card.card_name} />
          <AddToCollectionPanel cardId={card.id ?? null} cardName={card.card_name} />

          {hasRulings ? (
            <>
              <div
                className={styles.tabs}
                role="tablist"
                aria-label={t('cardPage.tabsLabel')}
                onKeyDown={onTabKeyDown}
              >
                <button
                  ref={cardTabRef}
                  id={`${tabsId}-card-tab`}
                  type="button"
                  role="tab"
                  aria-selected={tab === 'card'}
                  aria-controls={`${tabsId}-card-panel`}
                  tabIndex={tab === 'card' ? 0 : -1}
                  onClick={() => setTab('card')}
                >
                  {t('cardPage.tabCard')}
                </button>
                <button
                  ref={rulingsTabRef}
                  id={`${tabsId}-rulings-tab`}
                  type="button"
                  role="tab"
                  aria-selected={tab === 'rulings'}
                  aria-controls={`${tabsId}-rulings-panel`}
                  tabIndex={tab === 'rulings' ? 0 : -1}
                  onClick={() => setTab('rulings')}
                >
                  {t('cardPage.tabRulings')}
                  <span className={styles.tabCount}>{rulings.data?.length}</span>
                </button>
              </div>

              {tab === 'card' ? (
                <div
                  className={styles.tabPanel}
                  id={`${tabsId}-card-panel`}
                  role="tabpanel"
                  aria-labelledby={`${tabsId}-card-tab`}
                  tabIndex={0}
                >
                  {cardContent}
                </div>
              ) : (
                <div
                  className={styles.tabPanel}
                  id={`${tabsId}-rulings-panel`}
                  role="tabpanel"
                  aria-labelledby={`${tabsId}-rulings-tab`}
                  tabIndex={0}
                >
                  {rulingsContent}
                </div>
              )}
            </>
          ) : (
            <div className={styles.tabPanel}>{cardContent}</div>
          )}
        </div>
      </div>
    </section>
  );
}
