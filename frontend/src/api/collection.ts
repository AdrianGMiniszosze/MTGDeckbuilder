import { client, unwrap, unwrapVoid } from './client';
import type { components } from './schema';

export type CollectionEntry = components['schemas']['CollectionEntry'];
export type CollectionEntryRequest = components['schemas']['CollectionEntryRequest'];
export type CollectionListResponse = components['schemas']['CollectionListResponse'];
export type CollectionSort = 'name' | 'set' | 'rarity' | 'quantity' | 'updated_at';
export type CollectionDirection = 'asc' | 'desc';

export interface CollectionOptions {
  pageSize?: number;
  pageNumber?: number;
  search?: string;
  set?: string;
  rarity?: CollectionEntry['rarity'];
  finish?: CollectionEntry['finish'];
  condition?: CollectionEntry['condition'];
  language?: string;
  sort?: CollectionSort;
  direction?: CollectionDirection;
}

/** The authenticated user's private inventory; owner comes from the token. */
export function listCollection(options: CollectionOptions = {}): Promise<CollectionListResponse> {
  return client
    .GET('/collection', {
      params: {
        query: {
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
          search: options.search,
          set: options.set,
          rarity: options.rarity,
          finish: options.finish,
          condition: options.condition,
          language: options.language,
          sort: options.sort,
          direction: options.direction,
        },
      },
    })
    .then(unwrap);
}

export function addCollectionEntry(body: CollectionEntryRequest): Promise<CollectionEntry> {
  return client.POST('/collection', { body }).then(unwrap);
}

export function updateCollectionEntry(
  entryId: number,
  quantity: number,
): Promise<CollectionEntry> {
  return client
    .PUT('/collection/{id}', {
      params: { path: { id: entryId } },
      body: { quantity },
    })
    .then(unwrap);
}

export function deleteCollectionEntry(entryId: number): Promise<void> {
  return client.DELETE('/collection/{id}', { params: { path: { id: entryId } } }).then(unwrapVoid);
}
