import { client, unwrap } from './client';
import type { components } from './schema';

export type Card = components['schemas']['Card'];
export type CardFace = components['schemas']['CardFace'];
export type CardRarity = Card['rarity'];
export type CardSortBy = 'name' | 'cmc' | 'rarity' | 'type' | 'power' | 'toughness' | 'set';
export type CardSearchResponse = components['schemas']['CardSearchResponse'];
export type CardPrintingsResponse = components['schemas']['CardPrintingsResponse'];
export type CardPrinting = components['schemas']['CardPrinting'];
export type CardLegality = components['schemas']['CardLegality'];
export type CardRuling = components['schemas']['CardRuling'];
export type PublicCanonicalCardTag = components['schemas']['PublicCanonicalCardTag'];

export interface RandomCardsOptions {
  count?: number;
  rarity?: CardRarity;
  type?: string;
  formatId?: number;
}

/**
 * Random cards, optionally filtered. Public endpoint: the landing showcase uses
 * it before the visitor signs in.
 */
export function getRandomCards(options: RandomCardsOptions = {}): Promise<Card[]> {
  return client
    .GET('/cards/random', {
      params: {
        query: {
          count: options.count,
          rarity: options.rarity,
          type: options.type,
          format_id: options.formatId,
        },
      },
    })
    .then(unwrap);
}

export interface SearchCardsOptions {
  name?: string;
  type?: string;
  rarity?: CardRarity;
  colors?: string;
  /** `within` keeps cards whose identity is a subset of `colors`. */
  colorsMatch?: 'exact' | 'within';
  cmcMin?: number;
  cmcMax?: number;
  powerMin?: string;
  powerMax?: string;
  toughnessMin?: string;
  toughnessMax?: string;
  setId?: number;
  formatId?: number;
  textContains?: string;
  keywords?: string;
  isFoil?: boolean;
  isPromo?: boolean;
  language?: string;
  includeObsolete?: boolean;
  sortBy?: CardSortBy;
  sortOrder?: 'asc' | 'desc';
  unique?: boolean;
  /** Keep only cards that can be a commander (legendary creatures, commander text, Backgrounds). */
  commanderOnly?: boolean;
  pageSize?: number;
  pageNumber?: number;
}

/**
 * Card search. With `unique` the backend returns one newest printing per
 * oracle identity; without it every printing is a row.
 */
export function searchCards(
  options: SearchCardsOptions,
  signal?: AbortSignal,
): Promise<CardSearchResponse> {
  return client
    .GET('/cards/search', {
      params: {
        query: {
          name: options.name,
          type: options.type,
          rarity: options.rarity,
          colors: options.colors,
          colors_match: options.colorsMatch,
          cmc_min: options.cmcMin,
          cmc_max: options.cmcMax,
          power_min: options.powerMin,
          power_max: options.powerMax,
          toughness_min: options.toughnessMin,
          toughness_max: options.toughnessMax,
          set_id: options.setId,
          format_id: options.formatId,
          text_contains: options.textContains,
          keywords: options.keywords,
          is_foil: options.isFoil,
          is_promo: options.isPromo,
          language: options.language,
          include_obsolete: options.includeObsolete,
          sort_by: options.sortBy,
          sort_order: options.sortOrder,
          unique: options.unique,
          commander_only: options.commanderOnly,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
      signal,
    })
    .then(unwrap);
}

export function getCard(id: number): Promise<Card> {
  return client.GET('/cards/{id}', { params: { path: { id } } }).then(unwrap);
}

export function getCardLegalities(id: number): Promise<CardLegality[]> {
  return client.GET('/cards/{id}/legalities', { params: { path: { id } } }).then(unwrap);
}

export function getCardRulings(id: number): Promise<CardRuling[]> {
  return client.GET('/cards/{id}/rulings', { params: { path: { id } } }).then(unwrap);
}

export function getCardTags(id: number): Promise<PublicCanonicalCardTag[]> {
  return client.GET('/cards/{id}/tags', { params: { path: { id } } }).then(unwrap);
}

export interface CardPrintingsOptions {
  pageSize?: number;
  pageNumber?: number;
  /** Set name, set code or collector number (case-insensitive). */
  q?: string;
}

export function getCardPrintings(
  id: number,
  options: CardPrintingsOptions = {},
): Promise<CardPrintingsResponse> {
  return client
    .GET('/cards/{id}/printings', {
      params: {
        path: { id },
        query: {
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
          q: options.q,
        },
      },
    })
    .then(unwrap);
}
