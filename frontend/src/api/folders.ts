import { client, unwrap, unwrapVoid } from './client';
import type { components } from './schema';

export type Folder = components['schemas']['Folder'];

export function listFolders(): Promise<Folder[]> {
  return client.GET('/folders').then(unwrap);
}

export function createFolder(name: string, parentId: number | null = null): Promise<Folder> {
  return client
    .POST('/folders', { body: { name: name.trim(), parent_id: parentId } })
    .then(unwrap);
}

export function renameFolder(folderId: number, name: string): Promise<Folder> {
  return client
    .PUT('/folders/{id}', {
      params: { path: { id: folderId } },
      body: { name: name.trim() },
    })
    .then(unwrap);
}

export function deleteFolder(folderId: number): Promise<void> {
  return client
    .DELETE('/folders/{id}', { params: { path: { id: folderId } } })
    .then(unwrapVoid);
}
