import { describe, expect, it } from 'vitest';
import en from './locales/en.json';
import es from './locales/es.json';

function flattenKeys(value: unknown, prefix = ''): string[] {
  if (value === null || typeof value !== 'object' || Array.isArray(value)) {
    return [prefix];
  }

  return Object.entries(value as Record<string, unknown>).flatMap(([key, child]) =>
    flattenKeys(child, prefix ? `${prefix}.${key}` : key),
  );
}

describe('translation structure', () => {
  it('has exactly the same nested keys in Spanish and English', () => {
    const spanish = flattenKeys(es).sort();
    const english = flattenKeys(en).sort();

    expect(spanish).toEqual(english);
  });

  it('has no duplicated top-level sections', () => {
    const spanish = Object.keys(es);
    const english = Object.keys(en);

    expect(new Set(spanish).size).toBe(spanish.length);
    expect(new Set(english).size).toBe(english.length);
  });
});
