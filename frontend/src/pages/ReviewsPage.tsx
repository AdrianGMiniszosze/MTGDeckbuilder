import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { listDeckSummaries } from '../api/decks';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { formatRelativeDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import { DeckReviewButtons } from './DeckReviewButtons';
import styles from './ReviewsPage.module.css';

export function ReviewsPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const { status, user } = useSession();

  const pending = useQuery({
    queryKey: ['reviews', 'pending'],
    queryFn: () => listDeckSummaries({ status: 'pending_review', pageSize: 100, pageNumber: 0 }),
    enabled: status === 'authenticated' && user?.role === 'ADMIN',
  });
  const formats = useQuery({ queryKey: ['formats'], queryFn: listFormats });

  if (status === 'loading') return null;
  if (user?.role !== 'ADMIN') return <Navigate to="/decks" replace />;

  const formatName = (id?: number) =>
    formats.data?.find((format) => format.id === id)?.format_name ?? (id != null ? `#${id}` : '—');

  return (
    <section className={`page ${styles.page}`}>
      <header className={styles.head}>
        <h1>{t('reviews.title')}</h1>
        <p className="lede">{t('reviews.lede')}</p>
      </header>

      {pending.isPending ? <p className="lede">{t('common.loading')}</p> : null}
      {pending.isError ? <FormAlert tone="error">{messageFor(pending.error)}</FormAlert> : null}

      {pending.data && pending.data.decks.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('reviews.empty')}</p>
        </div>
      ) : null}

      {pending.data && pending.data.decks.length > 0 ? (
        <ul className={styles.list}>
          {pending.data.decks.map((deck) => {
            const href = `/decks/${deck.id}?from=reviews`;
            return (
              <li key={deck.id} className={`panel panel-inner ${styles.card}`}>
                <div className={styles.info}>
                  <h2>
                    <Link to={href}>{deck.deck_name}</Link>
                  </h2>
                  <p className={styles.meta}>
                    <span>{formatName(deck.format)}</span>
                    <span>
                      {deck.owner_username ?? t('reviews.owner', { id: deck.user_id })}
                    </span>
                    {deck.submitted_at ? (
                      <span>
                        {t('reviews.submitted', {
                          date: formatRelativeDate(deck.submitted_at),
                        })}
                      </span>
                    ) : null}
                    {deck.error_count ? (
                      <span className={styles.errors}>
                        {t('reviews.errors', { count: deck.error_count })}
                      </span>
                    ) : null}
                    {deck.warning_count ? (
                      <span className={styles.warnings}>
                        {t('reviews.warnings', { count: deck.warning_count })}
                      </span>
                    ) : null}
                  </p>
                </div>
                <div className={styles.actions}>
                  <Link className="button ghost" to={href}>
                    {t('reviews.open')}
                  </Link>
                  <DeckReviewButtons deckId={deck.id} />
                </div>
              </li>
            );
          })}
        </ul>
      ) : null}
    </section>
  );
}
