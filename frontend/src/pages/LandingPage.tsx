import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { getRandomCards, type Card } from '../api/cards';
import { listSets } from '../api/sets';
import { CardSearchCombobox } from '../components/CardSearchCombobox';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './LandingPage.module.css';

const SHOWCASE_SIZE = 7;
const RECENT_SETS = 6;

/**
 * The mock fans the cards by hand. Computing the angle from the index keeps the
 * fan symmetric when the catalogue returns fewer than seven loose cards.
 */
function fanStyle(index: number, total: number) {
  const offset = index - (total - 1) / 2;
  return {
    transform: `translateY(${Math.abs(offset) * 2}px) rotate(${offset * 3.5}deg)`,
    zIndex: index + 1,
  };
}

interface CardArtProps {
  card: Card;
  alt: string;
  className?: string;
}

/** Falls back to a readable gradient tile instead of a broken image. */
function CardArt({ card, alt, className }: CardArtProps) {
  const [failed, setFailed] = useState(false);

  if (!card.image_url || failed) {
    return (
      <span className={[styles.artFallback, className].filter(Boolean).join(' ')}>
        {card.card_name}
      </span>
    );
  }

  return (
    <img
      className={className}
      src={card.image_url}
      alt={alt}
      width={488}
      height={680}
      loading="eager"
      decoding="async"
      onError={() => setFailed(true)}
    />
  );
}

function FanSkeleton() {
  return (
    <div className={styles.fan} aria-hidden="true">
      {Array.from({ length: SHOWCASE_SIZE }, (_, index) => (
        <span
          key={index}
          className={`${styles.fanCard} ${styles.skeleton}`}
          style={fanStyle(index, SHOWCASE_SIZE)}
        />
      ))}
    </div>
  );
}

export function LandingPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const navigate = useNavigate();

  const inputRef = useRef<HTMLInputElement>(null);
  const [query, setQuery] = useState('');
  const [randomEmpty, setRandomEmpty] = useState(false);

  const sets = useQuery({
    queryKey: ['sets', 'recent', RECENT_SETS],
    queryFn: () => listSets(RECENT_SETS),
  });

  // Mythics make a better showcase; a catalogue without rarity data falls back
  // to any card instead of showing an empty fan.
  const showcase = useQuery({
    queryKey: ['cards', 'showcase'],
    queryFn: async () => {
      const mythics = await getRandomCards({ count: SHOWCASE_SIZE, rarity: 'mythic' });
      return mythics.length > 0 ? mythics : getRandomCards({ count: SHOWCASE_SIZE });
    },
  });

  const random = useMutation({
    mutationFn: () => getRandomCards({ count: 1 }),
    onSuccess: (cards) => {
      const card = cards[0];
      if (card?.id) navigate(`/cards/${card.id}`);
      else setRandomEmpty(true);
    },
  });

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== '/' || event.metaKey || event.ctrlKey || event.altKey) return;
      const target = event.target as HTMLElement | null;
      if (target?.closest('input, textarea, select, [contenteditable="true"]')) return;
      event.preventDefault();
      inputRef.current?.focus();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const name = query.trim();
    navigate(name ? `/explore?name=${encodeURIComponent(name)}` : '/explore');
  };

  const rollRandom = () => {
    setRandomEmpty(false);
    random.reset();
    random.mutate();
  };

  const recentSets = sets.data?.sets ?? [];
  const showcaseCards = showcase.data ?? [];

  return (
    <section className={styles.landing} aria-labelledby="landing-title">
      <div className={styles.content}>
        <div className={styles.mark}>
          <span className={`brand-mark ${styles.markBadge}`} aria-hidden="true">
            MTG
          </span>
          <h1 className={styles.markTitle} id="landing-title">
            {t('common.appName')}
          </h1>
          <p className={styles.markTagline}>{t('landing.tagline')}</p>
        </div>

        <form className={styles.searchForm} role="search" onSubmit={onSubmit}>
          <CardSearchCombobox
            id="landing-search"
            label={t('landing.searchLabel')}
            placeholder={t('landing.searchPlaceholder')}
            value={query}
            onValueChange={setQuery}
            onSubmit={(value) => {
              const name = value.trim();
              navigate(name ? `/explore?name=${encodeURIComponent(name)}` : '/explore');
            }}
            onSelect={(card) => {
              if (card.id) navigate(`/cards/${card.id}`);
            }}
            inputRef={inputRef}
            shortcutHint
          />
          <button className={`button primary ${styles.searchButton}`} type="submit">
            {t('common.search')}
          </button>
        </form>

        <nav className={styles.actions} aria-label={t('landing.actionsLabel')}>
          <Link className={styles.action} to="/explore?filters=open">
            {t('landing.advanced')}
          </Link>
          <button
            className={styles.action}
            type="button"
            onClick={rollRandom}
            disabled={random.isPending}
          >
            {random.isPending ? t('landing.randomPending') : t('landing.random')}
          </button>
        </nav>

        {random.isError || randomEmpty ? (
          <div className={styles.errorNote} role="status">
            <FormAlert tone="error">
              {randomEmpty ? t('landing.randomNone') : messageFor(random.error)}
            </FormAlert>
          </div>
        ) : null}

        <div className={styles.sets} aria-busy={sets.isPending}>
          <strong>{t('landing.recentSets')}</strong>
          {sets.isPending ? (
            <>
              <span className={`${styles.setSkeleton} ${styles.skeleton}`} aria-hidden="true" />
              <span className={`${styles.setSkeleton} ${styles.skeleton}`} aria-hidden="true" />
              <span className={`${styles.setSkeleton} ${styles.skeleton}`} aria-hidden="true" />
            </>
          ) : sets.isError ? (
            <span className={styles.inlineNote}>
              {t('landing.setsError')}{' '}
              <button className={styles.inlineButton} type="button" onClick={() => sets.refetch()}>
                {t('common.retry')}
              </button>
            </span>
          ) : recentSets.length === 0 ? (
            <span className={styles.inlineNote}>{t('landing.setsEmpty')}</span>
          ) : (
            recentSets.map((set) => (
              <span key={set.id} className={styles.setItem}>
                <span className={styles.dot} aria-hidden="true">
                  ·
                </span>
                <Link className={styles.setLink} to={`/explore?set_id=${set.id}`}>
                  {set.name}
                </Link>
              </span>
            ))
          )}
        </div>

        {showcase.isPending ? (
          <FanSkeleton />
        ) : showcase.isError ? (
          <p className={styles.inlineNote}>
            {t('landing.cardsError')}{' '}
            <button className={styles.inlineButton} type="button" onClick={() => showcase.refetch()}>
              {t('common.retry')}
            </button>
          </p>
        ) : showcaseCards.length === 0 ? (
          <p className={styles.inlineNote}>{t('landing.cardsEmpty')}</p>
        ) : (
          <div className={styles.fan} aria-hidden="true">
            {showcaseCards.map((card, index) => (
              <span
                key={card.id ?? `${card.card_name}-${index}`}
                className={styles.fanCard}
                style={fanStyle(index, showcaseCards.length)}
              >
                <CardArt card={card} alt="" />
              </span>
            ))}
          </div>
        )}
      </div>
    </section>
  );
}
