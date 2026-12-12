import { useEffect, useMemo, useRef, useState } from 'react';import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { getDeck, moveDeckToFolder, setDeckCover, updateDeck } from '../api/decks';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckEditDialog.module.css';

/**
 * Edits a deck's name and cover. The cover is the art crop of a card that
 * belongs to the deck; "automatic" clears the manual choice so the server
 * derives it again.
 */
export function DeckEditDialog({
  deckId,
  onClose,
  onSaved,
}: {
  deckId: number;
  onClose: () => void;
  onSaved?: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const initialized = useRef(false);
  const scrolledToCover = useRef(false);
  const selectedCoverRef = useRef<HTMLButtonElement>(null);
  const [name, setName] = useState('');
  const [cover, setCover] = useState<number | null>(null);
  const [coverTouched, setCoverTouched] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [saving, setSaving] = useState(false);

  const deck = useQuery({ queryKey: ['deck', deckId], queryFn: () => getDeck(deckId) });

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    element.showModal();
    return () => element.close();
  }, []);

  useEffect(() => {
    if (!deck.data || initialized.current) return;
    initialized.current = true;
    setName(deck.data.deck_name ?? '');
    setCover(deck.data.cover_card_id ?? null);
  }, [deck.data]);

  const cards = useMemo(() => {
    const rows = [
      ...(deck.data?.main_board ?? []),
      ...(deck.data?.side_board ?? []),
      ...(deck.data?.maybe_board ?? []),
    ];
    const seen = new Set<number>();
    const unique = [];
    for (const row of rows) {
      if (seen.has(row.card_id)) continue;
      seen.add(row.card_id);
      unique.push(row);
    }
    return unique;
  }, [deck.data]);

  // Bring the current cover into view once, so the selection is not hidden.
  useEffect(() => {
    if (!initialized.current || scrolledToCover.current) return;
    const selected = selectedCoverRef.current;
    if (selected && typeof selected.scrollIntoView === 'function') {
      selected.scrollIntoView({ block: 'nearest' });
      scrolledToCover.current = true;
    }
  }, [deck.data, cover]);

  const validName = name.trim().length > 0;

  const save = async (event: React.FormEvent) => {
    event.preventDefault();
    const data = deck.data;
    if (!data || !validName || saving) return;
    setSaving(true);
    setError(null);
    try {
      if (data.format == null) throw new Error(t('decks.formatsError'));
      if (name.trim() !== (data.deck_name ?? '')) {
        await updateDeck(deckId, {
          deck_name: name.trim(),
          format: data.format,
          is_private: data.is_private,
          description: data.description ?? undefined,
          tournament: data.tournament ?? undefined,
          parent_deck_id: data.parent_deck_id ?? undefined,
        });
        // The update mapper does not carry folder_id; restore it explicitly.
        if (data.folder_id != null) await moveDeckToFolder(deckId, data.folder_id);
      }
      if (coverTouched) await setDeckCover(deckId, cover);
      await queryClient.invalidateQueries({ queryKey: ['deck', deckId] });
      await queryClient.invalidateQueries({ queryKey: ['decks'] });
      await queryClient.invalidateQueries({ queryKey: ['folders'] });
      onSaved?.();
      onClose();
    } catch (cause) {
      setError(cause);
    } finally {
      setSaving(false);
    }
  };

  return (
    <dialog ref={dialogRef} className={styles.dialog} onCancel={onClose}>
      <form className={styles.body} onSubmit={save}>
        <div className={styles.head}>
          <h2>{t('decks.editTitle')}</h2>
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

        <label className="filter-field">
          <span className="filter-label">{t('decks.name')}</span>
          <span className="field">
            <input
              value={name}
              maxLength={100}
              onChange={(event) => setName(event.target.value)}
              autoFocus
              required
            />
          </span>
        </label>

        <fieldset className={styles.coverField}>
          <legend className="filter-label">{t('decks.editCover')}</legend>
          <p className={styles.hint}>{t('decks.editCoverHint')}</p>
          {deck.isPending ? <p className={styles.hint}>{t('common.loading')}</p> : null}
          {coverTouched && cover === null ? (
            <p className={styles.autoActive}>{t('decks.editAutoSelected')}</p>
          ) : null}
          <div className={styles.covers} role="radiogroup" aria-label={t('decks.editCover')}>
            {cards.map((card) => (
              <button
                key={card.card_id}
                ref={cover === card.card_id ? selectedCoverRef : undefined}
                className={styles.coverOption}
                type="button"
                role="radio"
                aria-checked={cover === card.card_id}
                aria-label={card.card_name ?? `#${card.card_id}`}
                title={card.card_name ?? undefined}
                onClick={() => {
                  setCover(card.card_id);
                  setCoverTouched(true);
                }}
              >
                {card.art_crop_url || card.image_url ? (
                  <img
                    src={card.art_crop_url ?? card.image_url ?? ''}
                    alt=""
                    loading="lazy"
                    decoding="async"
                  />
                ) : (
                  <span>{card.card_name?.slice(0, 1)}</span>
                )}
              </button>
            ))}
          </div>
          <button
            className={styles.autoButton}
            type="button"
            aria-pressed={coverTouched && cover === null}
            onClick={() => {
              setCover(null);
              setCoverTouched(true);
            }}
          >
            {t('decks.editAutoCover')}
          </button>
        </fieldset>

        {deck.data?.status === 'published' ? (
          <p className={styles.hint}>{t('decks.renameDraftWarning')}</p>
        ) : null}
        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button primary"
            type="submit"
            disabled={saving || deck.isPending || !validName}
          >
            {saving ? t('decks.saving') : t('common.save')}
          </button>
        </div>
      </form>
    </dialog>
  );
}
