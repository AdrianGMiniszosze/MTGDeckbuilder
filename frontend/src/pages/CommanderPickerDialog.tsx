import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { searchCards, type Card } from '../api/cards';
import {
  addCardToDeck,
  moveDeckToFolder,
  updateDeck,
  type CompleteDeck,
} from '../api/decks';
import { CardArtwork } from '../components/CardArtwork';
import { FormAlert } from '../components/FormAlert';
import { ManaCost } from '../components/ManaCost';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useCardHoverPreview } from '../hooks/useCardHoverPreview';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './CommanderPickerDialog.module.css';

interface CommanderPick {
  id: number;
  name: string;
  imageUrl?: string | null;
  layout?: string | null;
  manaCost?: string | null;
  typeLine?: string | null;
}

export function CommanderPickerDialog({
  deck,
  onClose,
}: {
  deck: CompleteDeck;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [dialogEl, setDialogEl] = useState<HTMLDialogElement | null>(null);
  const [term, setTerm] = useState('');
  const query = useDebouncedValue(term.trim(), 250);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [selected, setSelected] = useState<CommanderPick[]>(() =>
    (deck.commander_card_ids ?? [])
      .map((id) => deck.main_board.find((card) => card.card_id === id))
      .filter((card): card is NonNullable<typeof card> => card != null)
      .map((card) => ({
        id: card.card_id,
        name: card.card_name ?? `#${card.card_id}`,
        imageUrl: card.image_url,
        layout: card.layout,
        manaCost: card.mana_cost,
        typeLine: card.type_line,
      })),
  );

  const search = useQuery({
    queryKey: ['commander-search', query],
    queryFn: ({ signal }) =>
      searchCards({ name: query, unique: true, commanderOnly: true, pageSize: 8 }, signal),
    enabled: query.length >= 2,
  });

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    element.showModal();
    setDialogEl(element);
    return () => element.close();
  }, []);

  const toggle = (card: Card) => {
    if (card.id == null) return;
    const pick: CommanderPick = {
      id: card.id,
      name: card.card_name ?? `#${card.id}`,
      imageUrl: card.image_url,
      layout: card.layout,
      manaCost: card.mana_cost,
      typeLine: card.type_line,
    };
    setSelected((current) => {
      if (current.some((item) => item.id === pick.id)) {
        return current.filter((item) => item.id !== pick.id);
      }
      if (current.length >= 2) return current;
      return [...current, pick];
    });
  };

  const save = async (event: React.FormEvent) => {
    event.preventDefault();
    if (saving || selected.length === 0 || deck.id == null || deck.format == null) return;
    setSaving(true);
    setError(null);
    try {
      for (const pick of selected) {
        if (!deck.main_board.some((card) => card.card_id === pick.id)) {
          await addCardToDeck(deck.id, {
            card_id: pick.id,
            quantity: 1,
            section: 'main',
            finish: 'nonfoil',
          });
        }
      }
      await updateDeck(deck.id, {
        deck_name: deck.deck_name,
        format: deck.format,
        description: deck.description ?? undefined,
        tournament: deck.tournament ?? undefined,
        parent_deck_id: deck.parent_deck_id ?? undefined,
        commander_card_ids: selected.map((pick) => pick.id),
      });
      if (deck.folder_id != null) await moveDeckToFolder(deck.id, deck.folder_id);
      await queryClient.invalidateQueries({ queryKey: ['deck', deck.id] });
      await queryClient.invalidateQueries({ queryKey: ['decks'] });
      onClose();
    } catch (cause) {
      setError(cause);
    } finally {
      setSaving(false);
    }
  };

  return (
    <dialog ref={dialogRef} className={styles.dialog} aria-labelledby="commander-picker-title">
      <form className={styles.body} onSubmit={save}>
        <div className={styles.head}>
          <h2 id="commander-picker-title">{t('deckPage.commanderPickerTitle')}</h2>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            onClick={onClose}
          >
            ×
          </button>
        </div>
        <p className={styles.hint}>{t('deckPage.commanderPickerHint')}</p>

        <label className="filter-field">
          <span className="filter-label">{t('deckPage.addSearch')}</span>
          <span className="field">
            <input
              type="search"
              value={term}
              placeholder={t('deckPage.commanderSearchPlaceholder')}
              onChange={(event) => setTerm(event.target.value)}
              autoComplete="off"
              autoFocus
            />
          </span>
        </label>

        {selected.length > 0 ? (
          <div className={styles.selected}>
            <span className={styles.selectedLabel}>{t('deckPage.commanderSelected')}</span>
            <div className={styles.chips}>
              {selected.map((pick) => (
                <button
                  key={pick.id}
                  className={styles.chip}
                  type="button"
                  onClick={() => setSelected((current) => current.filter((item) => item.id !== pick.id))}
                >
                  {pick.name} <span aria-hidden="true">×</span>
                </button>
              ))}
            </div>
          </div>
        ) : null}

        {query.length >= 2 ? (
          <div className={styles.results}>
            {search.isPending ? <p className={styles.hint}>{t('common.loading')}</p> : null}
            {search.isError ? (
              <FormAlert tone="error">{messageFor(search.error)}</FormAlert>
            ) : null}
            {search.data ? (
              search.data.cards.length === 0 ? (
                <p className={styles.hint}>{t('deckPage.commanderEmpty')}</p>
              ) : (
                <ul className={styles.list}>
                  {search.data.cards.map((card) => {
                    if (card.id == null) return null;
                    const active = selected.some((item) => item.id === card.id);
                    return (
                      <li key={card.id}>
                        <CommanderResult
                          card={card}
                          active={active}
                          onToggle={() => toggle(card)}
                          container={dialogEl}
                        />
                      </li>
                    );
                  })}
                </ul>
              )
            ) : null}
          </div>
        ) : (
          <p className={styles.hint}>{t('deckPage.addHint')}</p>
        )}

        {selected.length >= 2 ? (
          <p className={styles.hint}>{t('deckPage.commanderLimit')}</p>
        ) : null}
        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button primary"
            type="submit"
            disabled={saving || selected.length === 0}
          >
            {saving ? t('decks.saving') : t('deckPage.saveCommander')}
          </button>
        </div>
      </form>
    </dialog>
  );
}

function CommanderResult({
  card,
  active,
  onToggle,
  container,
}: {
  card: Card;
  active: boolean;
  onToggle: () => void;
  container: HTMLElement | null;
}) {
  const preview = useCardHoverPreview({
    imageUrl: card.image_url,
    layout: card.layout,
    alt: card.card_name ?? '',
    container,
  });

  return (
    <>
      <button
        className={`${styles.result} ${active ? styles.resultActive : ''}`}
        type="button"
        aria-pressed={active}
        onClick={onToggle}
        onMouseEnter={preview.show}
        onMouseMove={preview.track}
        onMouseLeave={preview.hide}
      >
        <CardArtwork
          className={styles.thumb}
          imageUrl={card.image_url}
          layout={card.layout}
          size="small"
          alt=""
          fallbackLabel={card.card_name?.slice(0, 1)}
        />
        <span className={styles.resultText}>
          <span className={styles.resultName}>{card.card_name}</span>
          <span className={styles.resultType}>{card.type_line}</span>
        </span>
        <ManaCost value={card.mana_cost} className={styles.mana} />
      </button>
      {preview.node}
    </>
  );
}
