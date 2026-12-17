import { useEffect, useRef } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { deleteDeck } from '../api/decks';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckDeleteDialog.module.css';

/** Confirms and deletes a deck from its detail page. */
export function DeckDeleteDialog({
  deckId,
  deckName,
  version,
  onClose,
  onDeleted,
}: {
  deckId: number;
  deckName: string;
  version?: number;
  onClose: () => void;
  onDeleted: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const remove = useMutation({
    mutationFn: () => deleteDeck(deckId, version),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['deck', deckId] });
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['folders'] });
      onDeleted();
    },
  });

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    element.showModal();
    return () => element.close();
  }, []);

  return (
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="delete-deck-title"
      onCancel={onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current && !remove.isPending) onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <h2 id="delete-deck-title">{t('decks.deleteTitle')}</h2>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            title={t('common.close')}
            disabled={remove.isPending}
            onClick={onClose}
          >
            ×
          </button>
        </div>
        <p className={styles.hint}>
          {t('decks.deleteConfirm', { name: deckName })}
        </p>
        {remove.isError ? <FormAlert tone="error">{messageFor(remove.error)}</FormAlert> : null}
        <div className={styles.actions}>
          <button
            className="button ghost"
            type="button"
            disabled={remove.isPending}
            onClick={onClose}
          >
            {t('common.cancel')}
          </button>
          <button
            className="button danger"
            type="button"
            disabled={remove.isPending}
            onClick={() => remove.mutate()}
          >
            {remove.isPending ? t('decks.deleting') : t('decks.delete')}
          </button>
        </div>
      </div>
    </dialog>
  );
}
