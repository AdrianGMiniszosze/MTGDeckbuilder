import type { DeckSummary } from '../api/decks';
import type { Folder } from '../api/folders';

export type DeckStatusFilter = 'all' | 'draft' | 'published';
export type DeckFolderFilter = 'all' | 'root' | number;

export interface FolderOption {
  id: number;
  name: string;
  depth: 0 | 1;
}

/** Flat, indented options for a two-level folder tree. */
export function buildFolderOptions(folders: Folder[]): FolderOption[] {
  const sorted = [...folders].sort((a, b) => a.name.localeCompare(b.name));
  const options: FolderOption[] = [];
  for (const root of sorted.filter((folder) => folder.parent_id == null)) {
    options.push({ id: root.id, name: root.name, depth: 0 });
    for (const child of sorted.filter((folder) => folder.parent_id === root.id)) {
      options.push({ id: child.id, name: child.name, depth: 1 });
    }
  }
  return options;
}

export function folderName(folders: Folder[], id?: number | null): string {
  if (id == null) return '';
  return folders.find((folder) => folder.id === id)?.name ?? `#${id}`;
}

/** Child folders of one level, alphabetically. `null` yields the roots. */
export function childFolders(folders: Folder[], parentId: number | null): Folder[] {
  return folders
    .filter((folder) => (folder.parent_id ?? null) === parentId)
    .sort((a, b) => a.name.localeCompare(b.name));
}

/** Direct decks plus the decks of its subfolders. */
export function folderDeckCount(
  folders: Folder[],
  decks: DeckSummary[],
  folderId: number,
): number {
  const ids = new Set([
    folderId,
    ...folders.filter((folder) => folder.parent_id === folderId).map((folder) => folder.id),
  ]);
  return decks.filter((deck) => deck.folder_id != null && ids.has(deck.folder_id)).length;
}

/** Up to four covers from the folder and its subfolders, most recent first. */
export function folderCoverUrls(
  folders: Folder[],
  decks: DeckSummary[],
  folderId: number,
  limit = 4,
): string[] {
  const ids = new Set([
    folderId,
    ...folders.filter((folder) => folder.parent_id === folderId).map((folder) => folder.id),
  ]);
  const seen = new Set<string>();
  const covers: string[] = [];
  for (const deck of sortDecksByRecent(decks)) {
    if (deck.folder_id == null || !ids.has(deck.folder_id)) continue;
    const url = deck.cover_art_crop_url;
    if (!url || seen.has(url)) continue;
    seen.add(url);
    covers.push(url);
    if (covers.length === limit) break;
  }
  return covers;
}

/** Root-to-folder chain, used by the breadcrumb. */
export function folderPath(folders: Folder[], folderId: number): Folder[] {
  const path: Folder[] = [];
  let current = folders.find((folder) => folder.id === folderId);
  while (current) {
    path.unshift(current);
    const parentId = current.parent_id;
    current = parentId != null ? folders.find((folder) => folder.id === parentId) : undefined;
  }
  return path;
}

export function deckMatchesFilters(
  deck: DeckSummary,
  options: { query?: string; status?: DeckStatusFilter; folder?: DeckFolderFilter },
): boolean {
  const query = options.query?.trim().toLowerCase() ?? '';
  if (query && !deck.deck_name.toLowerCase().includes(query)) return false;
  if (options.status && options.status !== 'all' && deck.status !== options.status) return false;
  const folder = options.folder ?? 'all';
  if (folder === 'all') return true;
  if (folder === 'root') return deck.folder_id == null;
  return deck.folder_id === folder;
}

/** Most recently edited first; missing dates go last. */
export function sortDecksByRecent(decks: DeckSummary[]): DeckSummary[] {
  const timestamp = (deck: DeckSummary) => {
    const value = deck.last_modification ?? deck.creation_date;
    const parsed = value ? Date.parse(value) : Number.NaN;
    return Number.isNaN(parsed) ? Number.NEGATIVE_INFINITY : parsed;
  };
  return [...decks].sort((a, b) => timestamp(b) - timestamp(a));
}
