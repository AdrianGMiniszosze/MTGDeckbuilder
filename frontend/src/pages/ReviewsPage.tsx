import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { getDeckValidation, listDeckSummaries } from '../api/decks';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { Pagination } from '../components/Pagination';
import { formatRelativeDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import { DeckReviewButtons } from './DeckReviewButtons';
import styles from './ReviewsPage.module.css';

const PAGE_SIZE = 20;

export function ReviewsPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const { status, user } = useSession();
  const [page, setPage] = useState(0);

  const pending = useQuery({
    queryKey: ['reviews', 'pending', page],
    queryFn: () =>
      listDeckSummaries({ status: 'pending_review', pageSize: PAGE_SIZE, pageNumber: page }),
    enabled: status === 'authenticated' && user?.role === 'ADMIN',
  });
  const formats = useQuery({ queryKey: ['formats'], queryFn: listFormats });

  if (status === 'loading') return null;
  if (user?.role !== 'ADMIN') return <Navigate to="/decks" replace />;

  const formatName = (id?: number) =>
    formats.data?.find((format) => format.id === id)?.format_name ?? (id != null ? `#${id}` : '—');

  return (
    <section className={`page ${styles.page}`}>
      <h1 className="sr-only">{t('reviews.title')}</h1>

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
                <ReviewDiagnostics deckId={deck.id} />
              </li>
            );
          })}
        </ul>
      ) : null}
      {pending.data && pending.data.page_info.total_pages > 1 ? (
        <Pagination
          pageInfo={pending.data.page_info}
          onPageChange={setPage}
          disabled={pending.isFetching}
        />
      ) : null}
    </section>
  );
}

function ReviewDiagnostics({ deckId }: { deckId: number }) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [open, setOpen] = useState(false);
  const validation = useQuery({
    queryKey: ['deck-validation', deckId],
    queryFn: () => getDeckValidation(deckId),
    enabled: open,
  });

  return (
    <details
      className={styles.diagnostics}
      onToggle={(event) => setOpen(event.currentTarget.open)}
    >
      <summary>{open ? t('reviews.hideDiagnostics') : t('reviews.showDiagnostics')}</summary>
      {open ? (
        <div className={styles.diagnosticsBody}>
          {validation.isPending ? <p className="lede">{t('common.loading')}</p> : null}
          {validation.isError ? (
            <FormAlert tone="error">{messageFor(validation.error)}</FormAlert>
          ) : null}
          {validation.data ? (
            validation.data.issues.length === 0 ? (
              <p className={styles.noIssues}>{t('reviews.noIssues')}</p>
            ) : (
              <ul className={styles.issues}>
                {validation.data.issues.map((issue, index) => (
                  <li
                    key={`${issue.code}-${issue.deck_content_id ?? issue.card_id ?? index}`}
                    className={styles.issue}
                    data-severity={issue.severity}
                  >
                    <span className={styles.issueLabel}>
                      {t(`issues.${issue.code}`, { defaultValue: issue.code })}
                    </span>
                    <span className={styles.issueMessage}>{issue.message}</span>
                  </li>
                ))}
              </ul>
            )
          ) : null}
        </div>
      ) : null}
    </details>
  );
}
