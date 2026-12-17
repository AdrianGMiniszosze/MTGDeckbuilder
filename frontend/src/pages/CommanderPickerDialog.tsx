import { useEffect, useRef, useState } from 'react';
import { useInfiniteQuery, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { searchCards, getCard, type Card } from '../api/cards';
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
import {
  canHavePartner,
  isCompatiblePartner,
  needsPartner,
  partnerWithName,
  type CommanderCandidate,
} from './commanderPairing';
import styles from './CommanderPickerDialog.module.css';

interface CommanderPick extends CommanderCandidate {
  imageUrl?: string | null;
  layout?: string | null;
  manaCost?: string | null;
}

function toPick(card: Card): CommanderPick {
  return {
    id: card.id as number,
    name: card.card_name ?? `#${card.id}`,
    imageUrl: card.image_url,
    layout: card.layout,
    manaCost: card.mana_cost,
    typeLine: card.type_line,
    cardText: card.card_text,
  };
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
  const [partnerMode, setPartnerMode] = useState(false);
  const [pairingError, setPairingError] = useState<string | null>(null);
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

  const search = useInfiniteQuery({
    queryKey: ['commander-search', query, partnerMode],
    queryFn: ({ pageParam, signal }) =>
      searchCards(
        {
          name: query,
          unique: true,
          commanderOnly: true,
          pageSize: 24,
          pageNumber: pageParam,
        },
        signal,
      ),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.page_info?.has_next_page
        ? lastPage.page_info.current_page + 1
        : undefined,
    enabled: query.length >= 2,
  });

  const firstId = selected[0]?.id ?? null;
  const firstDetail = useQuery({
    queryKey: ['card', firstId],
    queryFn: () => getCard(firstId as number),
    enabled: firstId != null && selected[0]?.cardText == null,
  });
  const first = selected[0]
    ? { ...selected[0], cardText: selected[0].cardText ?? firstDetail.data?.card_text }
    : null;
  const firstCanPair = first != null && canHavePartner(first);
  const backgroundAlone = selected.length === 1 && needsPartner(selected[0]);
  const loadedCards = search.data?.pages.flatMap((page) => page.cards) ?? [];
  const visibleCards = loadedCards.filter((card) => {
    if (card.id == null) return false;
    if (!partnerMode || first == null) return true;
    return isCompatiblePartner(first, toPick(card));
  });
  const total = search.data?.pages[0]?.total_count ?? 0;

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    element.showModal();
    setDialogEl(element);
    return () => element.close();
  }, []);

  const toggle = (card: Card) => {
    if (card.id == null) return;
    const pick = toPick(card);
    setPairingError(null);

    const existing = selected.find((item) => item.id === pick.id);
    if (existing) {
      const next = selected.filter((item) => item.id !== pick.id);
      setSelected(next);
      if (next.length < 2) setPartnerMode(false);
      return;
    }

    if (selected.length === 0) {
      setSelected([pick]);
      return;
    }

    if (selected.length === 1) {
      const current = selected[0];
      if (partnerMode) {
        if (isCompatiblePartner(current, pick)) {
          setSelected([current, pick]);
        } else {
          setPairingError(
            t('deckPage.commanderPairInvalid', {
              first: current.name,
              second: pick.name,
            }),
          );
        }
        return;
      }
      setSelected([pick]);
      return;
    }

    setPairingError(t('deckPage.commanderPairFull'));
  };

  const startPartner = () => {
    if (first == null) return;
    setPairingError(null);
    setPartnerMode(true);
    const target = partnerWithName(first);
    if (target != null) setTerm(target);
  };

  const stopPartner = () => {
    setPairingError(null);
    setPartnerMode(false);
  };

  const save = async (event: React.FormEvent) => {
    event.preventDefault();
    if (
      saving ||
      selected.length === 0 ||
      backgroundAlone ||
      deck.id == null ||
      deck.format == null
    ) {
      return;
    }
    setSaving(true);
    setError(null);
    try {
      let version = deck.version;
      for (const pick of selected) {
        if (!deck.main_board.some((card) => card.card_id === pick.id)) {
          const updated = await addCardToDeck(
            deck.id,
            {
              card_id: pick.id,
              quantity: 1,
              section: 'main',
              finish: 'nonfoil',
            },
            version,
          );
          version = updated.version ?? version;
        }
      }
      const updatedDeck = await updateDeck(
        deck.id,
        {
          deck_name: deck.deck_name,
          format: deck.format,
          description: deck.description ?? undefined,
          tournament: deck.tournament ?? undefined,
          parent_deck_id: deck.parent_deck_id ?? undefined,
          commander_card_ids: selected.map((pick) => pick.id),
        },
        version,
      );
      version = updatedDeck.version ?? version;
      if (deck.folder_id != null) {
        await moveDeckToFolder(deck.id, deck.folder_id, version);
      }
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
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="commander-picker-title"
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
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
                  data-testid="commander-chip"
                  type="button"
                  onClick={() => {
                    const next = selected.filter((item) => item.id !== pick.id);
                    setSelected(next);
                    if (next.length < 2) setPartnerMode(false);
                  }}
                >
                  {pick.name} <span aria-hidden="true">×</span>
                </button>
              ))}
            </div>

            {selected.length === 1 ? (
              <div className={styles.partnerRow}>
                {firstCanPair ? (
                  partnerMode ? (
                    <button className="button ghost" type="button" onClick={stopPartner}>
                      {t('deckPage.commanderPartnerCancel')}
                    </button>
                  ) : (
                    <button className="button ghost" type="button" onClick={startPartner}>
                      {t('deckPage.commanderAddPartner')}
                    </button>
                  )
                ) : null}
                {partnerMode ? (
                  <p className={styles.hint}>
                    {t('deckPage.commanderPartnerHint', { name: first?.name ?? '' })}
                  </p>
                ) : null}
                {backgroundAlone ? (
                  <p className={styles.hint}>{t('deckPage.commanderBackgroundNeedsPartner')}</p>
                ) : null}
              </div>
            ) : (
              <p className={styles.hint}>{t('deckPage.commanderPairComplete')}</p>
            )}
          </div>
        ) : null}

        {query.length >= 2 ? (
          <div className={styles.results}>
            {search.isPending ? <p className={styles.hint}>{t('common.loading')}</p> : null}
            {search.isError ? (
              <FormAlert tone="error">{messageFor(search.error)}</FormAlert>
            ) : null}
            {search.data ? (
              visibleCards.length === 0 ? (
                <div>
                  <p className={styles.hint}>
                    {partnerMode && loadedCards.length > 0
                      ? t('deckPage.commanderNoPartnerMatch')
                      : t('deckPage.commanderEmpty')}
                  </p>
                  {search.hasNextPage ? (
                    <button
                      className={`button ghost ${styles.loadMore}`}
                      type="button"
                      disabled={search.isFetchingNextPage}
                      onClick={() => void search.fetchNextPage()}
                    >
                      {search.isFetchingNextPage
                        ? t('common.loading')
                        : t('deckPage.addLoadMore')}
                    </button>
                  ) : null}
                </div>
              ) : (
                <>
                  <p className={styles.hint}>
                    {t('deckPage.addMatches', { shown: visibleCards.length, total })}
                  </p>
                  <ul className={styles.list}>
                    {visibleCards.map((card) => {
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
                  {search.hasNextPage ? (
                    <button
                      className={`button ghost ${styles.loadMore}`}
                      type="button"
                      disabled={search.isFetchingNextPage}
                      onClick={() => void search.fetchNextPage()}
                    >
                      {search.isFetchingNextPage
                        ? t('common.loading')
                        : t('deckPage.addLoadMore')}
                    </button>
                  ) : null}
                </>
              )
            ) : null}
          </div>
        ) : (
          <p className={styles.hint}>{t('deckPage.addHint')}</p>
        )}

        {pairingError ? <FormAlert tone="error">{pairingError}</FormAlert> : null}
        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button primary"
            type="submit"
            disabled={saving || selected.length === 0 || backgroundAlone}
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
