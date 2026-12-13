import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { listNotifications } from '../api/notifications';
import { useSession } from '../session/SessionProvider';
import styles from './NotificationBell.module.css';

export function NotificationBell() {
  const { t } = useTranslation();
  const { status, user } = useSession();
  const notifications = useQuery({
    queryKey: ['notifications'],
    queryFn: listNotifications,
    enabled: status === 'authenticated' && user != null,
    refetchInterval: 60_000,
    refetchOnWindowFocus: true,
  });
  if (status !== 'authenticated' || !user) return null;

  const unread = notifications.data?.filter((item) => !item.read_at).length ?? 0;
  const label =
    unread > 0 ? t('notifications.bellUnread', { count: unread }) : t('notifications.bell');

  return (
    <Link className={styles.bell} to="/notifications" aria-label={label} title={label}>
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
    </Link>
  );
}
