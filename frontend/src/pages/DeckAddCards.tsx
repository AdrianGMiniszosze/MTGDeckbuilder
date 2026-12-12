import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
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
  published,
  isCommander,
  onAdd,
}: {
  disabled: boolean;
  published: boolean;
  isCommander: boolean;
  onAdd: (
    cardId: number,
    section: DeckSection,
    quantity: number,
    finish: DeckFinish,
  ) => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [term, setTerm] = useState('');
  const [section, setSection] = useState<DeckSection>('main');
  const [selectedCard, setSelectedCard] = useState<Card | null>(null);
  const query = useDebouncedValue(term.trim(), 250);
  const sections = isCommander
    ? SECTIONS.filter((option) => option !== 'sideboard')
    : SECTIONS;

  const search = useQuery({
    queryKey: ['deck-add-search', query],
    queryFn: ({ signal }) =>
      searchCards({ name: query, unique: true, pageSize: 8 }, signal),
    enabled: query.length >= 2,
  });

  return (
    <section className={`panel panel-inner ${styles.addPanel}`} aria-labelledby="deck-add-title">
      <h2 className={styles.addTitle} id="deck-add-title">
        {t('deckPage.addCards')}
      </h2>
      <div className={styles.addBarWrap}>
        <div className={styles.addBar}>
          <label className={`filter-field ${styles.addField}`}>
            <span className="filter-label">{t('deckPage.addSearch')}</span>
            <span className="field">
              <input
                type="search"
                value={term}
                placeholder={t('deckPage.addPlaceholder')}
                onChange={(event) => setTerm(event.target.value)}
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
        </div>

        {query.length >= 2 ? (
          <div className={styles.addResults} aria-live="polite">
            {search.isPending ? <p className={styles.addNote}>{t('common.loading')}</p> : null}
            {search.isError ? <FormAlert tone="error">{messageFor(search.error)}</FormAlert> : null}
            {search.data ? (
              search.data.cards.length === 0 ? (
                <p className={styles.addNote}>{t('deckPage.addEmpty')}</p>
              ) : (
                <ul className={styles.addList}>
                  {search.data.cards.map((card) => (
                    <li key={card.id ?? card.card_name}>
                      <button
                        className={styles.addResult}
                        type="button"
                        disabled={disabled || card.id == null}
                        onClick={() => setSelectedCard(card)}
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
              )
            ) : null}
          </div>
        ) : null}
      </div>

      <p className={styles.addNote}>{t('deckPage.addHint')}</p>
      {published ? <p className={styles.addHint}>{t('deckPage.editPublished')}</p> : null}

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
