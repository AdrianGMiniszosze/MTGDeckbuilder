import { client, unwrap } from './client';
import type { components } from './schema';

export type SetListResponse = components['schemas']['SetListResponse'];

/**
 * Sets are returned newest first by the backend (null release dates last), so
 * the landing can take the first page as "recent sets" without sorting.
 */
export function listSets(pageSize = 20, pageNumber = 0): Promise<SetListResponse> {
  return client
    .GET('/sets', { params: { query: { pageSize, pageNumber } } })
    .then(unwrap);
}
