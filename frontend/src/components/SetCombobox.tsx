import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { listSets } from '../api/sets';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import styles from './SetCombobox.module.css';

const DEBOUNCE_MS = 300;
const RESULT_SIZE = 20;

interface SetComboboxProps {
  id: string;
  /** Selected set id as a string, or an empty string when nothing is selected. */
  value: string;
  selectedLabel?: string;
  onChange: (setId: string) => void;
}

/**
 * Server-side set search. It never loads the whole catalogue: the list asks
 * `/sets?q=` with a debounced term and renders one page of results.
 */
export function SetCombobox({ id, value, selectedLabel, onChange }: SetComboboxProps) {
  const { t } = useTranslation();
  const listId = `${id}-listbox`;
  const optionId = (index: number) => `${listId}-option-${index}`;
  const inputRef = useRef<HTMLInputElement>(null);
  const listRef = useRef<HTMLUListElement>(null);
  const blurTimer = useRef<number | null>(null);

  const [term, setTerm] = useState('');
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);

  const debouncedTerm = useDebouncedValue(term.trim(), DEBOUNCE_MS);
  const results = useQuery({
    queryKey: ['sets', 'search', debouncedTerm],
    queryFn: () => listSets(RESULT_SIZE, 0, debouncedTerm || undefined),
    enabled: open,
    staleTime: 60_000,
  });

  const rows = results.data?.sets ?? [];
  const visible = open;

  useEffect(() => {
    setActiveIndex(-1);
  }, [results.dataUpdatedAt]);

  useEffect(() => {
    if (activeIndex < 0) return;
    const option = listRef.current?.children[activeIndex] as HTMLElement | undefined;
    option?.scrollIntoView({ block: 'nearest' });
  }, [activeIndex, rows.length]);

  useEffect(() => {
    return () => {
      if (blurTimer.current !== null) window.clearTimeout(blurTimer.current);
    };
  }, []);

  const clearBlurTimer = () => {
    if (blurTimer.current !== null) {
      window.clearTimeout(blurTimer.current);
      blurTimer.current = null;
    }
  };

  const openList = () => {
    clearBlurTimer();
    setOpen(true);
  };

  const closeList = () => {
    clearBlurTimer();
    setOpen(false);
    setActiveIndex(-1);
  };

  const pick = (index: number) => {
    const set = rows[index];
    if (!set?.id) return;
    onChange(String(set.id));
    setTerm('');
    closeList();
    inputRef.current?.blur();
  };

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      openList();
      if (rows.length > 0) {
        setActiveIndex((current) => (current + 1) % rows.length);
      }
    } else if (event.key === 'ArrowUp') {
      if (!visible || rows.length === 0) return;
      event.preventDefault();
      setActiveIndex((current) => (current <= 0 ? rows.length - 1 : current - 1));
    } else if (event.key === 'Enter') {
      if (!visible) return;
      event.preventDefault();
      if (rows.length > 0) pick(activeIndex >= 0 ? activeIndex : 0);
    } else if (event.key === 'Escape') {
      if (!visible) return;
      event.preventDefault();
      // The filter panel also listens for Escape; this one only closes the list.
      event.stopPropagation();
      closeList();
    }
  };

  const renderOptions = () => {
    if (results.isPending) {
      return (
        <p className={styles.message} role="status">
          {t('explore.setSearching')}
        </p>
      );
    }

    if (results.isError) {
      return (
        <p className={styles.message}>
          {t('explore.setError')}{' '}
          <button className={styles.inline} type="button" onClick={() => results.refetch()}>
            {t('common.retry')}
          </button>
        </p>
      );
    }

    if (rows.length === 0) {
      return <p className={styles.message}>{t('explore.setEmpty')}</p>;
    }

    return (
      <ul ref={listRef} className={styles.list} id={listId} role="listbox" aria-label={t('explore.set')}>
        {rows.map((set, index) => (
          <li
            key={set.id ?? `${set.code}-${index}`}
            id={optionId(index)}
            className={styles.option}
            role="option"
            aria-selected={index === activeIndex}
            onPointerDown={(event) => {
              if (event.pointerType === 'mouse') event.preventDefault();
            }}
            onMouseMove={() => setActiveIndex(index)}
            onClick={() => pick(index)}
          >
            <span className={styles.name}>{set.name}</span>
            <span className={styles.code}>{set.code?.toUpperCase() ?? ''}</span>
          </li>
        ))}
      </ul>
    );
  };

  return (
    <div className={styles.root}>
      {value ? (
        <div className={styles.selected}>
          <span>
            {t('explore.setSelected', {
              name: selectedLabel ?? t('explore.setFilter', { id: value }),
            })}
          </span>
          <button
            className={styles.clear}
            type="button"
            onClick={() => {
              onChange('');
              setTerm('');
            }}
          >
            {t('explore.setClear')}
          </button>
        </div>
      ) : null}

      <div className={`field ${styles.field}`}>
        <input
          ref={inputRef}
          id={id}
          type="search"
          role="combobox"
          value={term}
          onChange={(event) => {
            setTerm(event.target.value);
            openList();
          }}
          onFocus={openList}
          onClick={openList}
          onBlur={() => {
            clearBlurTimer();
            blurTimer.current = window.setTimeout(closeList, 120);
          }}
          onKeyDown={onKeyDown}
          placeholder={t('explore.setPlaceholder')}
          autoComplete="off"
          autoCapitalize="none"
          spellCheck={false}
          maxLength={100}
          aria-expanded={visible}
          aria-controls={visible ? listId : undefined}
          aria-autocomplete="list"
          aria-activedescendant={
            visible && activeIndex >= 0 ? optionId(activeIndex) : undefined
          }
        />
      </div>

      {visible ? <div className={styles.popover}>{renderOptions()}</div> : null}
    </div>
  );
}
