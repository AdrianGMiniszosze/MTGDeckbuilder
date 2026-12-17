import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useInfiniteQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { searchCards, type Card } from '../api/cards';
import type { DeckFinish, DeckSection } from '../api/decks';
import { FormAlert } from '../components/FormAlert';
import { CardArtwork } from '../components/CardArtwork';
import { ManaCost } from '../components/ManaCost';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { DeckAddCardDialog } from './DeckAddCardDialog';
import styles from './DeckPage.module.css';

const SECTIONS: DeckSection[] = ['main', 'sideboard', 'maybeboard'];

export function DeckAddCards({
  disabled,
  isCommander,
  onAdd,
  companionControl,
}: {
  disabled: boolean;
  isCommander: boolean;
  onAdd: (
    cardId: number,
    section: DeckSection,
    quantity: number,
    finish: DeckFinish,
  ) => void;
  companionControl?: ReactNode;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [term, setTerm] = useState('');
  const [section, setSection] = useState<DeckSection>('main');
  const [selectedCard, setSelectedCard] = useState<Card | null>(null);
  const [resultsOpen, setResultsOpen] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);
  const query = useDebouncedValue(term.trim(), 250);
  const sections = isCommander
    ? SECTIONS.filter((option) => option !== 'sideboard')
    : SECTIONS;

  useEffect(() => {
    if (!resultsOpen) return;
    const onPointerDown = (event: PointerEvent) => {
      if (!wrapRef.current?.contains(event.target as Node)) {
        setResultsOpen(false);
      }
    };
    document.addEventListener('pointerdown', onPointerDown, true);
    return () => document.removeEventListener('pointerdown', onPointerDown, true);
  }, [resultsOpen]);

  const search = useInfiniteQuery({
    queryKey: ['deck-add-search', query],
    queryFn: ({ pageParam, signal }) =>
      searchCards(
        { name: query, unique: true, pageSize: 20, pageNumber: pageParam },
        signal,
      ),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.page_info?.has_next_page
        ? lastPage.page_info.current_page + 1
        : undefined,
    enabled: query.length >= 2,
  });
  const results = search.data?.pages.flatMap((page) => page.cards) ?? [];
  const total = search.data?.pages[0]?.total_count ?? 0;

  return (
    <section className={`panel panel-inner ${styles.addPanel}`} aria-labelledby="deck-add-title">
      <h2 className="sr-only" id="deck-add-title">
        {t('deckPage.addCards')}
      </h2>
      <div className={styles.addBarWrap} ref={wrapRef}>
        <div className={styles.addBar}>
          <label className={`filter-field ${styles.addField}`}>
            <span className="filter-label">{t('deckPage.addSearch')}</span>
            <span className="field">
              <input
                type="search"
                value={term}
                placeholder={t('deckPage.addPlaceholder')}
                onChange={(event) => {
                  setTerm(event.target.value);
                  setResultsOpen(true);
                }}
                onFocus={() => {
                  if (term.trim().length >= 2) setResultsOpen(true);
                }}
                autoComplete="off"
              />
            </span>
          </label>
          <div className="segmented-control" role="group" aria-label={t('deckPage.addTo')}>
            {sections.map((option) => (
              <button
                key={option}
                className="segment-button"
                type="button"
                aria-pressed={section === option}
                onClick={() => setSection(option)}
              >
                {t(`decks.${option}`)}
              </button>
            ))}
          </div>
          {companionControl}
        </div>

        {query.length >= 2 && resultsOpen ? (
          <div className={styles.addResults} aria-live="polite">
            {search.isPending ? <p className={styles.addNote}>{t('common.loading')}</p> : null}
            {search.isError ? <FormAlert tone="error">{messageFor(search.error)}</FormAlert> : null}
            {search.data ? (
              results.length === 0 ? (
                <p className={styles.addNote}>{t('deckPage.addEmpty')}</p>
              ) : (
                <>
                  <p className={styles.addCount}>
                    {t('deckPage.addMatches', { shown: results.length, total })}
                  </p>
                  <ul className={styles.addList}>
                    {results.map((card) => (
                      <li key={card.id ?? card.card_name}>
                        <button
                          className={styles.addResult}
                          type="button"
                          disabled={disabled || card.id == null}
                          onClick={() => {
                            setSelectedCard(card);
                            setResultsOpen(false);
                          }}
                        >
                          <CardArtwork
                            className={styles.addThumb}
                            imageUrl={card.image_url}
                            layout={card.layout}
                            size="small"
                            alt=""
                            fallbackLabel={card.card_name?.slice(0, 1)}
                          />
                          <span className={styles.addText}>
                            <span className={styles.addName}>{card.card_name}</span>
                            <span className={styles.addType}>{card.type_line}</span>
                          </span>
                          <ManaCost value={card.mana_cost} className={styles.addMana} />
                        </button>
                      </li>
                    ))}
                  </ul>
                  {search.hasNextPage ? (
                    <button
                      className={`button ghost ${styles.addMore}`}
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
        ) : null}
      </div>

      {selectedCard ? (
        <DeckAddCardDialog
          card={selectedCard}
          defaultSection={section}
          isCommander={isCommander}
          onClose={() => setSelectedCard(null)}
          onConfirm={(cardId, chosenSection, quantity, finish) => {
            onAdd(cardId, chosenSection, quantity, finish);
            setSelectedCard(null);
          }}
        />
      ) : null}
    </section>
  );
}
