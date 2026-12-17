import { describe, expect, it } from 'vitest';
import { formatAllowsCompanion } from './companionFormats';

describe('formatAllowsCompanion', () => {
  it.each([
    'Commander',
    'Modern',
    'Legacy',
    'Vintage',
    'Pioneer',
    'Historic',
    'Timeless',
    'Brawl',
    'Casual',
    ' modern ',
  ])('allows %s', (name) => {
    expect(formatAllowsCompanion(name)).toBe(true);
  });

  it.each(['Standard', 'Pauper', 'Alchemy', 'Unknown'])(
    'does not allow %s',
    (name) => {
      expect(formatAllowsCompanion(name)).toBe(false);
    },
  );

  it('rejects missing names', () => {
    expect(formatAllowsCompanion(null)).toBe(false);
    expect(formatAllowsCompanion(undefined)).toBe(false);
  });
});
