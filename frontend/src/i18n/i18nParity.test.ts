import { describe, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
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

  it('covers every backend and OpenAPI code in both locales', () => {
    const root = resolve(process.cwd(), '..');
    const read = (path: string) => readFileSync(resolve(root, path), 'utf8');
    const openapi = read('src/main/resources/api/openapi.yml');
    const handler = read(
      'src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/exception/GlobalExceptionHandler.java',
    );
    const importCodes = read(
      'src/main/java/com/deckbuilder/mtgdeckbuilder/model/DeckImportIssueCode.java',
    );
    const deckIssueCodes = read(
      'src/main/java/com/deckbuilder/mtgdeckbuilder/model/DeckIssueCode.java',
    );

    const enumValues = (source: string, name: string): string[] => {
      const match = new RegExp(`enum ${name}\\s*\\{([^}]*)\\}`, 's').exec(source);
      if (!match) throw new Error(`enum ${name} not found`);
      return match[1]
        .split(',')
        .map((value) => value.replace(/\/\/.*$/gm, '').trim())
        .filter((value) => /^[A-Z0-9_]+$/.test(value));
    };
    const quoted = (source: string, pattern: RegExp): string[] =>
      [...source.matchAll(pattern)].map((match) => match[1]);

    const backendErrors = new Set([
      ...quoted(handler, /spec\([^,]+,\s*"([A-Z0-9_]+)"/g),
      ...quoted(handler, /\.error\("([A-Z0-9_]+)"/g),
      ...quoted(handler, /return\s+"([A-Z0-9_]+)";/g),
    ]);
    const importIssueEnum = enumValues(importCodes, 'DeckImportIssueCode');
    const openapiImportCodes = [...openapi.matchAll(/^\s+- ([A-Z0-9_]+)$/gm)]
      .map((match) => match[1])
      .filter((value) => importIssueEnum.includes(value));
    const deckIssueEnum = enumValues(deckIssueCodes, 'DeckIssueCode');

    const enErrors = en.errors as Record<string, string>;
    const esErrors = es.errors as Record<string, string>;
    const enImport = en.deckImport.issueCodes as Record<string, string>;
    const esImport = es.deckImport.issueCodes as Record<string, string>;
    const enIssues = en.issues as Record<string, string>;
    const esIssues = es.issues as Record<string, string>;

    for (const code of backendErrors) {
      expect(enErrors[code], `en errors.${code}`).toBeTruthy();
      expect(esErrors[code], `es errors.${code}`).toBeTruthy();
    }
    for (const code of importIssueEnum) {
      expect(enImport[code], `en deckImport.issueCodes.${code}`).toBeTruthy();
      expect(esImport[code], `es deckImport.issueCodes.${code}`).toBeTruthy();
    }
    expect(new Set(openapiImportCodes)).toEqual(new Set(importIssueEnum));
    for (const code of deckIssueEnum) {
      expect(enIssues[code], `en issues.${code}`).toBeTruthy();
      expect(esIssues[code], `es issues.${code}`).toBeTruthy();
    }
  });
});
