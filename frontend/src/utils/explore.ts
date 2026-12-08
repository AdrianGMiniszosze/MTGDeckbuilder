import type { CardRarity, CardSortBy, SearchCardsOptions } from '../api/cards';

export const EXPLORE_PAGE_SIZES = [20, 40, 60] as const;
export type ExplorePageSize = (typeof EXPLORE_PAGE_SIZES)[number];

export const EXPLORE_RARITIES: readonly CardRarity[] = [
  'common',
  'uncommon',
  'rare',
  'mythic',
  'special',
  'bonus',
];

/** `set` is deliberately absent: it sorts by the internal numeric id. */
export const EXPLORE_SORTS = ['name', 'cmc', 'rarity', 'type', 'power', 'toughness'] as const;
export type ExploreSort = (typeof EXPLORE_SORTS)[number];

export const EXPLORE_COLORS = ['W', 'U', 'B', 'R', 'G'] as const;
export type ExploreColor = (typeof EXPLORE_COLORS)[number];

export type ExploreView = 'grid' | 'list';

export interface ExploreState {
  name: string;
  type: string;
  rarity: CardRarity | '';
  colors: string;
  cmcMin: string;
  cmcMax: string;
  setId: string;
  formatId: string;
  textContains: string;
  keywords: string;
  sortBy: ExploreSort;
  sortOrder: 'asc' | 'desc';
  page: number;
  pageSize: ExplorePageSize;
  view: ExploreView;
  filtersOpen: boolean;
}

/** The part of the state the filter form edits before the user applies it. */
export type ExploreFilterDraft = Pick<
  ExploreState,
  | 'type'
  | 'rarity'
  | 'colors'
  | 'cmcMin'
  | 'cmcMax'
  | 'setId'
  | 'formatId'
  | 'textContains'
  | 'keywords'
>;

export interface ReadonlySearchParams {
  get(name: string): string | null;
}

interface ScrollSnapshot {
  url: string;
  y: number;
}

const MAX_CMC = 20;

function cleanText(value: string | null, maxLength: number): string {
  return (value ?? '').trim().slice(0, maxLength);
}

function positiveInteger(value: string | null): string {
  if (!value) return '';
  const parsed = Number(value);
  return Number.isInteger(parsed) && parsed > 0 ? String(parsed) : '';
}

function boundedInteger(value: string | null): string {
  if (value === null || value.trim() === '') return '';
  const parsed = Number(value);
  return Number.isInteger(parsed) && parsed >= 0 && parsed <= MAX_CMC ? String(parsed) : '';
}

function pageNumber(value: string | null): number {
  const parsed = Number.parseInt(value ?? '', 10);
  return Number.isInteger(parsed) && parsed > 0 ? parsed : 0;
}

function pageSize(value: string | null): ExplorePageSize {
  const parsed = Number(value);
  return (EXPLORE_PAGE_SIZES as readonly number[]).includes(parsed)
    ? (parsed as ExplorePageSize)
    : 20;
}

function rarity(value: string | null): CardRarity | '' {
  const normalized = value?.trim().toLowerCase() ?? '';
  return (EXPLORE_RARITIES as readonly string[]).includes(normalized)
    ? (normalized as CardRarity)
    : '';
}

function sortBy(value: string | null): ExploreSort {
  const normalized = value?.trim().toLowerCase() ?? '';
  return (EXPLORE_SORTS as readonly string[]).includes(normalized)
    ? (normalized as ExploreSort)
    : 'name';
}

/** WUBRG order, one of each, invalid characters dropped. */
export function normalizeColors(value: string | null): string {
  const seen = new Set<string>();
  for (const char of (value ?? '').toUpperCase()) {
    if ((EXPLORE_COLORS as readonly string[]).includes(char)) seen.add(char);
  }
  return EXPLORE_COLORS.filter((color) => seen.has(color)).join('');
}

export function removeColor(colors: string, color: string): string {
  return normalizeColors(colors.replaceAll(color, ''));
}

/**
 * Reads the URL once. Unknown parameters disappear on the next write, and an
 * invalid value falls back to the default instead of failing the page.
 */
export function parseExploreState(params: ReadonlySearchParams): ExploreState {
  return {
    name: cleanText(params.get('name'), 200),
    type: cleanText(params.get('type'), 100),
    rarity: rarity(params.get('rarity')),
    colors: normalizeColors(params.get('colors')),
    cmcMin: boundedInteger(params.get('cmc_min')),
    cmcMax: boundedInteger(params.get('cmc_max')),
    // `set` is the legacy alias used by older links.
    setId: positiveInteger(params.get('set_id') ?? params.get('set')),
    formatId: positiveInteger(params.get('format_id')),
    textContains: cleanText(params.get('text_contains'), 500),
    keywords: cleanText(params.get('keywords'), 200),
    sortBy: sortBy(params.get('sort_by')),
    sortOrder: params.get('sort_order') === 'desc' ? 'desc' : 'asc',
    page: pageNumber(params.get('pagenumber')),
    pageSize: pageSize(params.get('pagesize')),
    view: params.get('view') === 'list' ? 'list' : 'grid',
    filtersOpen: params.get('filters') === 'open',
  };
}

/**
 * Serializes the state back to the URL. Defaults are omitted so shared links
 * stay short, and the names match the values the page hydrates from.
 */
export function writeExploreState(state: ExploreState): URLSearchParams {
  const params = new URLSearchParams();
  const setIf = (key: string, value: string) => {
    if (value) params.set(key, value);
  };

  setIf('name', state.name.trim());
  setIf('type', state.type.trim());
  setIf('rarity', state.rarity);
  setIf('colors', normalizeColors(state.colors));
  setIf('cmc_min', state.cmcMin);
  setIf('cmc_max', state.cmcMax);
  setIf('set_id', state.setId);
  setIf('format_id', state.formatId);
  setIf('text_contains', state.textContains.trim());
  setIf('keywords', state.keywords.trim());
  if (state.sortBy !== 'name') params.set('sort_by', state.sortBy);
  if (state.sortOrder === 'desc') params.set('sort_order', 'desc');
  if (state.page > 0) params.set('pagenumber', String(state.page));
  if (state.pageSize !== 20) params.set('pagesize', String(state.pageSize));
  if (state.view === 'list') params.set('view', 'list');
  if (state.filtersOpen) params.set('filters', 'open');

  return params;
}

/**
 * Maps the URL state to the search endpoint. Empty filters are omitted, the
 * explorer always asks for one row per oracle identity, and colour matching is
 * only loosened when colours are actually selected.
 */
export function toSearchOptions(state: ExploreState): SearchCardsOptions {
  return {
    name: state.name || undefined,
    type: state.type || undefined,
    rarity: state.rarity || undefined,
    colors: state.colors || undefined,
    colorsMatch: state.colors ? 'within' : undefined,
    cmcMin: state.cmcMin ? Number(state.cmcMin) : undefined,
    cmcMax: state.cmcMax ? Number(state.cmcMax) : undefined,
    setId: state.setId ? Number(state.setId) : undefined,
    formatId: state.formatId ? Number(state.formatId) : undefined,
    textContains: state.textContains || undefined,
    keywords: state.keywords || undefined,
    sortBy: (state.sortBy === 'name' ? undefined : state.sortBy) as CardSortBy | undefined,
    sortOrder: state.sortOrder === 'desc' ? 'desc' : undefined,
    unique: true,
    pageSize: state.pageSize,
    pageNumber: state.page,
  };
}

/** Colours count as one filter, CMC as one, regardless of how many inputs. */
export function countActiveFilters(state: ExploreState): number {
  return [
    state.name,
    state.type,
    state.rarity,
    state.colors,
    state.cmcMin || state.cmcMax,
    state.setId,
    state.formatId,
    state.textContains,
    state.keywords,
  ].filter(Boolean).length;
}

export function parseScrollSnapshot(raw: string | null): ScrollSnapshot | null {
  if (!raw) return null;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (parsed === null || typeof parsed !== 'object') return null;
    const { url, y } = parsed as Record<string, unknown>;
    if (typeof url !== 'string' || typeof y !== 'number') return null;
    if (!Number.isFinite(y) || y < 0) return null;
    return { url, y };
  } catch {
    return null;
  }
}
