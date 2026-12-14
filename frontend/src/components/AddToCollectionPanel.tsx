import { useEffect, useId, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { addCollectionEntry } from '../api/collection';
import { FormAlert } from './FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './AddToCollectionPanel.module.css';

const FINISHES = ['nonfoil', 'foil', 'etched'] as const;
const CONDITIONS = [
  'mint',
  'near_mint',
  'lightly_played',
  'moderately_played',
  'heavily_played',
  'damaged',
] as const;
const LANGUAGES = ['en', 'es', 'fr', 'de', 'it', 'pt', 'ja', 'ko', 'ru', 'zhs', 'zht'] as const;
const MAX_QUANTITY = 9999;

export function AddToCollectionPanel({
  cardId,
  cardName,
}: {
  cardId: number | null;
  cardName: string;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const { status, user } = useSession();
  const queryClient = useQueryClient();
  const headingId = useId();
  const [open, setOpen] = useState(false);
  const [quantity, setQuantity] = useState(1);
  const [finish, setFinish] = useState<(typeof FINISHES)[number]>('nonfoil');
  const [condition, setCondition] = useState<(typeof CONDITIONS)[number]>('near_mint');
  const [language, setLanguage] = useState<(typeof LANGUAGES)[number]>('en');
  const [added, setAdded] = useState<number | null>(null);

  const add = useMutation({
    mutationFn: () => {
      if (cardId == null) throw new Error('missing card');
      return addCollectionEntry({ card_id: cardId, quantity, finish, condition, language });
    },
    onMutate: () => setAdded(null),
    onSuccess: (_entry, _vars) => {
      setAdded(quantity);
      setQuantity(1);
      void queryClient.invalidateQueries({ queryKey: ['collection'] });
    },
  });

  useEffect(() => {
    setOpen(false);
    setAdded(null);
    setQuantity(1);
    setFinish('nonfoil');
    setCondition('near_mint');
    setLanguage('en');
    add.reset();
    // Reset when navigating between printings of the same card component.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cardId]);

  if (status !== 'authenticated' || user == null) return null;
  if (cardId == null) return null;

  return (
    <section className={styles.section} aria-labelledby={headingId}>
      <h2 className="sr-only" id={headingId}>
        {t('collection.addCardNamed', { name: cardName })}
      </h2>
      <button
        className={`button ${open ? '' : 'ghost'} ${styles.trigger}`}
        type="button"
        aria-expanded={open}
        aria-controls={`${headingId}-body`}
        onClick={() => setOpen((current) => !current)}
      >
        {open ? t('common.close') : t('collection.addCard')}
        <span aria-hidden="true">{open ? '▴' : '▾'}</span>
      </button>

      {open ? (
        <form
          id={`${headingId}-body`}
          className={styles.body}
          onSubmit={(event) => {
            event.preventDefault();
            if (!add.isPending && quantity >= 1) add.mutate();
          }}
        >
          <div className={styles.controls}>
            <label className={styles.fieldGroup}>
              <span className={styles.label}>{t('cardPage.quantity')}</span>
              <span className="field">
                <input
                  type="number"
                  min={1}
                  max={MAX_QUANTITY}
                  value={quantity}
                  onChange={(event) =>
                    setQuantity(
                      Math.max(1, Math.min(MAX_QUANTITY, Number(event.target.value) || 1)),
                    )
                  }
                  required
                />
              </span>
            </label>

            <div className={styles.fieldGroup}>
              <span className={styles.label}>{t('deckPage.finish')}</span>
              <div className={styles.segmented} role="group" aria-label={t('deckPage.finish')}>
                {FINISHES.map((option) => (
                  <button
                    key={option}
                    type="button"
                    aria-pressed={finish === option}
                    onClick={() => setFinish(option)}
                  >
                    {t(`deckPage.finishes.${option}`)}
                  </button>
                ))}
              </div>
            </div>

            <label className={styles.fieldGroup}>
              <span className={styles.label}>{t('collection.condition')}</span>
              <span className="field">
                <select
                  value={condition}
                  onChange={(event) =>
                    setCondition(event.target.value as (typeof CONDITIONS)[number])
                  }
                >
                  {CONDITIONS.map((option) => (
                    <option key={option} value={option}>
                      {t(`collection.conditions.${option}`)}
                    </option>
                  ))}
                </select>
              </span>
            </label>

            <label className={styles.fieldGroup}>
              <span className={styles.label}>{t('collection.language')}</span>
              <span className="field">
                <select
                  value={language}
                  onChange={(event) =>
                    setLanguage(event.target.value as (typeof LANGUAGES)[number])
                  }
                >
                  {LANGUAGES.map((option) => (
                    <option key={option} value={option}>
                      {t(`collection.languages.${option}`)}
                    </option>
                  ))}
                </select>
              </span>
            </label>
          </div>

          {added != null ? (
            <p className={styles.success} role="status">
              {t('collection.added', { count: added, name: cardName })}
            </p>
          ) : null}
          {add.isError ? <FormAlert tone="error">{messageFor(add.error)}</FormAlert> : null}

          <div className={styles.actions}>
            <button className="button primary" type="submit" disabled={add.isPending}>
              {add.isPending ? t('decks.saving') : t('collection.addToCollection')}
            </button>
          </div>
        </form>
      ) : null}
    </section>
  );
}
