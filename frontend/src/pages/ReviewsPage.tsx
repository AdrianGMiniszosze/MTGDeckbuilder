import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { listDeckSummaries, reviewDeck, type DeckSummary } from '../api/decks';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { formatRelativeDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './ReviewsPage.module.css';

export function ReviewsPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const { status, user } = useSession();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [rejecting, setRejecting] = useState<DeckSummary | null>(null);
  const [note, setNote] = useState('');

  const pending = useQuery({
    queryKey: ['reviews', 'pending'],
    queryFn: () => listDeckSummaries({ status: 'pending_review', pageSize: 100, pageNumber: 0 }),
    enabled: status === 'authenticated' && user?.role === 'ADMIN',
  });
  const formats = useQuery({ queryKey: ['formats'], queryFn: listFormats });

  const review = useMutation({
    mutationFn: ({
      deckId,
      decision,
      reason,
    }: {
      deckId: number;
      decision: 'approve' | 'reject';
      reason?: string;
    }) => reviewDeck(deckId, decision, reason),
    onSuccess: () => {
      setRejecting(null);
      setNote('');
      void queryClient.invalidateQueries({ queryKey: ['reviews'] });
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
  });

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    if (rejecting && !element.open) {
      element.showModal();
      requestAnimationFrame(() => element.querySelector('textarea')?.focus());
    } else if (!rejecting && element.open) {
      element.close();
    }
  }, [rejecting]);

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
      {review.isError ? <FormAlert tone="error">{messageFor(review.error)}</FormAlert> : null}

      {pending.data && pending.data.decks.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('reviews.empty')}</p>
        </div>
      ) : null}

      {pending.data && pending.data.decks.length > 0 ? (
        <ul className={styles.list}>
          {pending.data.decks.map((deck) => (
            <li key={deck.id} className={`panel panel-inner ${styles.card}`}>
              <div className={styles.info}>
                <h2>
                  <Link to={`/decks/${deck.id}`}>{deck.deck_name}</Link>
                </h2>
                <p className={styles.meta}>
                  <span>{formatName(deck.format)}</span>
                  <span>{t('reviews.owner', { id: deck.user_id })}</span>
                  {deck.submitted_at ? (
                    <span>
                      {t('reviews.submitted', {
                        date: formatRelativeDate(deck.submitted_at),
                      })}
                    </span>
                  ) : null}
                </p>
              </div>
              <div className={styles.actions}>
                <Link className="button ghost" to={`/decks/${deck.id}`}>
                  {t('reviews.open')}
                </Link>
                <button
                  className="button ghost"
                  type="button"
                  disabled={review.isPending}
                  onClick={() => {
                    setNote('');
                    setRejecting(deck);
                  }}
                >
                  {t('reviews.reject')}
                </button>
                <button
                  className="button primary"
                  type="button"
                  disabled={review.isPending}
                  onClick={() => review.mutate({ deckId: deck.id, decision: 'approve' })}
                >
                  {t('reviews.approve')}
                </button>
              </div>
            </li>
          ))}
        </ul>
      ) : null}

      <dialog
        ref={dialogRef}
        className={styles.dialog}
        aria-labelledby="reject-title"
        onCancel={() => setRejecting(null)}
      >
        {rejecting ? (
          <form
            className={styles.dialogForm}
            onSubmit={(event) => {
              event.preventDefault();
              if (!note.trim()) return;
              review.mutate({ deckId: rejecting.id, decision: 'reject', reason: note });
            }}
          >
            <h2 id="reject-title">{t('reviews.rejectTitle')}</h2>
            <p className={styles.hint}>{t('reviews.rejectHelp', { name: rejecting.deck_name })}</p>
            <label className="filter-field">
              <span className="filter-label">{t('reviews.note')}</span>
              <span className="field">
                <textarea
                  value={note}
                  maxLength={999}
                  rows={4}
                  onChange={(event) => setNote(event.target.value)}
                  required
                />
              </span>
            </label>
            <div className={styles.dialogActions}>
              <button className="button ghost" type="button" onClick={() => setRejecting(null)}>
                {t('common.cancel')}
              </button>
              <button
                className="button danger"
                type="submit"
                disabled={review.isPending || !note.trim()}
              >
                {t('reviews.reject')}
              </button>
            </div>
          </form>
        ) : null}
      </dialog>
    </section>
  );
}
