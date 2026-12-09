import {
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type CSSProperties,
  type KeyboardEvent,
  type RefObject,
} from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { searchCards, type Card } from '../api/cards';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { displayManaCost } from '../utils/cards';
import { scryfallImageUrl } from '../utils/images';
import { ManaCost } from './ManaCost';
import styles from './CardSearchCombobox.module.css';

const MIN_TERM = 2;
const DEBOUNCE_MS = 220;
/** Printings fetched per term; duplicates are grouped before showing six cards. */
const FETCH_SIZE = 40;
/** Extra "whole word" query for short terms: "sol " finds Sol Ring, not Soldier. */
const WORD_SIZE = 20;
const WORD_TERM_MAX = 4;
const MAX_SUGGESTIONS = 6;

interface CardSearchComboboxProps {
  id: string;
  label: string;
  placeholder: string;
  value: string;
  onValueChange: (value: string) => void;
  onSubmit: (value: string) => void;
  onSelect: (card: Card) => void;
  inputRef?: RefObject<HTMLInputElement | null>;
  /** Shows the `/` hint; only true where the page binds that shortcut. */
  shortcutHint?: boolean;
}

/**
 * One printing per oracle identity; the newest printing supplies the thumbnail.
 * The backend returns every printing, so without this "sol ring" would list the
 * same card once per set.
 */
function uniqueCards(cards: Card[], term: string): Card[] {
  const byIdentity = new Map<string, Card>();
  for (const card of cards) {
    const key = card.oracle_id ?? card.card_name.toLowerCase();
    const current = byIdentity.get(key);
    if (!current || isNewer(card, current)) byIdentity.set(key, card);
  }

  const normalized = term.toLowerCase();
  return [...byIdentity.values()]
    .sort((a, b) => {
      const aPrefix = a.card_name.toLowerCase().startsWith(normalized) ? 0 : 1;
      const bPrefix = b.card_name.toLowerCase().startsWith(normalized) ? 0 : 1;
      return aPrefix - bPrefix || a.card_name.localeCompare(b.card_name);
    })
    .slice(0, MAX_SUGGESTIONS);
}

function isNewer(candidate: Card, current: Card): boolean {
  if (!candidate.released_at) return false;
  if (!current.released_at) return true;
  return candidate.released_at > current.released_at;
}

function HighlightedName({ name, term }: { name: string; term: string }) {
  const index = term ? name.toLowerCase().indexOf(term.toLowerCase()) : -1;
  if (index < 0) return <>{name}</>;
  return (
    <>
      {name.slice(0, index)}
      <mark className={styles.match}>{name.slice(index, index + term.length)}</mark>
      {name.slice(index + term.length)}
    </>
  );
}

function Thumbnail({ card }: { card: Card }) {
  const [failed, setFailed] = useState(false);
  const src = scryfallImageUrl(card.image_url, 'small');

  if (!src || failed) {
    return (
      <span className={styles.thumbFallback} aria-hidden="true">
        {card.card_name.slice(0, 1)}
      </span>
    );
  }

  return (
    <img
      className={styles.thumb}
      src={src}
      alt=""
      width={146}
      height={204}
      loading="lazy"
      decoding="async"
      onError={() => setFailed(true)}
    />
  );
}

function SuggestionSkeleton() {
  return (
    <div className={styles.skeletonList} aria-hidden="true">
      {Array.from({ length: 3 }, (_, index) => (
        <div key={index} className={styles.skeletonRow}>
          <span className={`${styles.skeletonThumb} ${styles.skeleton}`} />
          <span className={styles.skeletonLines}>
            <span className={`${styles.skeletonLine} ${styles.skeleton}`} />
            <span className={`${styles.skeletonLine} ${styles.skeletonLineShort} ${styles.skeleton}`} />
          </span>
        </div>
      ))}
    </div>
  );
}

/**
 * Combobox with live card suggestions. Enter without an active option submits the
 * text (the form navigates to the full search); Enter on an option opens that card.
 */
export function CardSearchCombobox({
  id,
  label,
  placeholder,
  value,
  onValueChange,
  onSubmit,
  onSelect,
  inputRef,
  shortcutHint = false,
}: CardSearchComboboxProps) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const localRef = useRef<HTMLInputElement>(null);
  const fieldRef = inputRef ?? localRef;
  const listRef = useRef<HTMLUListElement>(null);
  const blurTimer = useRef<number | null>(null);
  // Selecting an option closes the dialog on top; the focus restore that follows
  // must not reopen the list on top of the page again.
  const skipFocusOpen = useRef(false);

  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const [maxHeight, setMaxHeight] = useState(0);

  const rawTerm = value.trim();
  const term = useDebouncedValue(rawTerm, DEBOUNCE_MS);
  const listId = `${id}-suggestions`;
  const optionId = (index: number) => `${listId}-option-${index}`;

  const suggestions = useQuery({
    queryKey: ['cards', 'suggest', term],
    queryFn: async ({ signal }) => {
      // The backend matches any substring, so "sol" also returns "Soldier" and
      // "Absolute". A trailing space asks for the term as a whole word; merging
      // both keeps "Sol Ring" visible without a backend relevance change.
      const wholeWord = !term.includes(' ') && term.length <= WORD_TERM_MAX;
      const [broad, word] = await Promise.all([
        searchCards({ name: term, pageSize: FETCH_SIZE }, signal),
        wholeWord
          ? searchCards({ name: `${term} `, pageSize: WORD_SIZE }, signal).catch(() => null)
          : Promise.resolve(null),
      ]);

      // When the whole-word query finds enough distinct cards, keep only those:
      // "sol" then suggests Sol Ring, not Abby, Merciless Soldier. Otherwise merge
      // so a term that only appears mid-name (e.g. "bolt") still returns cards.
      const wordIsUseful = word ? uniqueCards(word.cards, term).length >= 2 : false;

      return {
        total_count: broad.total_count,
        cards:
          word && wordIsUseful ? word.cards : [...(word?.cards ?? []), ...broad.cards],
      };
    },
    enabled: open && term.length >= MIN_TERM,
    staleTime: 60_000,
  });

  const rows = suggestions.data ? uniqueCards(suggestions.data.cards, term) : [];
  const total = suggestions.data?.total_count ?? 0;
  const showSeeAll = suggestions.isSuccess && total > rows.length;
  const optionCount = rows.length + (showSeeAll ? 1 : 0);
  const visible = open && rawTerm.length >= MIN_TERM;

  useEffect(() => {
    setActiveIndex(-1);
  }, [suggestions.dataUpdatedAt]);

  useEffect(() => {
    if (activeIndex < 0 || !listRef.current) return;
    const option = listRef.current.querySelector<HTMLElement>(`#${CSS.escape(optionId(activeIndex))}`);
    option?.scrollIntoView({ block: 'nearest' });
  }, [activeIndex, rows.length, showSeeAll]);

  useEffect(() => {
    return () => {
      if (blurTimer.current !== null) window.clearTimeout(blurTimer.current);
    };
  }, []);

  // The landing puts the field mid-page; cap the list to the space below so it
  // never runs past the fold. The list scrolls instead of covering the page.
  useLayoutEffect(() => {
    if (!visible) return;

    const update = () => {
      const rect = fieldRef.current?.getBoundingClientRect();
      if (!rect) return;
      const view = window.visualViewport;
      const viewBottom = view ? view.offsetTop + view.height : window.innerHeight;
      const below = Math.min(window.innerHeight, viewBottom) - rect.bottom - 14;
      setMaxHeight(Math.max(160, Math.round(below)));
    };

    update();
    window.addEventListener('resize', update);
    window.visualViewport?.addEventListener('resize', update);
    return () => {
      window.removeEventListener('resize', update);
      window.visualViewport?.removeEventListener('resize', update);
    };
  }, [visible, fieldRef]);

  const clearBlurTimer = () => {
    if (blurTimer.current !== null) {
      window.clearTimeout(blurTimer.current);
      blurTimer.current = null;
    }
  };

  const closeList = () => {
    setOpen(false);
    setActiveIndex(-1);
  };

  const submit = () => {
    const name = value.trim();
    closeList();
    fieldRef.current?.blur();
    onSubmit(name);
  };

  const pick = (index: number) => {
    if (index < rows.length) {
      const card = rows[index];
      skipFocusOpen.current = true;
      closeList();
      onValueChange(card.card_name);
      onSelect(card);
      return;
    }
    if (showSeeAll) submit();
  };

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      if (!visible) {
        if (rawTerm.length >= MIN_TERM) setOpen(true);
        return;
      }
      if (optionCount === 0) return;
      setActiveIndex((current) => (current + 1) % optionCount);
    } else if (event.key === 'ArrowUp') {
      if (!visible || optionCount === 0) return;
      event.preventDefault();
      setActiveIndex((current) => (current <= 0 ? optionCount - 1 : current - 1));
    } else if (event.key === 'Escape') {
      if (!visible) return;
      event.preventDefault();
      closeList();
    } else if (event.key === 'Enter') {
      if (visible && activeIndex >= 0) {
        event.preventDefault();
        pick(activeIndex);
      }
    }
  };

  const renderOptions = () => {
    if (suggestions.isPending) {
      return (
        <>
          <span className="sr-only" role="status">
            {t('common.loading')}
          </span>
          <SuggestionSkeleton />
        </>
      );
    }

    if (suggestions.isError) {
      return (
        <div className={styles.message}>
          <span>{t('landing.suggestionsError')}</span>{' '}
          <button
            className={styles.inlineButton}
            type="button"
            onClick={() => suggestions.refetch()}
          >
            {t('common.retry')}
          </button>
          <span className="sr-only">{messageFor(suggestions.error)}</span>
        </div>
      );
    }

    if (rows.length === 0) {
      return (
        <div className={styles.message}>
          <p className={styles.messageText}>{t('landing.suggestionsEmpty', { query: rawTerm })}</p>
          <p className={styles.messageHint}>{t('landing.suggestionsLanguageHint')}</p>
          <Link className={styles.messageLink} to="/explore?filters=open">
            {t('landing.advanced')}
          </Link>
        </div>
      );
    }

    return (
      <>
        <span className="sr-only" role="status">
          {t('landing.suggestionCount', { count: total })}
        </span>
        <ul
          ref={listRef}
          className={styles.list}
          id={listId}
          role="listbox"
          aria-label={t('landing.suggestionsLabel')}
        >
          {rows.map((card, index) => (
            <li
              key={card.id ?? `${card.card_name}-${index}`}
              id={optionId(index)}
              className={styles.option}
              role="option"
              aria-selected={index === activeIndex}
              onPointerDown={(event) => {
                // Keep focus in the input for mouse clicks; on touch, blocking the
                // pointer would also block scrolling the list.
                if (event.pointerType === 'mouse') event.preventDefault();
              }}
              onClick={() => pick(index)}
              onMouseMove={() => setActiveIndex(index)}
            >
              <Thumbnail card={card} />
              <span className={styles.optionBody}>
                <span className={styles.optionName}>
                  <span className={styles.optionNameText}>
                    <HighlightedName name={card.card_name} term={term} />
                  </span>
                  <ManaCost value={displayManaCost(card)} />
                </span>
                <span className={styles.optionMeta}>{card.type_line}</span>
                <span className={styles.optionSet}>
                  {[card.set_code?.toUpperCase(), t(`rarity.${card.rarity}`)]
                    .filter(Boolean)
                    .join(' · ')}
                </span>
              </span>
            </li>
          ))}

          {showSeeAll ? (
            <li
              id={optionId(rows.length)}
              className={`${styles.option} ${styles.seeAll}`}
              role="option"
              aria-selected={activeIndex === rows.length}
              onPointerDown={(event) => {
                if (event.pointerType === 'mouse') event.preventDefault();
              }}
              onClick={() => pick(rows.length)}
              onMouseMove={() => setActiveIndex(rows.length)}
            >
              <span>{t('landing.seeAll', { count: total })}</span>
              <span aria-hidden="true">↵</span>
            </li>
          ) : null}
        </ul>
      </>
    );
  };

  return (
    <div className={styles.combobox}>
      <label className="sr-only" htmlFor={id}>
        {label}
      </label>
      <div className={`field ${styles.field}`}>
        <span className={styles.icon} aria-hidden="true">
          ⌕
        </span>
        <input
          id={id}
          ref={fieldRef}
          type="search"
          role="combobox"
          value={value}
          onChange={(event) => {
            const next = event.target.value;
            onValueChange(next);
            const nextTerm = next.trim();
            if (nextTerm.length >= MIN_TERM) setOpen(true);
            else closeList();
          }}
          onFocus={() => {
            clearBlurTimer();
            if (skipFocusOpen.current) {
              skipFocusOpen.current = false;
              return;
            }
            if (rawTerm.length >= MIN_TERM) setOpen(true);
          }}
          onClick={() => {
            if (rawTerm.length >= MIN_TERM) setOpen(true);
          }}
          onBlur={() => {
            clearBlurTimer();
            blurTimer.current = window.setTimeout(() => {
              closeList();
            }, 120);
          }}
          onKeyDown={onKeyDown}
          placeholder={placeholder}
          autoComplete="off"
          autoCapitalize="none"
          spellCheck={false}
          enterKeyHint="search"
          maxLength={200}
          aria-expanded={visible}
          aria-controls={visible ? listId : undefined}
          aria-autocomplete="list"
          aria-activedescendant={
            visible && activeIndex >= 0 ? optionId(activeIndex) : undefined
          }
          aria-keyshortcuts={shortcutHint ? '/' : undefined}
        />
        {shortcutHint ? <kbd aria-hidden="true">/</kbd> : null}
      </div>

      {visible ? (
        <div
          className={styles.popover}
          style={
            maxHeight
              ? ({ '--suggestion-max': `${maxHeight}px` } as CSSProperties)
              : undefined
          }
        >
          {renderOptions()}
        </div>
      ) : null}
    </div>
  );
}
