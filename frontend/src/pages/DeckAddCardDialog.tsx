import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import {
  getCard,
  type Card,
  type CardPrinting,
} from '../api/cards';
import type { DeckFinish, DeckSection } from '../api/decks';
import { CardArtwork } from '../components/CardArtwork';
import { CardPrintings } from '../components/CardPrintings';
import { FormAlert } from '../components/FormAlert';
import { ManaCost, ManaText } from '../components/ManaCost';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckAddCardDialog.module.css';

const SECTIONS: DeckSection[] = ['main', 'sideboard', 'maybeboard'];
const FINISHES: DeckFinish[] = ['nonfoil', 'foil', 'etched'];
const MAX_QUANTITY = 99;

export function DeckAddCardDialog({
  card,
  defaultSection,
  isCommander,
  onClose,
  onConfirm,
}: {
  card: Card;
  defaultSection: DeckSection;
  isCommander: boolean;
  onClose: () => void;
  onConfirm: (
    cardId: number,
    section: DeckSection,
    quantity: number,
    finish: DeckFinish,
  ) => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [printing, setPrinting] = useState<CardPrinting | null>(null);
  const [quantity, setQuantity] = useState(1);
  const sections = isCommander
    ? SECTIONS.filter((option) => option !== 'sideboard')
    : SECTIONS;
  const [section, setSection] = useState<DeckSection>(
    isCommander && defaultSection === 'sideboard' ? 'main' : defaultSection,
  );
  const [finish, setFinish] = useState<DeckFinish>('nonfoil');

  const detail = useQuery({
    queryKey: ['card', card.id],
    queryFn: () => getCard(card.id as number),
    enabled: card.id != null,
  });

  useEffect(() => {
    dialogRef.current?.showModal();
  }, []);

  const base = detail.data;
  const shown = base
    ? printing
      ? {
          ...base,
          id: printing.id,
          set_name: printing.set_name,
          set_code: printing.set_code,
          collector_number: printing.collector_number,
          released_at: printing.released_at,
          rarity: printing.rarity,
          image_url: printing.image_url,
        }
      : base
    : null;

  const face = shown?.card_faces?.[0];
  const name = shown?.card_name ?? card.card_name;
  const typeLine = face?.type_line ?? shown?.type_line ?? '';
  const text = face?.oracle_text ?? shown?.card_text ?? '';
  const power = face?.power ?? shown?.power;
  const toughness = face?.toughness ?? shown?.toughness;
  const setLine = [shown?.set_name, shown?.set_code?.toUpperCase(), shown?.collector_number ? `#${shown.collector_number}` : null]
    .filter(Boolean)
    .join(' · ');

  return (
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="deck-add-card-title"
      onClose={onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <h2 id="deck-add-card-title">
            {t('deckPage.addCardTitle', { name })}
          </h2>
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
          <p className={styles.note} role="status">
            {t('common.loading')}
          </p>
        ) : detail.isError ? (
          <FormAlert tone="error">{messageFor(detail.error)}</FormAlert>
        ) : shown ? (
          <>
            <div className={styles.layout}>
              <CardArtwork
                className={styles.art}
                imageUrl={shown.image_url}
                layout={shown.layout}
                alt={name}
                size="large"
              />
              <div className={styles.info}>
                <ManaCost value={shown.mana_cost} />
                <p className={styles.typeLine}>{typeLine}</p>
                <ManaText value={text} className={styles.text} />
                {power && toughness ? (
                  <p className={styles.stats}>
                    {power}/{toughness}
                  </p>
                ) : null}
                <p className={styles.printingLine}>{setLine}</p>

                <div className={styles.controls}>
                  <div>
                    <span className={styles.label}>{t('deckPage.quantity')}</span>
                    <div className={styles.qtyStepper}>
                      <button
                        className={styles.qtyButton}
                        type="button"
                        aria-label={t('deckPage.decreaseQuantity')}
                        disabled={quantity <= 1}
                        onClick={() => setQuantity((value) => Math.max(1, value - 1))}
                      >
                        −
                      </button>
                      <span className={styles.qtyValue}>{quantity}</span>
                      <button
                        className={styles.qtyButton}
                        type="button"
                        aria-label={t('deckPage.increaseQuantity')}
                        disabled={quantity >= MAX_QUANTITY}
                        onClick={() =>
                          setQuantity((value) => Math.min(MAX_QUANTITY, value + 1))
                        }
                      >
                        +
                      </button>
                    </div>
                  </div>

                  <div>
                    <span className={styles.label}>{t('deckPage.addTo')}</span>
                    <div
                      className="segmented-control"
                      role="group"
                      aria-label={t('deckPage.addTo')}
                    >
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

                  <div>
                    <span className={styles.label}>{t('deckPage.finish')}</span>
                    <div
                      className="segmented-control"
                      role="group"
                      aria-label={t('deckPage.finish')}
                    >
                      {FINISHES.map((option) => (
                        <button
                          key={option}
                          className="segment-button"
                          type="button"
                          aria-pressed={finish === option}
                          onClick={() => setFinish(option)}
                        >
                          {t(`deckPage.finishes.${option}`)}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>

                <div className={styles.footer}>
                  <button className="button ghost" type="button" onClick={onClose}>
                    {t('common.cancel')}
                  </button>
                  <button
                    className="button primary"
                    type="button"
                    disabled={shown.id == null}
                    onClick={() => {
                      if (shown.id == null) return;
                      onConfirm(shown.id, section, quantity, finish);
                      onClose();
                    }}
                  >
                    {t('deckPage.addCopies', { count: quantity })}
                  </button>
                </div>
              </div>
            </div>

            <CardPrintings
              card={shown}
              onPrintingSelect={setPrinting}
              navigateOnSelect={false}
            />
          </>
        ) : null}
      </div>
    </dialog>
  );
}
