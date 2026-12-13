import { useEffect, useRef } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { getCard, type CardPrinting } from '../api/cards';
import type { DeckCard } from '../api/decks';
import { CardPrintings } from '../components/CardPrintings';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckPrintingDialog.module.css';

export function DeckPrintingDialog({
  card,
  onClose,
  onSelect,
}: {
  card: DeckCard;
  onClose: () => void;
  onSelect: (printing: CardPrinting) => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const detail = useQuery({
    queryKey: ['card', card.card_id],
    queryFn: () => getCard(card.card_id),
  });

  useEffect(() => {
    dialogRef.current?.showModal();
  }, []);

  return (
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="deck-printing-title"
      onClose={onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <div>
            <h2 id="deck-printing-title">
              {t('deckPage.changePrintingTitle', {
                name: card.card_name ?? `#${card.card_id}`,
              })}
            </h2>
            <p className={styles.hint}>{t('deckPage.changePrintingHint')}</p>
          </div>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            title={t('common.close')}
            onClick={onClose}
          >
            ×
          </button>
        </div>

        {detail.isPending ? (
          <p className={styles.hint} role="status">
            {t('common.loading')}
          </p>
        ) : detail.isError ? (
          <FormAlert tone="error">{messageFor(detail.error)}</FormAlert>
        ) : detail.data ? (
          <CardPrintings
            card={detail.data}
            onPrintingSelect={(printing) => {
              onSelect(printing);
              onClose();
            }}
            navigateOnSelect={false}
          />
        ) : null}
      </div>
    </dialog>
  );
}
