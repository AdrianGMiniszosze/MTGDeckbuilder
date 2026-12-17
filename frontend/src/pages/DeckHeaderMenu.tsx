import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import styles from './DeckHeaderMenu.module.css';

export interface DeckHeaderMenuItem {
  label: string;
  onClick: () => void;
  danger?: boolean;
}

/** Deck-level secondary actions behind a compact three-dot trigger. */
export function DeckHeaderMenu({ items }: { items: DeckHeaderMenuItem[] }) {
  const { t } = useTranslation();
  const wrapRef = useRef<HTMLDivElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState(false);

  useEffect(() => {
    if (!open) return;
    menuRef.current?.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus();
    const onPointerDown = (event: PointerEvent) => {
      if (!wrapRef.current?.contains(event.target as Node)) setOpen(false);
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('pointerdown', onPointerDown, true);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown, true);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  if (items.length === 0) return null;

  return (
    <div className={styles.wrap} ref={wrapRef}>
      <button
        className={`button ghost ${styles.trigger}`}
        type="button"
        aria-label={t('deckPage.moreActions')}
        title={t('deckPage.moreActions')}
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen((current) => !current)}
      >
        ⋯
      </button>
      {open ? (
        <div
          ref={menuRef}
          className={styles.menu}
          role="menu"
          aria-label={t('deckPage.moreActions')}
        >
          {items.map((item) => (
            <button
              key={item.label}
              className={`${styles.item} ${item.danger ? styles.danger : ''}`}
              type="button"
              role="menuitem"
              onClick={() => {
                setOpen(false);
                item.onClick();
              }}
            >
              {item.label}
            </button>
          ))}
        </div>
      ) : null}
    </div>
  );
}
