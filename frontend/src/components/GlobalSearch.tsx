import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigate } from 'react-router';
import type { Card } from '../api/cards';
import { CardSearchCombobox } from './CardSearchCombobox';
import styles from './GlobalSearch.module.css';

/**
 * Header search available on every screen except the landing, which already
 * has the hero search. The dialog is a transient command surface; selecting a
 * result pushes the card page so Back returns to the card you came from.
 */
export function GlobalSearch() {
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const dialogId = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');

  const onLanding = location.pathname === '/';

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open && !dialog.open) {
      dialog.showModal();
      requestAnimationFrame(() => inputRef.current?.focus());
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  useEffect(() => {
    if (onLanding) return;

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== '/' || event.metaKey || event.ctrlKey || event.altKey) return;
      const target = event.target as HTMLElement | null;
      if (target?.closest('input, textarea, select, [contenteditable="true"]')) return;
      if (dialogRef.current?.open) return;
      event.preventDefault();
      setQuery('');
      setOpen(true);
    };

    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [onLanding]);

  useEffect(() => {
    setOpen(false);
  }, [location.pathname]);

  if (onLanding) return null;

  const close = () => {
    setOpen(false);
    requestAnimationFrame(() => triggerRef.current?.focus());
  };

  const submit = (value: string) => {
    const name = value.trim();
    close();
    navigate(name ? `/explore?name=${encodeURIComponent(name)}` : '/explore');
  };

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    submit(query);
  };

  const onSelect = (card: Card) => {
    if (card.id == null) return;
    close();
    navigate(`/cards/${card.id}`);
  };

  return (
    <>
      <button
        ref={triggerRef}
        className={styles.trigger}
        type="button"
        aria-label={t('search.open')}
        title={t('search.open')}
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-controls={dialogId}
        aria-keyshortcuts="/"
        onClick={() => {
          setQuery('');
          setOpen(true);
        }}
      >
        <svg
          className={styles.icon}
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
          aria-hidden="true"
        >
          <circle cx="11" cy="11" r="7" />
          <path d="m20 20-3.6-3.6" />
        </svg>
        <span className={styles.label}>{t('common.search')}</span>
        <kbd className={styles.kbd} aria-hidden="true">
          /
        </kbd>
      </button>

      <dialog
        ref={dialogRef}
        id={dialogId}
        className={styles.dialog}
        aria-labelledby={`${dialogId}-title`}
        onClose={close}
        onPointerDown={(event) => {
          if (event.target === event.currentTarget) close();
        }}
      >
        <header className={styles.head}>
          <h2 className={styles.title} id={`${dialogId}-title`}>
            {t('search.title')}
          </h2>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            onClick={close}
          >
            ×
          </button>
        </header>

        <div className={styles.body}>
          <form className={styles.form} role="search" onSubmit={onSubmit}>
            <CardSearchCombobox
              id={`${dialogId}-input`}
              label={t('search.title')}
              placeholder={t('landing.searchPlaceholder')}
              value={query}
              onValueChange={setQuery}
              onSubmit={submit}
              onSelect={onSelect}
              inputRef={inputRef}
            />
            <button className="button primary" type="submit">
              {t('common.search')}
            </button>
          </form>
          <p className={styles.hint}>{t('search.hint')}</p>
        </div>
      </dialog>
    </>
  );
}
