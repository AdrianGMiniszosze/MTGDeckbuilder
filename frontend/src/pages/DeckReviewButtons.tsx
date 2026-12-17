import { useEffect, useRef, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { reviewDeck } from '../api/decks';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckReviewButtons.module.css';

/** Approve/reject controls shared by the admin queue and the deck page. */
export function DeckReviewButtons({
  deckId,
  version,
  onReviewed,
}: {
  deckId: number;
  version?: number;
  onReviewed?: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [rejecting, setRejecting] = useState(false);
  const [note, setNote] = useState('');
  const suggestionsValue = t('reviews.suggestions', { returnObjects: true });
  const suggestions = Array.isArray(suggestionsValue) ? (suggestionsValue as string[]) : [];

  const review = useMutation({
    mutationFn: ({ decision, reason }: { decision: 'approve' | 'reject'; reason?: string }) =>
      reviewDeck(deckId, decision, reason, version),
    onSuccess: () => {
      setRejecting(false);
      setNote('');
      void queryClient.invalidateQueries({ queryKey: ['reviews'] });
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['deck', deckId] });
      void queryClient.invalidateQueries({ queryKey: ['notifications'] });
      onReviewed?.();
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

  return (
    <>
      <div className={styles.actions}>
        <button
          className="button ghost"
          type="button"
          disabled={review.isPending}
          onClick={() => {
            setNote('');
            setRejecting(true);
          }}
        >
          {t('reviews.reject')}
        </button>
        <button
          className="button primary"
          type="button"
          disabled={review.isPending}
          onClick={() => review.mutate({ decision: 'approve' })}
        >
          {t('reviews.approve')}
        </button>
      </div>
      {review.isError && !rejecting ? (
        <div className={styles.error}>
          <FormAlert tone="error">{messageFor(review.error)}</FormAlert>
        </div>
      ) : null}

      <dialog
        ref={dialogRef}
        className={styles.dialog}
        aria-labelledby={`reject-title-${deckId}`}
        onCancel={() => setRejecting(false)}
      >
        {rejecting ? (
          <form
            className={styles.dialogForm}
            onSubmit={(event) => {
              event.preventDefault();
              if (!note.trim()) return;
              review.mutate({ decision: 'reject', reason: note });
            }}
          >
            <h2 id={`reject-title-${deckId}`}>{t('reviews.rejectTitle')}</h2>
            <p className={styles.hint}>{t('reviews.rejectHelp')}</p>
            {suggestions.length > 0 ? (
              <div className={styles.suggestions}>
                <span className={styles.suggestionsLabel}>{t('reviews.suggestionsLabel')}</span>
                <div className={styles.suggestionList}>
                  {suggestions.map((suggestion) => (
                    <button
                      key={suggestion}
                      className={styles.suggestion}
                      type="button"
                      onClick={() =>
                        setNote((current) =>
                          current.trim() ? `${current.trim()} ${suggestion}` : suggestion,
                        )
                      }
                    >
                      {suggestion}
                    </button>
                  ))}
                </div>
              </div>
            ) : null}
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
            {review.isError ? <FormAlert tone="error">{messageFor(review.error)}</FormAlert> : null}
            <div className={styles.dialogActions}>
              <button className="button ghost" type="button" onClick={() => setRejecting(false)}>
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
    </>
  );
}
