import { client, unwrap } from './client';
import type { components } from './schema';

export type CardFormat = components['schemas']['Format'];

/** Formats are a small seeded catalogue; the endpoint is not paginated. */
export function listFormats(): Promise<CardFormat[]> {
  return client.GET('/formats').then(unwrap);
}
