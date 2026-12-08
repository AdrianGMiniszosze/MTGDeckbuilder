import { client, unwrap } from './client';
import type { components } from './schema';

export type Deck = components['schemas']['Deck'];
export type CompleteDeck = components['schemas']['CompleteDeck'];
export type DeckSummary = components['schemas']['DeckSummary'];
export type DeckSummaryListResponse = components['schemas']['DeckSummaryListResponse'];
export type DeckCardRequest = components['schemas']['DeckCardRequest'];
export type DeckSection = DeckCardRequest['section'];

export interface DeckSummaryOptions {
  userId?: number;
  formatId?: number;
  status?: 'draft' | 'published';
  pageSize?: number;
  pageNumber?: number;
}

/**
 * Lightweight deck list without card rows. Visibility and filters match
 * `GET /decks`; the owner's drafts need their token.
 */
export function listDeckSummaries(
  options: DeckSummaryOptions = {},
): Promise<DeckSummaryListResponse> {
  return client
    .GET('/decks/summaries', {
      params: {
        query: {
          user_id: options.userId,
          format: options.formatId,
          status: options.status,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
    })
    .then(unwrap);
}

/**
 * Draft decks of one user, without card rows. The card detail only adds to
 * drafts; it fetches the selected deck separately when it needs its contents.
 */
export function listDraftDecks(userId: number): Promise<DeckSummaryListResponse> {
  return listDeckSummaries({ userId, status: 'draft', pageSize: 100, pageNumber: 0 });
}

export function getDeck(deckId: number): Promise<CompleteDeck> {
  return client
    .GET('/decks/{id}', { params: { path: { id: deckId } } })
    .then(unwrap);
}

export function createDeck(body: Deck): Promise<Deck> {
  return client.POST('/decks', { body }).then(unwrap);
}

export function addCardToDeck(deckId: number, body: DeckCardRequest): Promise<Deck> {
  return client
    .POST('/decks/{id}/cards', {
      params: { path: { id: deckId } },
      body,
    })
    .then(unwrap);
}
