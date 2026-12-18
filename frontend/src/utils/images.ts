export type CardImageSize = 'small' | 'normal' | 'large';

/**
 * Scryfall serves every size from the same path. The contract stores the normal
 * image; lists use `small` and the detail hero `large`. Non-Scryfall URLs are
 * returned untouched.
 */
export function scryfallImageUrl(
  url: string | null | undefined,
  size: CardImageSize = 'normal',
): string | null {
  if (!url) return null;
  let parsed: URL;
  try {
    parsed = new URL(url);
  } catch {
    return url;
  }
  if (parsed.protocol !== 'https:' || parsed.hostname !== 'cards.scryfall.io') return url;
  return url.replace(/\/(small|normal|large)\//, `/${size}/`);
}
