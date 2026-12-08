import { describe, expect, it } from 'vitest';
import { SYMBOL_TOKENS, symbolFile } from './symbols';

describe('mana symbols', () => {
  it('resolves known tokens case-insensitively and trims them', () => {
    expect(symbolFile('W')).toBe('W.svg');
    expect(symbolFile(' w ')).toBe('W.svg');
    expect(symbolFile('2/W')).toBe('2W.svg');
    expect(symbolFile('W/U/P')).toBe('WUP.svg');
    expect(symbolFile('∞')).toBe('INFINITY.svg');
  });

  it('returns null for unknown or empty tokens', () => {
    expect(symbolFile('NOT_A_SYMBOL')).toBeNull();
    expect(symbolFile('')).toBeNull();
    expect(symbolFile('   ')).toBeNull();
  });

  it('exposes the catalogue for the design-system preview', () => {
    expect(SYMBOL_TOKENS.length).toBeGreaterThan(50);
    expect(SYMBOL_TOKENS).toContain('W');
    expect(SYMBOL_TOKENS).toContain('2/W');
    expect(new Set(SYMBOL_TOKENS).size).toBe(SYMBOL_TOKENS.length);
  });
});
