import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  importDeck,
  type CompleteDeck,
  type DeckImportRequest,
  type DeckImportResponse,
} from '../api/decks';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckImportDialog.module.css';

export function DeckImportDialog({
  deck,
  commander,
  onClose,
  onImported,
}: {
  deck: CompleteDeck;
  commander: boolean;
  onClose: () => void;
  onImported: (deck: CompleteDeck) => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const hasCards =
    deck.main_board.length + (deck.side_board?.length ?? 0) + (deck.maybe_board?.length ?? 0) > 0;
  const [text, setText] = useState('');
  const [mode, setMode] = useState<DeckImportRequest['mode']>(
    hasCards ? 'merge' : 'replace',
  );
  const [preview, setPreview] = useState<DeckImportResponse | null>(null);
  const [previewing, setPreviewing] = useState(false);
  const [applying, setApplying] = useState(false);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    dialogRef.current?.showModal();
  }, []);

  const resetPreview = () => {
    setPreview(null);
    setError(null);
  };

  const runPreview = async () => {
    if (!text.trim() || previewing || applying) return;
    setPreviewing(true);
    setError(null);
    try {
      const result = await importDeck(deck.id, { text, mode, dry_run: true });
      setPreview(result);
    } catch (cause) {
      setPreview(null);
      setError(cause);
    } finally {
      setPreviewing(false);
    }
  };

  const replaceBlocked =
    mode === 'replace' && (preview?.summary.unresolved ?? 0) > 0;
  const canApply =
    preview != null &&
    !previewing &&
    !applying &&
    preview.summary.resolved > 0 &&
    !replaceBlocked;

  const applyImport = async () => {
    if (!canApply) return;
    setApplying(true);
    setError(null);
    try {
      const result = await importDeck(deck.id, { text, mode, dry_run: false });
      if (result.deck) {
        onImported(result.deck);
      }
      onClose();
    } catch (cause) {
      setError(cause);
    } finally {
      setApplying(false);
    }
  };

  return (
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="deck-import-title"
      onClose={onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <div>
            <h2 id="deck-import-title">{t('deckImport.title')}</h2>
            <p className={styles.hint}>{t('deckImport.hint')}</p>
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

        <div className={styles.modeRow}>
          <span className={styles.label}>{t('deckImport.mode')}</span>
          <div className="segmented-control" role="group" aria-label={t('deckImport.mode')}>
            {(['merge', 'replace'] as const).map((option) => (
              <button
                key={option}
                className="segment-button"
                type="button"
                aria-pressed={mode === option}
                onClick={() => {
                  setMode(option);
                  resetPreview();
                }}
              >
                {t(`deckImport.${option}`)}
              </button>
            ))}
          </div>
        </div>
        <p className={styles.hint}>
          {t(mode === 'merge' ? 'deckImport.mergeHint' : 'deckImport.replaceHint')}
        </p>

        <label className="filter-field">
          <span className="filter-label">{t('deckImport.textLabel')}</span>
          <span className={`field ${styles.textField}`}>
            <textarea
              value={text}
              rows={10}
              maxLength={100_000}
              spellCheck={false}
              placeholder={t(
                commander
                  ? 'deckImport.placeholderCommander'
                  : 'deckImport.placeholderMain',
              )}
              onChange={(event) => {
                setText(event.target.value);
                resetPreview();
              }}
            />
          </span>
        </label>

        {preview ? (
          <section className={styles.result} aria-live="polite">
            <p className={styles.summary}>
              {t('deckImport.summary', {
                resolved: preview.summary.resolved,
                lines: preview.summary.lines,
                unresolved: preview.summary.unresolved,
                ignored: preview.summary.ignored,
              })}
            </p>
            {preview.summary.resolved === 0 ? (
              <p className={styles.hint}>{t('deckImport.nothing')}</p>
            ) : null}
            {replaceBlocked ? (
              <FormAlert tone="error">{t('deckImport.replaceBlocked')}</FormAlert>
            ) : null}
            {mode === 'merge' && preview.summary.unresolved > 0 ? (
              <p className={styles.hint}>{t('deckImport.mergePartial')}</p>
            ) : null}
            {preview.issues.length > 0 ? (
              <div className={styles.issues}>
                <h3 className={styles.label}>{t('deckImport.issues')}</h3>
                <ul className={styles.issueList}>
                  {preview.issues.map((issue, index) => (
                    <li key={`${issue.line}-${issue.code}-${index}`} className={styles.issue}>
                      <span className={styles.issueLine}>
                        {t('deckImport.line', { line: issue.line })}
                      </span>
                      <code className={styles.issueText}>{issue.text}</code>
                      <span className={styles.issueCode}>
                        {t(`deckImport.issueCodes.${issue.code}`, {
                          defaultValue: issue.message,
                        })}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            ) : null}
          </section>
        ) : null}

        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button"
            type="button"
            disabled={!text.trim() || previewing || applying}
            onClick={() => void runPreview()}
          >
            {previewing ? t('deckImport.previewing') : t('deckImport.preview')}
          </button>
          <button
            className="button primary"
            type="button"
            disabled={!canApply}
            onClick={() => void applyImport()}
          >
            {applying ? t('deckImport.applying') : t('deckImport.apply')}
          </button>
        </div>
      </div>
    </dialog>
  );
}
