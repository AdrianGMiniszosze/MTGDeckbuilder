import { client, unwrap } from './client';
import type { components } from './schema';

export type SetListResponse = components['schemas']['SetListResponse'];
export type CardSet = components['schemas']['Set'];

/**
 * Sets are returned newest first by the backend (null release dates last), so
 * the landing can take the first page as "recent sets" without sorting.
 */
export function listSets(
  pageSize = 20,
  pageNumber = 0,
  q?: string,
): Promise<SetListResponse> {
  return client
    .GET('/sets', { params: { query: { pageSize, pageNumber, q: q?.trim() || undefined } } })
    .then(unwrap);
}

export function getSet(id: number): Promise<CardSet> {
  return client.GET('/sets/{id}', { params: { path: { id } } }).then(unwrap);
}
