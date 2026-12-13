import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/notifications';
import { FormAlert } from '../components/FormAlert';
import { formatRelativeDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './NotificationsPage.module.css';

export function NotificationsPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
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

  if (status === 'loading') return null;
  if (status !== 'authenticated' || !user) {
    return (
      <section className="page">
        <p className="lede">{t('notifications.signIn')}</p>
      </section>
    );
  }

  const items = notifications.data ?? [];
  const unread = items.filter((item) => !item.read_at).length;

  return (
    <section className={`page ${styles.page}`}>
      <header className={styles.head}>
        <div>
          <h1>{t('notifications.title')}</h1>
          <p className="lede">{t('notifications.lede')}</p>
        </div>
        {unread > 0 ? (
          <button
            className="button ghost"
            type="button"
            disabled={markAll.isPending}
            onClick={() => markAll.mutate()}
          >
            {t('notifications.markAll')}
          </button>
        ) : null}
      </header>

      {notifications.isError ? (
        <FormAlert tone="error">{messageFor(notifications.error)}</FormAlert>
      ) : null}
      {notifications.isPending ? <p className="lede">{t('common.loading')}</p> : null}
      {!notifications.isPending && items.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('notifications.empty')}</p>
        </div>
      ) : null}

      <ul className={styles.list}>
        {items.map((item) => {
          const content = (
            <>
              <span className={styles.type}>
                {item.type === 'deck_approved'
                  ? t('notifications.approved')
                  : t('notifications.rejected')}
              </span>
              <span className={styles.deck}>{item.deck_name ?? `#${item.deck_id}`}</span>
              {item.note ? <span className={styles.note}>{item.note}</span> : null}
              <span className={styles.date}>{formatRelativeDate(item.created_at)}</span>
            </>
          );
          const className = `${styles.item} ${item.read_at ? styles.read : styles.unread}`;
          return (
            <li key={item.id}>
              {item.deck_id != null ? (
                <Link
                  className={className}
                  to={`/decks/${item.deck_id}`}
                  onClick={() => {
                    if (!item.read_at) markRead.mutate(item.id);
                  }}
                >
                  {content}
                </Link>
              ) : (
                <div className={className}>{content}</div>
              )}
            </li>
          );
        })}
      </ul>
    </section>
  );
}
