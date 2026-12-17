import {
  useEffect,
  useRef,
  useState,
  type FormEvent,
} from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useSearchParams } from 'react-router';
import { searchCards, type Card, type CardRarity } from '../api/cards';
import { listFormats } from '../api/formats';
import { getSet } from '../api/sets';
import { CardArtwork } from '../components/CardArtwork';
import { FormAlert } from '../components/FormAlert';
import { ManaCost } from '../components/ManaCost';
import { Pagination } from '../components/Pagination';
import { SetCombobox } from '../components/SetCombobox';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { symbolFile } from '../mana/symbols';
import { displayManaCost } from '../utils/cards';
import {
  EXPLORE_COLORS,
  EXPLORE_PAGE_SIZES,
  EXPLORE_RARITIES,
  EXPLORE_SORTS,
  countActiveFilters,
  normalizeColors,
  parseExploreState,
  parseScrollSnapshot,
  removeColor,
  toSearchOptions,
  writeExploreState,
  type ExploreFilterDraft,
  type ExplorePageSize,
  type ExploreSort,
  type ExploreState,
} from '../utils/explore';
import styles from './ExplorePage.module.css';

const SCROLL_KEY = 'mtg.explore.scroll';
const SKELETON_COUNT = 12;
/** Real card types; the backend matches them against the English `type_line`. */
const CARD_TYPES = [
  'Creature',
  'Instant',
  'Sorcery',
  'Artifact',
  'Enchantment',
  'Land',
  'Planeswalker',
  'Battle',
];

const SORT_LABEL_KEY: Record<ExploreSort, string> = {
  name: 'explore.sortName',
  cmc: 'explore.sortCmc',
  rarity: 'explore.sortRarity',
  type: 'explore.sortType',
  power: 'explore.sortPower',
  toughness: 'explore.sortToughness',
};

const EMPTY_DRAFT: ExploreFilterDraft = {
  type: '',
  rarity: '',
  colors: '',
  cmcMin: '',
  cmcMax: '',
  setId: '',
  formatId: '',
  textContains: '',
  keywords: '',
};

function draftFrom(state: ExploreState): ExploreFilterDraft {
  return {
    type: state.type,
    rarity: state.rarity,
    colors: state.colors,
    cmcMin: state.cmcMin,
    cmcMax: state.cmcMax,
    setId: state.setId,
    formatId: state.formatId,
    textContains: state.textContains,
    keywords: state.keywords,
  };
}

const RARITY_CLASS: Record<string, string> = {
  common: styles.rarityCommon,
  uncommon: styles.rarityUncommon,
  rare: styles.rarityRare,
  mythic: styles.rarityMythic,
  special: styles.raritySpecial,
  bonus: styles.rarityBonus,
};

function RarityMark({ rarity }: { rarity: CardRarity }) {
  const { t } = useTranslation();
  return (
    <span className={`${styles.rarity} ${RARITY_CLASS[rarity] ?? ''}`}>
      <span className={styles.rarityIcon} aria-hidden="true">
        ◆
      </span>
      {t(`rarity.${rarity}`)}
    </span>
  );
}

/** Colour identity is not always the same as the mana cost: rules text counts. */
function ColorIdentity({ value }: { value?: string | null }) {
  const { t } = useTranslation();
  const colors = normalizeColors(value ?? '');
  const label = colors
    ? t('explore.colorIdentity', {
        colors: [...colors].map((color) => t(`mana.${color}`)).join(', '),
      })
    : t('explore.colorless');

  return (
    <span className={styles.listColors} role="img" aria-label={label} title={label}>
      {colors ? (
        [...colors].map((color) => {
          const file = symbolFile(color);
          if (!file) return null;
          return (
            <img
              key={color}
              src={`${import.meta.env.BASE_URL}symbols/${file}`}
              alt=""
              aria-hidden="true"
              loading="lazy"
            />
          );
        })
      ) : (
        <span className={styles.colorless} aria-hidden="true">
          —
        </span>
      )}
    </span>
  );
}

function powerToughness(card: Card): string {
  if (!card.power && !card.toughness) return '';
  return [card.power, card.toughness].filter(Boolean).join('/');
}

/** Split and Room cards scan as a landscape composite, not a portrait face. */
function isSplitCard(card: Card): boolean {
  const layout = card.layout?.toLowerCase();
  return layout === 'split' || layout === 'room';
}

function ResultsSkeleton({ count }: { count: number }) {
  return (
    <div className={styles.skeletonGrid} data-testid="results-skeleton" aria-hidden="true">
      {Array.from({ length: count }, (_, index) => (
        <div key={index} className={styles.skeletonCard}>
          <span className={`${styles.skeletonMedia} ${styles.skeleton}`} />
          <span className={`${styles.skeletonLine} ${styles.skeleton}`} />
          <span className={`${styles.skeletonLineShort} ${styles.skeleton}`} />
        </div>
      ))}
    </div>
  );
}

interface FilterPill {
  key: string;
  label: string;
  patch: Partial<ExploreState>;
}

export function ExplorePage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [params, setParams] = useSearchParams();
  const location = useLocation();

  const state = parseExploreState(params);
  const searchOptions = toSearchOptions(state);
  const activeCount = countActiveFilters(state);

  const [draft, setDraft] = useState<ExploreFilterDraft>(() => draftFrom(state));
  const triggerRef = useRef<HTMLButtonElement>(null);
  const panelRef = useRef<HTMLFormElement>(null);
  const paramsKey = params.toString();

  // Back/forward and external links reset the unsaved form to the applied URL.
  useEffect(() => {
    setDraft(draftFrom(parseExploreState(new URLSearchParams(paramsKey))));
  }, [paramsKey]);

  // The mobile sheet covers the page; lock the page scroll so only the sheet moves.
  useEffect(() => {
    if (!state.filtersOpen) return;
    const media = typeof window.matchMedia === 'function'
      ? window.matchMedia('(max-width: 720px)')
      : null;
    if (!media?.matches) return;
    const previous = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = previous;
    };
  }, [state.filtersOpen]);

  // Move focus into the disclosure so screen readers announce it and Tab starts
  // inside the panel; closing returns it to the trigger.
  useEffect(() => {
    if (state.filtersOpen) panelRef.current?.focus({ preventScroll: true });
  }, [state.filtersOpen]);

  // Escape closes the panel even when focus stayed on the trigger (click) or on
  // the page behind the mobile sheet. The set combobox stops the event first.
  useEffect(() => {
    if (!state.filtersOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      event.preventDefault();
      setParams((previous) => {
        const current = parseExploreState(previous);
        return writeExploreState({ ...current, filtersOpen: false });
      });
      requestAnimationFrame(() => triggerRef.current?.focus());
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [state.filtersOpen, setParams]);

  const result = useQuery({
    queryKey: ['explore', searchOptions],
    queryFn: ({ signal }) => searchCards(searchOptions, signal),
    placeholderData: keepPreviousData,
  });

  const formats = useQuery({
    queryKey: ['formats'],
    queryFn: listFormats,
    staleTime: 5 * 60_000,
  });
  const formatList = Array.isArray(formats.data) ? formats.data : [];

  const appliedSet = useQuery({
    queryKey: ['sets', 'detail', state.setId],
    queryFn: () => getSet(Number(state.setId)),
    enabled: Boolean(state.setId),
    staleTime: 5 * 60_000,
  });

  const draftSet = useQuery({
    queryKey: ['sets', 'detail', draft.setId],
    queryFn: () => getSet(Number(draft.setId)),
    enabled: Boolean(draft.setId),
    staleTime: 5 * 60_000,
  });

  // Returning from a card page restores the same result page and scroll offset.
  useEffect(() => {
    if (!result.isSuccess) return;
    let raw: string | null = null;
    try {
      raw = window.sessionStorage.getItem(SCROLL_KEY);
    } catch {
      return;
    }
    const snapshot = parseScrollSnapshot(raw);
    if (!snapshot) return;
    try {
      window.sessionStorage.removeItem(SCROLL_KEY);
    } catch {
      // Storage is optional; the restore still works for this render.
    }
    if (snapshot.url !== `${location.pathname}${location.search}`) return;
    window.scrollTo(0, snapshot.y);
  }, [result.isSuccess, result.dataUpdatedAt, location.pathname, location.search]);

  const saveScroll = () => {
    try {
      window.sessionStorage.setItem(
        SCROLL_KEY,
        JSON.stringify({
          url: `${location.pathname}${location.search}`,
          y: window.scrollY,
        }),
      );
    } catch {
      // Private modes can block storage; losing the offset is acceptable.
    }
  };

  const commit = (patch: Partial<ExploreState>) => {
    setParams(writeExploreState({ ...state, ...patch }));
  };

  const closeFilters = () => {
    commit({ filtersOpen: false });
    requestAnimationFrame(() => triggerRef.current?.focus());
  };

  const toggleFilters = () => {
    if (state.filtersOpen) closeFilters();
    else commit({ filtersOpen: true });
  };

  const apply = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setParams(writeExploreState({ ...state, ...draft, page: 0, filtersOpen: false }));
  };

  const clearDraft = () => setDraft({ ...EMPTY_DRAFT });

  const clearAll = () => {
    setDraft({ ...EMPTY_DRAFT });
    setParams(
      writeExploreState({ ...state, ...EMPTY_DRAFT, name: '', page: 0, filtersOpen: false }),
    );
  };

  const toggleColor = (color: string) => {
    setDraft((current) => ({
      ...current,
      colors: current.colors.includes(color)
        ? removeColor(current.colors, color)
        : normalizeColors(`${current.colors}${color}`),
    }));
  };

  const toggleOrder = () => {
    commit({ sortOrder: state.sortOrder === 'asc' ? 'desc' : 'asc', page: 0 });
  };

  const cards = result.data?.cards ?? [];
  const total = result.data?.total_count ?? 0;
  const pageInfo = result.data?.page_info;

  const pills: FilterPill[] = [];
  if (state.name) {
    pills.push({
      key: 'name',
      label: t('explore.pill', { label: t('explore.name'), value: state.name }),
      patch: { name: '' },
    });
  }
  if (state.type) {
    pills.push({
      key: 'type',
      label: t('explore.pill', { label: t('explore.type'), value: state.type }),
      patch: { type: '' },
    });
  }
  if (state.rarity) {
    pills.push({
      key: 'rarity',
      label: t('explore.pill', {
        label: t('explore.rarity'),
        value: t(`rarity.${state.rarity}`),
      }),
      patch: { rarity: '' },
    });
  }
  for (const color of EXPLORE_COLORS) {
    if (!state.colors.includes(color)) continue;
    pills.push({
      key: `color-${color}`,
      label: t(`mana.${color}`),
      patch: { colors: removeColor(state.colors, color) },
    });
  }
  if (state.cmcMin || state.cmcMax) {
    const label = state.cmcMin && state.cmcMax
      ? t('explore.cmcRange', { min: state.cmcMin, max: state.cmcMax })
      : state.cmcMin
        ? t('explore.cmcAtLeast', { min: state.cmcMin })
        : t('explore.cmcAtMost', { max: state.cmcMax });
    pills.push({ key: 'cmc', label, patch: { cmcMin: '', cmcMax: '' } });
  }
  if (state.setId) {
    pills.push({
      key: 'set',
      label: t('explore.pill', {
        label: t('explore.set'),
        value: appliedSet.data?.name ?? t('explore.setFilter', { id: state.setId }),
      }),
      patch: { setId: '' },
    });
  }
  if (state.formatId) {
    const name = formatList.find((format) => String(format.id) === state.formatId)?.format_name
      ?? state.formatId;
    pills.push({
      key: 'format',
      label: t('explore.pill', { label: t('explore.format'), value: name }),
      patch: { formatId: '' },
    });
  }
  if (state.textContains) {
    pills.push({
      key: 'text',
      label: t('explore.pill', { label: t('explore.text'), value: state.textContains }),
      patch: { textContains: '' },
    });
  }
  if (state.keywords) {
    pills.push({
      key: 'keywords',
      label: t('explore.pill', { label: t('explore.keywords'), value: state.keywords }),
      patch: { keywords: '' },
    });
  }

  return (
    <section className="page">
      <h1 className="sr-only">{t('explore.title')}</h1>

      <div className={styles.toolbar}>
          <button
            ref={triggerRef}
            className="button"
            type="button"
            aria-expanded={state.filtersOpen}
            aria-controls="explore-filters-panel"
            onClick={toggleFilters}
          >
            <span aria-hidden="true">☰</span>{' '}
            {activeCount > 0
              ? t('explore.filtersCount', { count: activeCount })
              : t('explore.filters')}
          </button>

          {pills.length > 0 ? (
            <div className="active-filters" role="group" aria-label={t('explore.activeFilters')}>
              <span>{t('explore.activeFilters')}</span>
              {pills.map((pill) => (
                <button
                  key={pill.key}
                  className={`filter-pill ${styles.removePill}`}
                  type="button"
                  title={t('explore.removeFilter', { value: pill.label })}
                  onClick={() => commit({ ...pill.patch, page: 0 })}
                >
                  <span className={styles.pillText}>{pill.label}</span>
                  <span className="sr-only">{t('explore.removeFilterHint')}</span>
                </button>
              ))}
              {pills.length > 1 ? (
                <button className="filter-pill" type="button" onClick={clearAll}>
                  {t('explore.clearAll')}
                </button>
              ) : null}
            </div>
          ) : null}
        </div>

      <div className={`${styles.body} ${state.filtersOpen ? styles.bodyWithFilters : ''}`}>
        {state.filtersOpen ? (
        <form
          ref={panelRef}
          id="explore-filters-panel"
          className={`panel ${styles.filters}`}
          role="search"
          aria-labelledby="explore-filters-title"
          tabIndex={-1}
          onSubmit={apply}
        >
          <div className={styles.panelHead}>
            <h2 id="explore-filters-title" className="sr-only">
              {t('explore.filters')}
            </h2>
            <button
              className={`button ghost ${styles.panelClose}`}
              type="button"
              aria-label={t('common.close')}
              title={t('common.close')}
              onClick={closeFilters}
            >
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path
                  d="M6 6l12 12M18 6L6 18"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="1.8"
                  strokeLinecap="round"
                />
              </svg>
            </button>
          </div>

          <div className="filter-field">
            <label className="filter-label" htmlFor="explore-type">
              {t('explore.type')}
            </label>
            <span className="field">
              <input
                id="explore-type"
                type="search"
                list="explore-type-suggestions"
                value={draft.type}
                maxLength={100}
                placeholder={t('explore.typePlaceholder')}
                aria-describedby="explore-type-hint"
                onChange={(event) => {
                  const value = event.target.value;
                  setDraft((current) => ({ ...current, type: value }));
                }}
              />
            </span>
            <span className={styles.hint} id="explore-type-hint">
              {t('explore.typeHint')}
            </span>
          </div>
          <datalist id="explore-type-suggestions">
            {CARD_TYPES.map((type) => (
              <option key={type} value={type} />
            ))}
          </datalist>

          <label className="filter-field" htmlFor="explore-rarity">
            <span className="filter-label">{t('explore.rarity')}</span>
            <span className="field">
              <select
                id="explore-rarity"
                value={draft.rarity}
                onChange={(event) => {
                  const value = event.target.value as CardRarity | '';
                  setDraft((current) => ({ ...current, rarity: value }));
                }}
              >
                <option value="">{t('explore.anyRarity')}</option>
                {EXPLORE_RARITIES.map((option) => (
                  <option key={option} value={option}>
                    {t(`rarity.${option}`)}
                  </option>
                ))}
              </select>
            </span>
          </label>

          <div className="filter-field">
            <span className="filter-label" id="explore-colors-label">
              {t('explore.colors')}
            </span>
            <div
              className="chips"
              role="group"
              aria-labelledby="explore-colors-label"
              aria-describedby="explore-colors-hint"
            >
              {EXPLORE_COLORS.map((color) => (
                <button
                  key={color}
                  className="chip"
                  type="button"
                  aria-pressed={draft.colors.includes(color)}
                  aria-label={t(`mana.${color}`)}
                  onClick={() => toggleColor(color)}
                >
                  <span aria-hidden="true">{color}</span>
                </button>
              ))}
            </div>
            <span className={styles.hint} id="explore-colors-hint">
              {t('explore.colorsHint')}
            </span>
          </div>

          <div className="filter-field">
            <span className="filter-label">{t('explore.cmc')}</span>
            <div className="filter-range">
              <label className={styles.rangeLabel} htmlFor="explore-cmc-min">
                {t('explore.cmcMin')}
              </label>
              <span className="field">
                <input
                  id="explore-cmc-min"
                  type="number"
                  inputMode="numeric"
                  min={0}
                  max={20}
                  value={draft.cmcMin}
                  onChange={(event) => {
                    const value = event.target.value;
                    setDraft((current) => ({ ...current, cmcMin: value }));
                  }}
                />
              </span>
              <label className={styles.rangeLabel} htmlFor="explore-cmc-max">
                {t('explore.cmcMax')}
              </label>
              <span className="field">
                <input
                  id="explore-cmc-max"
                  type="number"
                  inputMode="numeric"
                  min={0}
                  max={20}
                  value={draft.cmcMax}
                  onChange={(event) => {
                    const value = event.target.value;
                    setDraft((current) => ({ ...current, cmcMax: value }));
                  }}
                />
              </span>
            </div>
          </div>

          <div className="filter-field">
            <label className="filter-label" htmlFor="explore-set">
              {t('explore.set')}
            </label>
            <SetCombobox
              id="explore-set"
              value={draft.setId}
              selectedLabel={draftSet.data?.name}
              onChange={(setId) => setDraft((current) => ({ ...current, setId }))}
            />
          </div>

          <label className="filter-field" htmlFor="explore-format">
            <span className="filter-label">{t('explore.format')}</span>
            <span className="field">
              <select
                id="explore-format"
                value={draft.formatId}
                onChange={(event) => {
                  const value = event.target.value;
                  setDraft((current) => ({ ...current, formatId: value }));
                }}
              >
                <option value="">{t('explore.anyFormat')}</option>
                {formatList.map((format) => (
                  <option key={format.id} value={format.id}>
                    {format.format_name}
                  </option>
                ))}
              </select>
            </span>
          </label>

          <div className={`filter-field ${styles.textField}`}>
            <label className="filter-label" htmlFor="explore-text">
              {t('explore.text')}
            </label>
            <span className="field">
              <input
                id="explore-text"
                type="search"
                value={draft.textContains}
                maxLength={500}
                placeholder={t('explore.textPlaceholder')}
                aria-describedby="explore-text-hint"
                onChange={(event) => {
                  const value = event.target.value;
                  setDraft((current) => ({ ...current, textContains: value }));
                }}
              />
            </span>
            <span className={styles.hint} id="explore-text-hint">
              {t('explore.textHint')}
            </span>
          </div>

          <label className={`filter-field ${styles.keywordsField}`} htmlFor="explore-keywords">
            <span className="filter-label">{t('explore.keywords')}</span>
            <span className="field">
              <input
                id="explore-keywords"
                type="search"
                value={draft.keywords}
                maxLength={200}
                placeholder={t('explore.keywordsPlaceholder')}
                onChange={(event) => {
                  const value = event.target.value;
                  setDraft((current) => ({ ...current, keywords: value }));
                }}
              />
            </span>
          </label>

          <div className={styles.formActions}>
            <button className="button primary" type="submit">
              {t('explore.apply')}
            </button>
            <button className="button ghost" type="button" onClick={clearDraft}>
              {t('explore.clear')}
            </button>
          </div>
        </form>
      ) : null}

        <div className={styles.resultsColumn}>
          <div className="results-meta">
        <p className="results-count">
          <strong>{t('explore.results', { total })}</strong>
        </p>
        <div className="results-controls">
          <div className="segmented-control" role="group" aria-label={t('explore.view')}>
            <button
              className="icon-button"
              type="button"
              aria-pressed={state.view === 'grid'}
              aria-label={t('explore.gridView')}
              onClick={() => commit({ view: 'grid' })}
            >
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z" fill="none" stroke="currentColor" strokeWidth="1.8" />
              </svg>
            </button>
            <button
              className="icon-button"
              type="button"
              aria-pressed={state.view === 'list'}
              aria-label={t('explore.listView')}
              onClick={() => commit({ view: 'list' })}
            >
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M5 6h14M5 12h14M5 18h14" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
              </svg>
            </button>
          </div>

          <label className={styles.compact}>
            <span className="sr-only">{t('explore.sortLabel')}</span>
            <span className="field">
              <select
                id="explore-sort"
                value={state.sortBy}
                onChange={(event) => {
                  const value = event.target.value as ExploreSort;
                  commit({ sortBy: value, page: 0 });
                }}
              >
                {EXPLORE_SORTS.map((option) => (
                  <option key={option} value={option}>
                    {t(SORT_LABEL_KEY[option])}
                  </option>
                ))}
              </select>
            </span>
          </label>

          <button
            className="button ghost"
            type="button"
            title={t('explore.switchOrder')}
            onClick={toggleOrder}
          >
            <span aria-hidden="true">{state.sortOrder === 'asc' ? '↑' : '↓'}</span>{' '}
            <span className={styles.orderText}>
              {t(state.sortOrder === 'asc' ? 'explore.ascending' : 'explore.descending')}
            </span>
            <span className="sr-only">{t('explore.switchOrder')}</span>
          </button>

          <label className={styles.compact}>
            <span className="sr-only">{t('explore.pageSize')}</span>
            <span className="field">
              <select
                id="explore-page-size"
                value={state.pageSize}
                onChange={(event) => {
                  const value = Number(event.target.value) as ExplorePageSize;
                  commit({ pageSize: value, page: 0 });
                }}
              >
                {EXPLORE_PAGE_SIZES.map((size) => (
                  <option key={size} value={size}>
                    {t('explore.perPage', { count: size })}
                  </option>
                ))}
              </select>
            </span>
          </label>
        </div>
      </div>

      {result.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(result.error)}</FormAlert>
          <button className="button" type="button" onClick={() => result.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : result.isPending ? (
        <div aria-busy="true">
          <span className="sr-only" role="status">
            {t('explore.loading')}
          </span>
          <ResultsSkeleton count={Math.min(state.pageSize, SKELETON_COUNT)} />
        </div>
      ) : cards.length === 0 ? (
        <div className={`panel panel-inner ${styles.empty}`}>
          <h2>{t('explore.emptyTitle')}</h2>
          <p className="lede">{t('explore.emptyText')}</p>
          {activeCount > 0 ? (
            <button className="button" type="button" onClick={clearAll}>
              {t('explore.clear')}
            </button>
          ) : null}
        </div>
      ) : (
        <section aria-labelledby="explore-results-title" aria-busy={result.isFetching}>
          <h2 className="sr-only" id="explore-results-title">
            {t('explore.resultsTitle')}
          </h2>
          {result.isFetching ? (
            <span className="sr-only" role="status">
              {t('explore.updating')}
            </span>
          ) : null}

          {state.view === 'grid' ? (
            <ul className="card-grid" role="list">
              {cards.map((card) => {
                if (card.id == null) return null;
                const pt = powerToughness(card);
                return (
                  <li key={card.id}>
                    <article className="card">
                      <Link
                        className="card-open"
                        to={`/cards/${card.id}`}
                        aria-label={t('explore.openCard', { name: card.card_name })}
                        onClick={saveScroll}
                      />
                      <div className={`${styles.media} ${isSplitCard(card) ? styles.mediaSplit : ''}`}>
                        <CardArtwork
                          imageUrl={card.image_url}
                          layout={card.layout}
                          size="normal"
                          alt=""
                          fallbackLabel={card.card_name}
                          fullSplit
                        />
                      </div>
                      <h2>{card.card_name}</h2>
                      <p className="card-meta">
                        <ManaCost value={displayManaCost(card)} />
                        {pt ? (
                          <span className="pt" aria-label={t('explore.powerToughness', { value: pt })}>
                            {pt}
                          </span>
                        ) : null}
                      </p>
                      <p className={styles.cardSub}>
                        <RarityMark rarity={card.rarity} />
                        <span className="code-tag">{card.set_code?.toUpperCase() ?? ''}</span>
                      </p>
                      <p className={styles.cardType}>{card.type_line}</p>
                    </article>
                  </li>
                );
              })}
            </ul>
          ) : (
            <div className="card-table-list" data-testid="explore-list">
              <div className={styles.listHead} aria-hidden="true">
                <span />
                <span>{t('explore.columnCard')}</span>
                <span>{t('explore.columnType')}</span>
                <span className={styles.colorHead}>{t('explore.columnColor')}</span>
                <span>{t('explore.columnSet')}</span>
                <span>{t('explore.columnRarity')}</span>
              </div>
              {cards.map((card) => {
                if (card.id == null) return null;
                const pt = powerToughness(card);
                return (
                  <Link
                    key={card.id}
                    className={styles.listRow}
                    to={`/cards/${card.id}`}
                    onClick={saveScroll}
                  >
                    <span className={styles.listThumb}>
                      <CardArtwork
                        imageUrl={card.image_url}
                        layout={card.layout}
                        size="small"
                        alt=""
                        fallbackLabel={card.card_name}
                      />
                    </span>
                    <span className={styles.listBody}>
                      <span className={styles.listName}>
                        <strong title={card.card_name}>{card.card_name}</strong>
                        <ManaCost value={displayManaCost(card)} />
                      </span>
                      <span className={styles.listType}>
                        <span className={styles.typeText} title={card.type_line}>
                          {card.type_line}
                        </span>
                        {pt ? (
                          <span
                            className={styles.pt}
                            aria-label={t('explore.powerToughness', { value: pt })}
                          >
                            {pt}
                          </span>
                        ) : null}
                      </span>
                      <ColorIdentity value={card.color_identity} />
                      <span className={styles.listSet} title={card.set_name ?? undefined}>
                        <span className="code-tag">{card.set_code?.toUpperCase() ?? ''}</span>
                        {card.collector_number ? (
                          <span className={styles.collector}>#{card.collector_number}</span>
                        ) : null}
                      </span>
                      <span className={styles.listRarity}>
                        <RarityMark rarity={card.rarity} />
                      </span>
                    </span>
                  </Link>
                );
              })}
            </div>
          )}

          {pageInfo && pageInfo.total_pages > 1 ? (
            <Pagination
              pageInfo={pageInfo}
              onPageChange={(page) => commit({ page })}
              disabled={result.isFetching}
            />
          ) : null}
        </section>
      )}
        </div>
      </div>
    </section>
  );
}
