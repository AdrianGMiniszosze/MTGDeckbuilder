import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { CompleteDeck } from '../api/decks';
import type { Card } from '../api/cards';
import { buildDeckExport, type DeckExportStyle } from '../utils/deckExport';
import styles from './DeckExportDialog.module.css';

const FORMATS: DeckExportStyle[] = ['detailed', 'simple'];

function fileSlug(name: string): string {
  const slug = name
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
  return slug || 'deck';
}

export function DeckExportDialog({
  deck,
  commander,
  companion,
  onClose,
}: {
  deck: CompleteDeck;
  commander: boolean;
  companion?: Card | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const [format, setFormat] = useState<DeckExportStyle>('detailed');
  const [copied, setCopied] = useState(false);
  const text = useMemo(
    () => buildDeckExport(deck, format, commander, companion),
    [deck, format, commander, companion],
  );
  const empty = text.trim().length === 0;

  useEffect(() => {
    dialogRef.current?.showModal();
  }, []);

  useEffect(() => {
    setCopied(false);
  }, [format]);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
    } catch {
      textareaRef.current?.focus();
      textareaRef.current?.select();
    }
  };

  const download = () => {
    const blob = new Blob([text], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `${fileSlug(deck.deck_name ?? '')}.txt`;
    document.body.append(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  };

  return (
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="deck-export-title"
      onClose={onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <div>
            <h2 id="deck-export-title">{t('deckPage.exportTitle')}</h2>
            <p className={styles.hint}>{t('deckPage.exportHint')}</p>
          </div>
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

        <div className={styles.formats}>
          <span className={styles.label}>{t('deckPage.exportFormat')}</span>
          <div className="segmented-control" role="group" aria-label={t('deckPage.exportFormat')}>
            {FORMATS.map((option) => (
              <button
                key={option}
                className="segment-button"
                type="button"
                aria-pressed={format === option}
                onClick={() => setFormat(option)}
              >
                {option === 'detailed'
                  ? t('deckPage.exportDetailed')
                  : t('deckPage.exportSimple')}
              </button>
            ))}
          </div>
        </div>

        {empty ? (
          <p className={styles.hint}>{t('deckPage.exportEmpty')}</p>
        ) : (
          <textarea
            ref={textareaRef}
            className={styles.output}
            value={text}
            readOnly
            rows={14}
            spellCheck={false}
            aria-label={t('deckPage.exportPreview')}
          />
        )}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button"
            type="button"
            disabled={empty}
            onClick={() => void copy()}
          >
            <svg
              className={styles.copyIcon}
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <rect x="9" y="9" width="11" height="11" rx="2" />
              <path d="M5 15V5a2 2 0 0 1 2-2h10" />
            </svg>
            {copied ? t('deckPage.exportCopied') : t('deckPage.exportCopy')}
          </button>
          <button className="button primary" type="button" disabled={empty} onClick={download}>
            {t('deckPage.exportDownload')}
          </button>
        </div>
        <span className="sr-only" role="status" aria-live="polite">
          {copied ? t('deckPage.exportCopied') : ''}
        </span>
      </div>
    </dialog>
  );
}
