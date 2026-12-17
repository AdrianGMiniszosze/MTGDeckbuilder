import { useEffect, useId, useState } from 'react';
import { createPortal } from 'react-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { addCardToDeck, getDeck, listDraftDecks, type DeckSection } from '../api/decks';
import { FormAlert } from './FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './AddToDeckPanel.module.css';

const SECTIONS: DeckSection[] = ['main', 'sideboard', 'maybeboard'];
const MAX_QUANTITY = 99;

interface AddToDeckPanelProps {
  cardId: number | null;
  cardName: string;
}

/**
 * Adds to an existing draft only. Creating a deck belongs to the decks screen;
 * the form starts collapsed so reading the card stays the primary task.
 */
export function AddToDeckPanel({ cardId, cardName }: AddToDeckPanelProps) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const { status, user } = useSession();
  const location = useLocation();
  const queryClient = useQueryClient();
  const headingId = useId();
  const bodyId = `${headingId}-body`;

  const userId = user?.id ?? null;
  const decksQuery = useQuery({
    queryKey: ['decks', 'drafts', userId],
    queryFn: () => {
      if (userId == null) throw new Error('missing user id');
      return listDraftDecks(userId);
    },
    enabled: status === 'authenticated' && userId != null,
  });

  const [deckId, setDeckId] = useState<number | null>(null);
  const [section, setSection] = useState<DeckSection>('main');
  const [quantity, setQuantity] = useState(1);
  const [feedback, setFeedback] = useState<{ count: number; deck: string } | null>(null);
  const [leaving, setLeaving] = useState(false);
  const [open, setOpen] = useState(false);

  // The summary list has no card rows; only the selected deck needs its contents
  // to show how many copies of this printing it already holds.
  const deckQuery = useQuery({
    queryKey: ['deck', deckId],
    queryFn: () => {
      if (deckId == null) throw new Error('missing deck id');
      return getDeck(deckId);
    },
    enabled: open && status === 'authenticated' && deckId != null,
  });

  const decks = decksQuery.data?.decks ?? [];
  const selectedDeck = decks.find((deck) => deck.id === deckId) ?? null;
  const copies =
    deckQuery.data && cardId != null
      ? {
          main: deckQuery.data.main_board
            .filter((entry) => entry.card_id === cardId)
            .reduce((total, entry) => total + entry.quantity, 0),
          sideboard: (deckQuery.data.side_board ?? [])
            .filter((entry) => entry.card_id === cardId)
            .reduce((total, entry) => total + entry.quantity, 0),
          maybeboard: (deckQuery.data.maybe_board ?? [])
            .filter((entry) => entry.card_id === cardId)
            .reduce((total, entry) => total + entry.quantity, 0),
        }
      : null;
  const totalCopies = copies ? copies.main + copies.sideboard + copies.maybeboard : 0;

  useEffect(() => {
    if (decks.length === 0) {
      setDeckId(null);
      return;
    }
    if (deckId == null || !decks.some((deck) => deck.id === deckId)) {
      setDeckId(decks[0].id ?? null);
    }
  }, [decks, deckId]);

  const add = useMutation({
    mutationFn: () => {
      if (deckId == null || cardId == null) throw new Error('missing ids');
      return addCardToDeck(
        deckId,
        { card_id: cardId, quantity, section },
        deckQuery.data?.version,
      );
    },
    onMutate: () => setFeedback(null),
    onSuccess: () => {
      setFeedback({ count: quantity, deck: selectedDeck?.deck_name ?? '' });
      setQuantity(1);
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
      void queryClient.invalidateQueries({ queryKey: ['deck', deckId] });
    },
  });

  // A printing change reuses this component; do not carry the previous card's
  // success message, quantity or open state into it.
  useEffect(() => {
    setFeedback(null);
    setQuantity(1);
    setOpen(false);
    add.reset();
  }, [cardId]);

  // A confirmation is transient: show it, then fade it out before unmounting.
  useEffect(() => {
    if (!feedback) {
      setLeaving(false);
      return;
    }
    setLeaving(false);
    const fadeTimer = window.setTimeout(() => setLeaving(true), 4300);
    const removeTimer = window.setTimeout(() => setFeedback(null), 4700);
    return () => {
      window.clearTimeout(fadeTimer);
      window.clearTimeout(removeTimer);
    };
  }, [feedback]);

  const resetFeedback = () => {
    if (add.isError) add.reset();
    if (feedback) setFeedback(null);
  };

  const heading = (
    <h2 className="sr-only" id={headingId}>
      {t('cardPage.addToDeck')}
    </h2>
  );

  if (status === 'loading') {
    return (
      <section className={styles.section} aria-labelledby={headingId}>
        {heading}
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      </section>
    );
  }

  if (status !== 'authenticated' || user == null || user.id == null) {
    return (
      <section className={styles.section} aria-labelledby={headingId}>
        {heading}
        <div className={styles.noteRow}>
          <p className={styles.note}>{t('cardPage.noSession')}</p>
          <Link
            className="button"
            to="/login"
            state={{ from: `${location.pathname}${location.search}` }}
          >
            {t('cardPage.signIn')}
          </Link>
        </div>
      </section>
    );
  }

  if (decksQuery.isPending) {
    return (
      <section className={styles.section} aria-labelledby={headingId}>
        {heading}
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      </section>
    );
  }

  if (decksQuery.isError) {
    return (
      <section className={styles.section} aria-labelledby={headingId}>
        {heading}
        <div className={styles.inlineError}>
          <FormAlert tone="error">{messageFor(decksQuery.error)}</FormAlert>
          <button className="button" type="button" onClick={() => decksQuery.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      </section>
    );
  }

  if (decks.length === 0) {
    return (
      <section className={styles.section} aria-labelledby={headingId}>
        {heading}
        <div className={styles.noteRow}>
          <p className={styles.note}>{t('cardPage.noDrafts')}</p>
          <Link className="button" to="/decks">
            {t('cardPage.goToDecks')}
          </Link>
        </div>
      </section>
    );
  }

  return (
    <>
      <section className={styles.section} aria-labelledby={headingId}>
        {heading}
        <div className={styles.triggerRow}>
        <button
          className={`button ${open ? '' : 'primary'} ${styles.trigger}`}
          type="button"
          aria-expanded={open}
          aria-controls={bodyId}
          onClick={() => setOpen((current) => !current)}
        >
          {open ? t('common.close') : t('cardPage.addToDeck')}
          <span className={styles.chevron} aria-hidden="true">
            {open ? '▴' : '▾'}
          </span>
        </button>
      </div>

      {open ? (
        <div className={styles.body} id={bodyId}>
          <p className={styles.note}>{t('cardPage.addToDeckHint')}</p>

          {selectedDeck ? (
            <p className={styles.summary} aria-live="polite">
              {t('cardPage.summary', {
                count: quantity,
                deck: selectedDeck.deck_name,
                section: t(`cardPage.sections.${section}`),
              })}
            </p>
          ) : null}

          {copies && totalCopies > 0 ? (
            <p className={styles.inDeck}>
              {t('cardPage.alreadyInDeck', {
                count: totalCopies,
                deck: selectedDeck?.deck_name ?? '',
              })}
              <span className={styles.inDeckParts}>
                {copies.main > 0 ? (
                  <span>
                    {t('cardPage.sections.main')}: {copies.main}
                  </span>
                ) : null}
                {copies.sideboard > 0 ? (
                  <span>
                    {t('cardPage.sections.sideboard')}: {copies.sideboard}
                  </span>
                ) : null}
                {copies.maybeboard > 0 ? (
                  <span>
                    {t('cardPage.sections.maybeboard')}: {copies.maybeboard}
                  </span>
                ) : null}
              </span>
            </p>
          ) : null}

          <div className={styles.controls}>
            <div className={styles.fieldGroup}>
              <label className={styles.label} htmlFor={`${headingId}-deck`}>
                {t('cardPage.deck')}
              </label>
              <div className="field">
                <select
                  id={`${headingId}-deck`}
                  value={deckId ?? ''}
                  onChange={(event) => {
                    setDeckId(Number(event.target.value));
                    resetFeedback();
                  }}
                >
                  {decks.map((deck) => (
                    <option key={deck.id} value={deck.id}>
                      {deck.deck_name}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className={styles.fieldGroup}>
              <span className={styles.label} id={`${headingId}-section`}>
                {t('cardPage.section')}
              </span>
              <div
                className={styles.segmented}
                role="group"
                aria-labelledby={`${headingId}-section`}
              >
                {SECTIONS.map((option) => (
                  <button
                    key={option}
                    type="button"
                    aria-pressed={section === option}
                    onClick={() => {
                      setSection(option);
                      resetFeedback();
                    }}
                  >
                    {t(`cardPage.sections.${option}`)}
                  </button>
                ))}
              </div>
            </div>

            <div className={styles.fieldGroup}>
              <span className={styles.label} id={`${headingId}-quantity`}>
                {t('cardPage.quantity')}
              </span>
              <div
                className={styles.quantity}
                role="group"
                aria-labelledby={`${headingId}-quantity`}
              >
                <button
                  type="button"
                  aria-label={t('cardPage.decrease')}
                  disabled={quantity <= 1}
                  onClick={() => {
                    setQuantity((current) => Math.max(1, current - 1));
                    resetFeedback();
                  }}
                >
                  -
                </button>
                <output aria-live="polite">{quantity}</output>
                <button
                  type="button"
                  aria-label={t('cardPage.increase')}
                  disabled={quantity >= MAX_QUANTITY}
                  onClick={() => {
                    setQuantity((current) => Math.min(MAX_QUANTITY, current + 1));
                    resetFeedback();
                  }}
                >
                  +
                </button>
              </div>
            </div>

            <button
              className={`button primary ${styles.addButton}`}
              type="button"
              disabled={add.isPending || deckId == null || cardId == null}
              onClick={() => {
                add.reset();
                setFeedback(null);
                add.mutate();
              }}
            >
              {add.isPending ? t('cardPage.adding') : t('cardPage.add')}
            </button>
          </div>

          {add.isError ? <FormAlert tone="error">{messageFor(add.error)}</FormAlert> : null}
        </div>
      ) : null}
      </section>

      {feedback
        ? createPortal(
            <div
              className={`${styles.toast} ${leaving ? styles.toastLeaving : ''}`}
            >
              <span className={styles.toastMessage} role="status" aria-live="polite">
                <span className={styles.toastIcon} aria-hidden="true">
                  ✓
                </span>
                <span>
                  {t('cardPage.added', {
                    count: feedback.count,
                    name: cardName,
                    deck: feedback.deck,
                  })}
                </span>
              </span>
              <button
                className={styles.toastClose}
                type="button"
                aria-label={t('common.close')}
                title={t('common.close')}
                onClick={() => setFeedback(null)}
              >
                ×
              </button>
            </div>,
            document.body,
          )
        : null}
    </>
  );
}
