import { client, unwrap, unwrapVoid } from './client';
import type { components } from './schema';

export type Deck = components['schemas']['Deck'];
export type CompleteDeck = components['schemas']['CompleteDeck'];
export type DeckCard = components['schemas']['CardDeck'];
export type DeckIssue = components['schemas']['DeckIssue'];
export type DeckFinish = DeckCard['finish'];
export type DeckCardInput = Omit<DeckCardRequest, 'finish'> & { finish?: DeckFinish };
export type DeckSummary = components['schemas']['DeckSummary'];
export type DeckSummaryListResponse = components['schemas']['DeckSummaryListResponse'];
export type DeckCardRequest = components['schemas']['DeckCardRequest'];
export type DeckCardMoveRequest = components['schemas']['DeckCardMoveRequest'];
export type DeckCardQuantityRequest = components['schemas']['DeckCardQuantityRequest'];
export type DeckImportUrlRequest = components['schemas']['DeckImportUrlRequest'];
export type DeckImportUrlInput = Omit<DeckImportUrlRequest, 'dry_run'> & { dry_run?: boolean };
export type DeckShareLinkCreated = components['schemas']['DeckShareLinkCreated'];
export type DeckShareLinkMetadata = components['schemas']['DeckShareLinkMetadata'];
export type SharedDeck = components['schemas']['SharedDeck'];
export type SharedCard = components['schemas']['SharedCard'];
export type DeckSection = DeckCardRequest['section'];
export type DeckImportRequest = components['schemas']['DeckImportRequest'];
export type DeckImportResponse = components['schemas']['DeckImportResponse'];
export type DeckImportIssue = components['schemas']['DeckImportIssue'];

export type DeckValidationStatus = 'legal' | 'illegal' | 'unknown';

export interface DeckSummaryOptions {
  userId?: number;
  formatId?: number;
  status?: 'draft' | 'pending_review' | 'published';
  name?: string;
  hasIssues?: boolean;
  validationStatus?: DeckValidationStatus;
  includeValidation?: boolean;
  pageSize?: number;
  pageNumber?: number;
}

export type DeckSummaryFilters = Omit<
  DeckSummaryOptions,
  'userId' | 'pageSize' | 'pageNumber'
>;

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
          name: options.name?.trim() || undefined,
          has_issues: options.hasIssues,
          validation_status: options.validationStatus,
          include_validation: options.includeValidation,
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

/** Fetches every summary page for the library. */
export async function listAllDeckSummaries(
  userId: number,
  filters: DeckSummaryFilters = {},
): Promise<DeckSummary[]> {
  const first = await listDeckSummaries({
    ...filters,
    userId,
    pageSize: 100,
    pageNumber: 0,
  });
  const decks = [...first.decks];
  for (let page = 1; page < first.page_info.total_pages; page += 1) {
    const next = await listDeckSummaries({
      ...filters,
      userId,
      pageSize: 100,
      pageNumber: page,
    });
    decks.push(...next.decks);
  }
  return decks;
}

export type DeckValidation = components['schemas']['DeckValidation'];

export function getDeckValidation(deckId: number): Promise<DeckValidation> {
  return client
    .GET('/decks/{id}/validation', { params: { path: { id: deckId } } })
    .then(unwrap);
}

export function getDeck(deckId: number): Promise<CompleteDeck> {
  return client
    .GET('/decks/{id}', { params: { path: { id: deckId } } })
    .then(unwrap);
}

/** Optional optimistic-concurrency header; omitted keeps legacy last-write-wins. */
function versionHeaders(version?: number) {
  return version != null ? { 'If-Match': String(version) } : undefined;
}

export function createDeck(body: Deck): Promise<Deck> {
  return client.POST('/decks', { body }).then(unwrap);
}

export function updateDeck(deckId: number, body: Deck, version?: number): Promise<Deck> {
  return client
    .PUT('/decks/{id}', {
      params: { path: { id: deckId } },
      body,
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function setDeckCompanion(
  deckId: number,
  cardId: number | null,
  version?: number,
): Promise<Deck> {
  return client
    .PUT('/decks/{id}/companion', {
      params: { path: { id: deckId } },
      body: { card_id: cardId },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

/** `null` clears the manual choice and restores the derived cover. */
export function setDeckCover(
  deckId: number,
  cardId: number | null,
  version?: number,
): Promise<Deck> {
  return client
    .PUT('/decks/{id}/cover', {
      params: { path: { id: deckId } },
      body: { card_id: cardId },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function deleteDeck(deckId: number, version?: number): Promise<void> {
  return client
    .DELETE('/decks/{id}', {
      params: { path: { id: deckId } },
      headers: versionHeaders(version),
    })
    .then(unwrapVoid);
}

export function submitDeck(deckId: number, version?: number): Promise<Deck> {
  return client
    .POST('/decks/{id}/submit', {
      params: { path: { id: deckId } },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function reviewDeck(
  deckId: number,
  decision: 'approve' | 'reject',
  note?: string,
  version?: number,
): Promise<Deck> {
  return client
    .POST('/decks/{id}/review', {
      params: { path: { id: deckId } },
      body: { decision, note: note?.trim() || undefined },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function unpublishDeck(deckId: number, version?: number): Promise<Deck> {
  return client
    .POST('/decks/{id}/unpublish', {
      params: { path: { id: deckId } },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function importDeck(
  deckId: number,
  body: DeckImportRequest,
  version?: number,
): Promise<DeckImportResponse> {
  return client
    .POST('/decks/{id}/import', {
      params: { path: { id: deckId } },
      body,
      headers: versionHeaders(body.dry_run ? undefined : version),
    })
    .then(unwrap);
}

export function importDeckFromUrl(
  deckId: number,
  body: DeckImportUrlInput,
  version?: number,
): Promise<DeckImportResponse> {
  const dryRun = body.dry_run ?? false;
  return client
    .POST('/decks/{id}/import-url', {
      params: { path: { id: deckId } },
      body: { ...body, dry_run: dryRun },
      headers: versionHeaders(dryRun ? undefined : version),
    })
    .then(unwrap);
}

export function listDeckShareLinks(deckId: number): Promise<components['schemas']['DeckShareLinkListResponse']> {
  return client
    .GET('/decks/{id}/share-links', { params: { path: { id: deckId } } })
    .then(unwrap);
}

export function createDeckShareLink(
  deckId: number,
  expiresInDays = 30,
): Promise<DeckShareLinkCreated> {
  return client
    .POST('/decks/{id}/share-links', {
      params: { path: { id: deckId } },
      body: { expires_in_days: expiresInDays },
    })
    .then(unwrap);
}

export function revokeDeckShareLink(deckId: number, linkId: number): Promise<void> {
  return client
    .DELETE('/decks/{id}/share-links/{link_id}', {
      params: { path: { id: deckId, link_id: linkId } },
    })
    .then(unwrapVoid);
}

export function getSharedDeck(token: string): Promise<SharedDeck> {
  return client
    .GET('/shared/decks/{token}', { params: { path: { token } } })
    .then(unwrap);
}

export function copySharedDeck(token: string, deckName?: string): Promise<Deck> {
  return client
    .POST('/shared/decks/{token}/copy', {
      params: { path: { token } },
      body: { deck_name: deckName?.trim() || undefined },
    })
    .then(unwrap);
}

export function duplicateDeck(deckId: number, deckName?: string): Promise<Deck> {
  return client
    .POST('/decks/{id}/duplicate', {
      params: { path: { id: deckId } },
      // The backend requires a JSON body even when the copy name is omitted.
      body: { deck_name: deckName?.trim() || undefined },
    })
    .then(unwrap);
}

export function moveDeckToFolder(
  deckId: number,
  folderId: number | null,
  version?: number,
): Promise<Deck> {
  return client
    .PUT('/decks/{id}/folder', {
      params: { path: { id: deckId } },
      body: { folder_id: folderId },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function addCardToDeck(
  deckId: number,
  body: DeckCardInput,
  version?: number,
): Promise<Deck> {
  return client
    .POST('/decks/{id}/cards', {
      params: { path: { id: deckId } },
      body: { ...body, finish: body.finish ?? 'nonfoil' },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

export function removeCardFromDeck(
  deckId: number,
  cardId: number,
  quantity: number,
  section: DeckSection,
  finish: DeckFinish = 'nonfoil',
  version?: number,
): Promise<Deck> {
  return client
    .DELETE('/decks/{id}/cards/{card_id}', {
      params: {
        path: { id: deckId, card_id: cardId },
        query: { quantity, section, finish },
      },
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

/** Moves all or part of one row atomically, merging into an existing destination row. */
export function moveCardInDeck(
  deckId: number,
  body: DeckCardMoveRequest,
  version?: number,
): Promise<Deck> {
  return client
    .POST('/decks/{id}/cards/move', {
      params: { path: { id: deckId } },
      body,
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

/** Replaces the absolute quantity of one row; DELETE remains the only removal path. */
export function setCardQuantity(
  deckId: number,
  cardId: number,
  quantity: number,
  section: DeckSection,
  finish: DeckFinish = 'nonfoil',
  version?: number,
): Promise<Deck> {
  return client
    .PUT('/decks/{id}/cards/{card_id}', {
      params: {
        path: { id: deckId, card_id: cardId },
        query: { section, finish },
      },
      body: { quantity } satisfies DeckCardQuantityRequest,
      headers: versionHeaders(version),
    })
    .then(unwrap);
}

/**
 * The card endpoints answer with `Deck` rows, while the deck page reads a
 * `CompleteDeck`. Grouping the rows keeps the edit response usable without a
 * second GET, so the stepper appears as soon as the mutation resolves.
 */
export function completeDeckFrom(deck: Deck): CompleteDeck {
  const contents = deck.deck_contents ?? [];
  return {
    ...deck,
    main_board: contents.filter((card) => card.section === 'main'),
    side_board: contents.filter((card) => card.section === 'sideboard'),
    maybe_board: contents.filter((card) => card.section === 'maybeboard'),
  } as CompleteDeck;
}
