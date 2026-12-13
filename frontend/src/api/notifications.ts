import { client, unwrap, unwrapVoid } from './client';
import type { components } from './schema';

export type Notification = components['schemas']['Notification'];

export function listNotifications(): Promise<Notification[]> {
  return client.GET('/notifications').then(unwrap);
}

export function markNotificationRead(id: number): Promise<void> {
  return client.POST('/notifications/{id}/read', { params: { path: { id } } }).then(unwrapVoid);
}

export function markAllNotificationsRead(): Promise<void> {
  return client.POST('/notifications/read-all').then(unwrapVoid);
}
