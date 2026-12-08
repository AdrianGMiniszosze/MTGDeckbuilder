import { client, unwrap } from './client';
import type { components } from './schema';

export type Card = components['schemas']['Card'];
export type CardFace = components['schemas']['CardFace'];
export type CardRarity = Card['rarity'];
export type CardSearchResponse = components['schemas']['CardSearchResponse'];
export type CardPrintingsResponse = components['schemas']['CardPrintingsResponse'];
export type CardPrinting = components['schemas']['CardPrinting'];
export type CardLegality = components['schemas']['CardLegality'];
export type CardRuling = components['schemas']['CardRuling'];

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
  pageSize?: number;
  pageNumber?: number;
}

/**
 * Name search. Results are printings (one row per set/printing), sorted by name,
 * so the caller must group by `oracle_id` when it wants unique cards.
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
