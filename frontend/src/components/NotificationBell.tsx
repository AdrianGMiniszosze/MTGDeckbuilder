import { useEffect } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/notifications';
import { formatRelativeDate } from '../i18n/format';
import { useSession } from '../session/SessionProvider';
import styles from './NotificationBell.module.css';

export function NotificationBell() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const { status, user } = useSession();
  const notifications = useQuery({
    queryKey: ['notifications'],
    queryFn: listNotifications,
    enabled: status === 'authenticated' && user != null,
    refetchInterval: 60_000,
    refetchOnWindowFocus: true,
  });

  const markRead = useMutation({
    mutationFn: markNotificationRead,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notifications'] }),
  });
  const markAll = useMutation({
    mutationFn: markAllNotificationsRead,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notifications'] }),
  });

  useEffect(() => {
    const selector = 'details[data-notifications][open]';
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node | null;
      document.querySelectorAll<HTMLDetailsElement>(selector).forEach((panel) => {
        if (!target || !panel.contains(target)) panel.removeAttribute('open');
      });
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      document.querySelectorAll<HTMLDetailsElement>(selector).forEach((panel) => {
        panel.removeAttribute('open');
        panel.querySelector<HTMLElement>('summary')?.focus();
      });
    };
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, []);

  if (status !== 'authenticated' || !user) return null;

  const items = notifications.data ?? [];
  const unread = items.filter((item) => !item.read_at).length;
  const label =
    unread > 0 ? t('notifications.bellUnread', { count: unread }) : t('notifications.bell');

  return (
    <details className={styles.wrap} data-notifications>
      <summary className={styles.bell} aria-label={label} title={label}>
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path
            d="M6 9a6 6 0 1 1 12 0c0 4 1.5 5.5 1.5 5.5H4.5S6 13 6 9Z"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.5"
            strokeLinejoin="round"
          />
          <path d="M10 18a2 2 0 0 0 4 0" fill="none" stroke="currentColor" strokeWidth="1.5" />
        </svg>
        {unread > 0 ? (
          <span className={styles.count} aria-hidden="true">
            {unread > 9 ? '9+' : unread}
          </span>
        ) : null}
      </summary>

      <div className={styles.panel}>
        <strong className="sr-only">{t('notifications.title')}</strong>
        {unread > 0 ? (
          <div className={styles.panelHead}>
            <button
              className={styles.markAll}
              type="button"
              disabled={markAll.isPending}
              onClick={() => markAll.mutate()}
            >
              {t('notifications.markAll')}
            </button>
          </div>
        ) : null}

        {notifications.isPending ? <p className={styles.note}>{t('common.loading')}</p> : null}
        {!notifications.isPending && items.length === 0 ? (
          <p className={styles.note}>{t('notifications.empty')}</p>
        ) : null}

        <ul className={styles.list}>
          {items.map((item) => (
            <li key={item.id}>
              {item.deck_id != null ? (
                <Link
                  className={`${styles.item} ${item.read_at ? '' : styles.unread}`}
                  to={`/decks/${item.deck_id}`}
                  onClick={() => {
                    if (!item.read_at) markRead.mutate(item.id);
                  }}
                >
                  <span className={styles.type}>
                    {item.type === 'deck_approved'
                      ? t('notifications.approved')
                      : t('notifications.rejected')}
                  </span>
                  <span className={styles.deck}>{item.deck_name ?? `#${item.deck_id}`}</span>
                  {item.note ? <span className={styles.note}>{item.note}</span> : null}
                  <span className={styles.date}>{formatRelativeDate(item.created_at)}</span>
                </Link>
              ) : (
                <div className={`${styles.item} ${item.read_at ? '' : styles.unread}`}>
                  <span className={styles.type}>{t('notifications.rejected')}</span>
                  <span className={styles.deck}>{item.deck_name ?? ''}</span>
                  {item.note ? <span className={styles.note}>{item.note}</span> : null}
                </div>
              )}
            </li>
          ))}
        </ul>
      </div>
    </details>
  );
}
