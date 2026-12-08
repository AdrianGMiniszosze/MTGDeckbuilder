import { describe, expect, it } from 'vitest';
import type { DeckSummary, Folder } from '../api/decks';
import { buildDeckLibrary, filterDecksByFolder, resolveDeckCover } from './deckLibrary';

function folder(id: number, name: string, parentId: number | null = null): Folder {
  return {
    id,
    user_id: 1,
    parent_id: parentId,
    name,
    creation_date: '2026-12-08T10:00:00',
    last_modification: '2026-12-08T10:00:00',
  };
}

function deck(
  id: number,
  name: string,
  folderId: number | null = null,
  cover: string | null = null,
): DeckSummary {
  return {
    id,
    user_id: 1,
    deck_name: name,
    format: 1,
    status: 'draft',
    is_private: true,
    creation_date: '2026-12-08T10:00:00',
    last_modification: '2026-12-08T10:00:00',
    folder_id: folderId,
    cover_art_crop_url: cover,
    main_count: 0,
    sideboard_count: 0,
    maybeboard_count: 0,
  };
}

describe('buildDeckLibrary', () => {
  it('builds two folder levels and assigns decks to their folder', () => {
    const library = buildDeckLibrary(
      [folder(1, 'Commander'), folder(2, 'Cubes'), folder(3, 'FNM', 1)],
      [deck(10, 'Root deck'), deck(11, 'Commander deck', 1), deck(12, 'FNM deck', 3)],
    );

    expect(library.rootDecks.map((item) => item.deck_name)).toEqual(['Root deck']);
    expect(library.folders.map((node) => node.folder.name)).toEqual(['Commander', 'Cubes']);
    const commander = library.folders[0];
    expect(commander.decks.map((item) => item.deck_name)).toEqual(['Commander deck']);
    expect(commander.children.map((node) => node.folder.name)).toEqual(['FNM']);
    expect(commander.children[0].decks.map((item) => item.deck_name)).toEqual(['FNM deck']);
  });

  it('sorts siblings by name at both levels', () => {
    const library = buildDeckLibrary(
      [folder(2, 'Zeta'), folder(1, 'Alpha'), folder(4, 'Zulu', 2), folder(3, 'Beta', 2)],
      [],
    );

    expect(library.folders.map((node) => node.folder.name)).toEqual(['Alpha', 'Zeta']);
    expect(library.folders[1].children.map((node) => node.folder.name)).toEqual(['Beta', 'Zulu']);
  });

  it('keeps a deck at the root when its folder is unknown', () => {
    const library = buildDeckLibrary([folder(1, 'Commander')], [deck(10, 'Orphan', 99)]);

    expect(library.rootDecks.map((item) => item.deck_name)).toEqual(['Orphan']);
    expect(library.folders[0].decks).toEqual([]);
  });

  it('treats a folder with an unknown parent as a root folder', () => {
    const library = buildDeckLibrary([folder(2, 'Nested orphan', 99)], []);

    expect(library.folders.map((node) => node.folder.name)).toEqual(['Nested orphan']);
  });
});

describe('resolveDeckCover', () => {
  it('uses the derived cover and trims it', () => {
    expect(resolveDeckCover({ cover_art_crop_url: ' https://example.com/crop.jpg ' })).toBe(
      'https://example.com/crop.jpg',
    );
  });

  it('returns null for an absent or empty cover', () => {
    expect(resolveDeckCover({ cover_art_crop_url: null })).toBeNull();
    expect(resolveDeckCover({ cover_art_crop_url: '' })).toBeNull();
    expect(resolveDeckCover({ cover_art_crop_url: '   ' })).toBeNull();
  });
});

describe('filterDecksByFolder', () => {
  it('separates root decks from folder decks', () => {
    const decks = [deck(1, 'Root'), deck(2, 'In folder', 7), deck(3, 'Also root')];

    expect(filterDecksByFolder(decks, null).map((item) => item.deck_name)).toEqual([
      'Root',
      'Also root',
    ]);
    expect(filterDecksByFolder(decks, 7).map((item) => item.deck_name)).toEqual(['In folder']);
    expect(filterDecksByFolder(decks, 8)).toEqual([]);
  });
});
