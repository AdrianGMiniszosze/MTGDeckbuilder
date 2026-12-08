import type { DeckSummary, Folder } from '../api/decks';

export interface DeckFolderNode {
  folder: Folder;
  children: DeckFolderNode[];
  decks: DeckSummary[];
}

export interface DeckLibrary {
  rootDecks: DeckSummary[];
  folders: DeckFolderNode[];
}

function byName(left: Folder, right: Folder): number {
  return left.name.localeCompare(right.name);
}

/**
 * The folder API returns a flat list. The UI needs two levels plus decks at the
 * root. A deck pointing to an unknown folder is kept at the root instead of
 * disappearing from the library.
 */
export function buildDeckLibrary(folders: Folder[], decks: DeckSummary[]): DeckLibrary {
  const folderById = new Map(folders.map((folder) => [folder.id, folder]));
  const rootFolders = folders
    .filter((folder) => folder.parent_id == null || !folderById.has(folder.parent_id))
    .slice()
    .sort(byName);
  const childrenByParent = new Map<number, Folder[]>();
  for (const folder of folders) {
    if (folder.parent_id == null || !folderById.has(folder.parent_id)) continue;
    const siblings = childrenByParent.get(folder.parent_id) ?? [];
    siblings.push(folder);
    childrenByParent.set(folder.parent_id, siblings);
  }

  const decksByFolder = new Map<number, DeckSummary[]>();
  const rootDecks: DeckSummary[] = [];
  for (const deck of decks) {
    const folderId = deck.folder_id ?? null;
    if (folderId != null && folderById.has(folderId)) {
      const entries = decksByFolder.get(folderId) ?? [];
      entries.push(deck);
      decksByFolder.set(folderId, entries);
    } else {
      rootDecks.push(deck);
    }
  }

  const buildNode = (folder: Folder): DeckFolderNode => ({
    folder,
    children: (childrenByParent.get(folder.id) ?? []).slice().sort(byName).map(buildNode),
    decks: decksByFolder.get(folder.id) ?? [],
  });

  return {
    rootDecks,
    folders: rootFolders.map(buildNode),
  };
}

/** A derived cover only. Manual cover selection is not part of the contract. */
export function resolveDeckCover(deck: Pick<DeckSummary, 'cover_art_crop_url'>): string | null {
  const url = deck.cover_art_crop_url?.trim();
  return url ? url : null;
}

export function filterDecksByFolder(
  decks: DeckSummary[],
  folderId: number | null,
): DeckSummary[] {
  return decks.filter((deck) => (deck.folder_id ?? null) === folderId);
}
