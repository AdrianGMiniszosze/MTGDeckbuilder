import { useEffect, useRef, useState } from 'react';
import { useInfiniteQuery, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { getCard, searchCards, type Card } from '../api/cards';
import { completeDeckFrom, setDeckCompanion, type CompleteDeck } from '../api/decks';
import { CardArtwork } from '../components/CardArtwork';
import { FormAlert } from '../components/FormAlert';
import { ManaCost } from '../components/ManaCost';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useCardHoverPreview } from '../hooks/useCardHoverPreview';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './CommanderPickerDialog.module.css';

/** Single-select picker for the deck companion (Commander UI). */
export function CompanionPickerDialog({
  deck,
  commanderFormat,
  onClose,
}: {
  deck: CompleteDeck;
  commanderFormat: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [dialogEl, setDialogEl] = useState<HTMLDialogElement | null>(null);
  const initialId = deck.companion_card_id ?? null;
  const [term, setTerm] = useState('');
  const query = useDebouncedValue(term.trim(), 250);
  const [selectedId, setSelectedId] = useState<number | null>(initialId);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    element.showModal();
    setDialogEl(element);
    return () => element.close();
  }, []);

  const search = useInfiniteQuery({
    queryKey: ['companion-search', deck.format ?? null, query],
    queryFn: ({ pageParam, signal }) =>
      searchCards(
        {
          name: query || undefined,
          keywords: 'companion',
          unique: true,
          formatId: deck.format ?? undefined,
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
  });

  const currentCard = useQuery({
    queryKey: ['card', initialId],
    queryFn: () => getCard(initialId as number),
    enabled: initialId != null,
  });

  const loadedCards = search.data?.pages.flatMap((page) => page.cards) ?? [];
  const deckCards = [
    ...(deck.main_board ?? []),
    ...(deck.side_board ?? []),
  ];
  const deckCardIds = new Set(deckCards.map((card) => card.card_id));
  const deckOracleIds = new Set(
    deckCards
      .map((card) => card.oracle_id)
      .filter((id): id is string => Boolean(id)),
  );
  const unavailable = (card: Card) => {
    if (card.id == null) return true;
    if (commanderFormat && (card.card_name ?? '').toLowerCase().includes('lutri')) return true;
    if (deckCardIds.has(card.id)) return true;
    return Boolean(card.oracle_id && deckOracleIds.has(card.oracle_id));
  };
  const hiddenCount = loadedCards.filter(unavailable).length;
  const visibleCards = loadedCards.filter((card) => !unavailable(card));
  const total = Math.max(
    visibleCards.length,
    (search.data?.pages[0]?.total_count ?? 0) - hiddenCount,
  );
  const selectedCard: Card | undefined =
    selectedId == null
      ? undefined
      : selectedId === initialId
        ? currentCard.data
        : loadedCards.find((card) => card.id === selectedId);

  const save = async (event: React.FormEvent) => {
    event.preventDefault();
    if (saving || selectedId == null || selectedId === initialId || deck.id == null) return;
    setSaving(true);
    setError(null);
    try {
      const updated = await setDeckCompanion(deck.id, selectedId);
      queryClient.setQueryData(['deck', deck.id], completeDeckFrom(updated));
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['deck', deck.id] });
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
      aria-labelledby="companion-picker-title"
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <form className={styles.body} onSubmit={save}>
        <div className={styles.head}>
          <h2 id="companion-picker-title">{t('deckPage.companionPickerTitle')}</h2>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            onClick={onClose}
          >
            ×
          </button>
        </div>
        <p className={styles.hint}>{t('deckPage.companionPickerHint')}</p>

        <label className="filter-field">
          <span className="filter-label">{t('deckPage.addSearch')}</span>
          <span className="field">
            <input
              type="search"
              value={term}
              placeholder={t('deckPage.companionSearchPlaceholder')}
              onChange={(event) => setTerm(event.target.value)}
              autoComplete="off"
              autoFocus
            />
          </span>
        </label>

        {selectedId != null ? (
          <div className={styles.selected}>
            <span className={styles.selectedLabel}>{t('deckPage.companionSelected')}</span>
            <div className={styles.chips}>
              <button
                className={styles.chip}
                data-testid="companion-chip"
                type="button"
                onClick={() => setSelectedId(null)}
              >
                {selectedCard?.card_name ?? `#${selectedId}`}{' '}
                <span aria-hidden="true">×</span>
              </button>
            </div>
          </div>
        ) : null}

        <div className={styles.results}>
          {search.isPending ? <p className={styles.hint}>{t('common.loading')}</p> : null}
          {search.isError ? (
            <FormAlert tone="error">{messageFor(search.error)}</FormAlert>
          ) : null}
          {search.data ? (
            visibleCards.length === 0 ? (
              <div>
                <p className={styles.hint}>{t('deckPage.companionEmpty')}</p>
                {search.hasNextPage ? (
                  <button
                    className={`button ghost ${styles.loadMore}`}
                    type="button"
                    disabled={search.isFetchingNextPage}
                    onClick={() => void search.fetchNextPage()}
                  >
                    {search.isFetchingNextPage ? t('common.loading') : t('deckPage.addLoadMore')}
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
                    const active = selectedId === card.id;
                    return (
                      <li key={card.id}>
                        <CompanionResult
                          card={card}
                          active={active}
                          onSelect={() => {
                            setError(null);
                            setSelectedId(card.id as number);
                          }}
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
                    {search.isFetchingNextPage ? t('common.loading') : t('deckPage.addLoadMore')}
                  </button>
                ) : null}
              </>
            )
          ) : null}
        </div>

        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button primary"
            type="submit"
            disabled={saving || selectedId == null || selectedId === initialId}
          >
            {saving ? t('decks.saving') : t('deckPage.saveCompanion')}
          </button>
        </div>
      </form>
    </dialog>
  );
}

function CompanionResult({
  card,
  active,
  onSelect,
  container,
}: {
  card: Card;
  active: boolean;
  onSelect: () => void;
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
        onClick={onSelect}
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
