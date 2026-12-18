import { describe, expect, it } from 'vitest';
import { scryfallImageUrl } from './images';

const SCRYFALL = 'https://cards.scryfall.io/normal/front/1/2/example.jpg?123';

describe('scryfallImageUrl', () => {
  it('replaces the size segment for Scryfall URLs', () => {
    expect(scryfallImageUrl(SCRYFALL, 'small')).toBe(
      'https://cards.scryfall.io/small/front/1/2/example.jpg?123',
    );
    expect(scryfallImageUrl(SCRYFALL, 'large')).toBe(
      'https://cards.scryfall.io/large/front/1/2/example.jpg?123',
    );
    expect(scryfallImageUrl(SCRYFALL)).toBe(SCRYFALL);
  });

  it('leaves non-Scryfall URLs untouched', () => {
    expect(scryfallImageUrl('https://example.com/card.jpg', 'large')).toBe(
      'https://example.com/card.jpg',
    );
    expect(
      scryfallImageUrl('https://evil.example/cards.scryfall.io/normal/front/1/2/example.jpg', 'large'),
    ).toBe('https://evil.example/cards.scryfall.io/normal/front/1/2/example.jpg');
    expect(scryfallImageUrl('http://cards.scryfall.io/normal/front/1/2/example.jpg', 'large')).toBe(
      'http://cards.scryfall.io/normal/front/1/2/example.jpg',
    );
    expect(scryfallImageUrl('not a url', 'small')).toBe('not a url');
  });

  it('returns null for missing values', () => {
    expect(scryfallImageUrl(null)).toBeNull();
    expect(scryfallImageUrl(undefined)).toBeNull();
    expect(scryfallImageUrl('')).toBeNull();
  });
});
