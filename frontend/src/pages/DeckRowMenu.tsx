import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import type { DeckSection } from '../api/decks';
import styles from './DeckRowMenu.module.css';

const DESTINATIONS: DeckSection[] = ['main', 'sideboard', 'maybeboard'];
const MENU_WIDTH = 190;

/**
 * Per-row actions behind a three-dot trigger. The menu is portalled to the
 * body because board columns and the visual strip clip their overflow.
 */
export function DeckRowMenu({
  cardName,
  section,
  isCommanderFormat,
  isCommanderRow,
  disabled = false,
  triggerClassName,
  onChangePrinting,
  onMove,
}: {
  cardName: string;
  section: DeckSection;
  isCommanderFormat: boolean;
  isCommanderRow: boolean;
  disabled?: boolean;
  triggerClassName: string;
  onChangePrinting: () => void;
  onMove: (section: DeckSection) => void;
}) {
  const { t } = useTranslation();
  const triggerRef = useRef<HTMLButtonElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState(false);
  const [position, setPosition] = useState<{ top: number; left: number } | null>(null);

  const close = () => {
    setOpen(false);
    triggerRef.current?.focus();
  };

  const openMenu = () => {
    setPosition(null);
    setOpen(true);
  };

  useLayoutEffect(() => {
    if (!open) return;
    const trigger = triggerRef.current;
    const menu = menuRef.current;
    if (!trigger || !menu) return;
    const triggerRect = trigger.getBoundingClientRect();
    const menuRect = menu.getBoundingClientRect();
    let top = triggerRect.bottom + 6;
    if (top + menuRect.height > window.innerHeight - 8) {
      top = Math.max(8, triggerRect.top - menuRect.height - 6);
    }
    const left = Math.min(
      window.innerWidth - menuRect.width - 8,
      Math.max(8, triggerRect.right - menuRect.width),
    );
    setPosition({ top, left });
    menu.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus();
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node;
      if (menuRef.current?.contains(target) || triggerRef.current?.contains(target)) return;
      setOpen(false);
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        close();
      }
    };
    const onScrollOrResize = () => setOpen(false);
    document.addEventListener('pointerdown', onPointerDown, true);
    document.addEventListener('keydown', onKeyDown);
    window.addEventListener('scroll', onScrollOrResize, true);
    window.addEventListener('resize', onScrollOrResize);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown, true);
      document.removeEventListener('keydown', onKeyDown);
      window.removeEventListener('scroll', onScrollOrResize, true);
      window.removeEventListener('resize', onScrollOrResize);
    };
  }, [open]);

  const move = (destination: DeckSection) => {
    onMove(destination);
    setOpen(false);
  };

  const destinations = DESTINATIONS.filter(
    (option) => option !== section && (!isCommanderFormat || option !== 'sideboard'),
  );

  return (
    <>
      <button
        ref={triggerRef}
        className={triggerClassName}
        type="button"
        aria-label={t('deckPage.cardActions', { name: cardName })}
        title={t('deckPage.cardActions', { name: cardName })}
        aria-haspopup="menu"
        aria-expanded={open}
        disabled={disabled}
        onClick={() => (open ? close() : openMenu())}
      >
        ⋮
      </button>

      {open
        ? createPortal(
            <div
              ref={menuRef}
              className={styles.menu}
              role="menu"
              aria-label={t('deckPage.cardActions', { name: cardName })}
              style={{
                top: position?.top ?? -9999,
                left: position?.left ?? -9999,
                visibility: position ? 'visible' : 'hidden',
                inlineSize: MENU_WIDTH,
              }}
              onKeyDown={(event) => {
                if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
                const items = Array.from(
                  menuRef.current?.querySelectorAll<HTMLButtonElement>('[role="menuitem"]') ??
                    [],
                );
                if (items.length === 0) return;
                event.preventDefault();
                const index = items.indexOf(document.activeElement as HTMLButtonElement);
                const delta = event.key === 'ArrowDown' ? 1 : -1;
                const next = (index + delta + items.length) % items.length;
                items[next]?.focus();
              }}
            >
              <button
                className={styles.item}
                type="button"
                role="menuitem"
                onClick={() => {
                  onChangePrinting();
                  setOpen(false);
                }}
              >
                {t('deckPage.changePrinting')}
              </button>

              <div className={styles.separator} role="separator" />

              {isCommanderRow ? (
                <p className={styles.note}>{t('deckPage.commanderStaysMain')}</p>
              ) : (
                <>
                  <p className={styles.label}>{t('deckPage.moveTo')}</p>
                  {destinations.map((destination) => (
                    <button
                      key={destination}
                      className={styles.item}
                      type="button"
                      role="menuitem"
                      onClick={() => move(destination)}
                    >
                      {t(`decks.${destination}`)}
                    </button>
                  ))}
                  {destinations.length === 0 ? (
                    <p className={styles.note}>{t('deckPage.noMoveTargets')}</p>
                  ) : null}
                </>
              )}
            </div>,
            document.body,
          )
        : null}
    </>
  );
}
