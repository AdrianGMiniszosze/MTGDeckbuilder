import { describe, expect, it } from 'vitest';
import type { DeckSummary } from '../api/decks';
import type { Folder } from '../api/folders';
import {
  buildFolderOptions,
  childFolders,
  deckMatchesFilters,
  folderDeckCount,
  folderCoverUrl,
  folderName,
  folderPath,
  sortDecksByRecent,
} from './deckLibrary';

function deck(overrides: Partial<DeckSummary>): DeckSummary {
  return {
    id: 1,
    user_id: 1,
    deck_name: 'Deck',
    main_count: 0,
    sideboard_count: 0,
    maybeboard_count: 0,
    ...overrides,
  };
}

function folder(overrides: Partial<Folder>): Folder {
  return {
    id: 1,
    user_id: 1,
    name: 'Folder',
    creation_date: '2026-01-01T00:00:00Z',
    last_modification: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

describe('buildFolderOptions', () => {
  it('orders roots and their children by name', () => {
    const options = buildFolderOptions([
      folder({ id: 3, name: 'Zeta' }),
      folder({ id: 2, name: 'Beta', parent_id: 1 }),
      folder({ id: 1, name: 'Alpha' }),
      folder({ id: 4, name: 'Gamma', parent_id: 1 }),
    ]);

    expect(options).toEqual([
      { id: 1, name: 'Alpha', depth: 0 },
      { id: 2, name: 'Beta', depth: 1 },
      { id: 4, name: 'Gamma', depth: 1 },
      { id: 3, name: 'Zeta', depth: 0 },
    ]);
  });

  it('ignores folders whose parent is missing', () => {
    expect(buildFolderOptions([folder({ id: 2, name: 'Orphan', parent_id: 99 })])).toEqual([]);
  });
});

describe('folderName', () => {
  it('resolves names and falls back to the id', () => {
    const folders = [folder({ id: 4, name: 'Commander' })];
    expect(folderName(folders, 4)).toBe('Commander');
    expect(folderName(folders, 9)).toBe('#9');
    expect(folderName(folders, null)).toBe('');
  });
});

describe('deckMatchesFilters', () => {
  it('matches name, status and folder', () => {
    const candidate = deck({ deck_name: 'Mono Red Aggro', status: 'draft', folder_id: 2 });

    expect(deckMatchesFilters(candidate, { query: 'red' })).toBe(true);
    expect(deckMatchesFilters(candidate, { query: 'blue' })).toBe(false);
    expect(deckMatchesFilters(candidate, { status: 'draft' })).toBe(true);
    expect(deckMatchesFilters(candidate, { status: 'pending_review' })).toBe(false);
    expect(deckMatchesFilters(candidate, { status: 'published' })).toBe(false);
    expect(deckMatchesFilters(deck({ status: 'pending_review' }), { status: 'pending_review' })).toBe(true);
    expect(deckMatchesFilters(candidate, { folder: 2 })).toBe(true);
    expect(deckMatchesFilters(candidate, { folder: 3 })).toBe(false);
    expect(deckMatchesFilters(candidate, { folder: 'root' })).toBe(false);
  });

  it('treats missing folder ids as root', () => {
    expect(deckMatchesFilters(deck({ folder_id: null }), { folder: 'root' })).toBe(true);
  });
});

describe('sortDecksByRecent', () => {
  it('sorts by last modification and leaves missing dates last', () => {
    const oldest = deck({ id: 1, last_modification: '2026-01-01T00:00:00Z' });
    const newest = deck({ id: 2, last_modification: '2026-12-01T00:00:00Z' });
    const missing = deck({ id: 3, last_modification: undefined });

    expect(sortDecksByRecent([oldest, missing, newest]).map((item) => item.id)).toEqual([2, 1, 3]);
    expect([oldest, missing, newest].map((item) => item.id)).toEqual([1, 3, 2]);
  });
});

describe('childFolders', () => {
  it('returns one level, alphabetically', () => {
    const folders = [
      folder({ id: 1, name: 'Torneo' }),
      folder({ id: 2, name: 'Commander', parent_id: 1 }),
      folder({ id: 3, name: 'Casual' }),
      folder({ id: 4, name: 'Block', parent_id: 1 }),
    ];

    expect(childFolders(folders, null).map((item) => item.name)).toEqual(['Casual', 'Torneo']);
    expect(childFolders(folders, 1).map((item) => item.name)).toEqual(['Block', 'Commander']);
    expect(childFolders(folders, 2)).toEqual([]);
  });
});

describe('folderDeckCount', () => {
  it('counts the folder and its subfolders', () => {
    const folders = [
      folder({ id: 1, name: 'Torneo' }),
      folder({ id: 2, name: 'Commander', parent_id: 1 }),
    ];
    const decks = [
      deck({ id: 10, folder_id: 1 }),
      deck({ id: 11, folder_id: 2 }),
      deck({ id: 12, folder_id: null }),
    ];

    expect(folderDeckCount(folders, decks, 1)).toBe(2);
    expect(folderDeckCount(folders, decks, 2)).toBe(1);
  });
});

describe('folderCoverUrl', () => {
  it('takes the most recent cover from the folder subtree', () => {
    const folders = [
      folder({ id: 1, name: 'Torneo' }),
      folder({ id: 2, name: 'Commander', parent_id: 1 }),
    ];
    const decks = [
      deck({ id: 1, folder_id: 1, cover_art_crop_url: 'a', last_modification: '2026-01-01' }),
      deck({ id: 2, folder_id: 2, cover_art_crop_url: 'b', last_modification: '2026-03-01' }),
      deck({ id: 3, folder_id: null, cover_art_crop_url: 'c' }),
    ];

    expect(folderCoverUrl(folders, decks, 1)).toBe('b');
    expect(folderCoverUrl(folders, decks, 99)).toBeNull();
  });
});

describe('folderPath', () => {
  it('returns the root-to-folder chain and stops at a missing parent', () => {
    const folders = [
      folder({ id: 1, name: 'Torneo' }),
      folder({ id: 2, name: 'Commander', parent_id: 1 }),
      folder({ id: 3, name: 'Orphan', parent_id: 99 }),
    ];

    expect(folderPath(folders, 2).map((item) => item.name)).toEqual(['Torneo', 'Commander']);
    expect(folderPath(folders, 3).map((item) => item.name)).toEqual(['Orphan']);
    expect(folderPath(folders, 9)).toEqual([]);
  });
});
