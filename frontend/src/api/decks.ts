import { client, unwrap } from './client';
import type { components } from './schema';

export type Deck = components['schemas']['Deck'];
export type CompleteDeck = components['schemas']['CompleteDeck'];
export type DeckSummary = components['schemas']['DeckSummary'];
export type DeckSummaryListResponse = components['schemas']['DeckSummaryListResponse'];
export type DeckCopyRequest = components['schemas']['DeckCopyRequest'];
export type DeckFolderRequest = components['schemas']['DeckFolderRequest'];
export type Folder = components['schemas']['Folder'];
export type FolderRequest = components['schemas']['FolderRequest'];
export type FolderRenameRequest = components['schemas']['FolderRenameRequest'];
export type DeckCardRequest = components['schemas']['DeckCardRequest'];
export type DeckSection = DeckCardRequest['section'];

/**
 * Draft decks of one user, without card rows. The card detail only adds to
 * drafts; it fetches the selected deck separately when it needs its contents.
 */
export function listDraftDecks(userId: number): Promise<DeckSummaryListResponse> {
  return client
    .GET('/decks/summaries', {
      params: {
        query: {
          user_id: userId,
          status: 'draft',
          pagesize: 100,
          pagenumber: 0,
        },
      },
    })
    .then(unwrap);
}

export function getDeck(deckId: number): Promise<CompleteDeck> {
  return client
    .GET('/decks/{id}', { params: { path: { id: deckId } } })
    .then(unwrap);
}

export function addCardToDeck(deckId: number, body: DeckCardRequest): Promise<Deck> {
  return client
    .POST('/decks/{id}/cards', {
      params: { path: { id: deckId } },
      body,
    })
    .then(unwrap);
}
