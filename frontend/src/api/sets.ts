import { client, unwrap } from './client';
import type { components } from './schema';

export type CardSet = components['schemas']['Set'];

/**
 * Sets are returned newest first by the backend (null release dates last), so
 * the landing can take the first page as "recent sets" without sorting.
 */
export function listSets(pageSize = 20, pageNumber = 0): Promise<CardSet[]> {
  return client
    .GET('/sets', { params: { query: { pageSize, pageNumber } } })
    .then(unwrap);
}
