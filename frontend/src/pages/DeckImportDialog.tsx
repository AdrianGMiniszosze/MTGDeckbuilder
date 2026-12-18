import { useEffect, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { CardFormat } from '../api/formats';
import {
  createDeck,
  deleteDeck,
  importDeck,
  importDeckFromUrl,
  moveDeckToFolder,
  type CompleteDeck,
  type DeckImportRequest,
  type DeckImportResponse,
} from '../api/decks';
import { isApiError } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckImportDialog.module.css';

type ImportTarget =
  | {
      target: 'existing';
      deck: CompleteDeck;
      commander: boolean;
    }
  | {
      target: 'new';
      formats: CardFormat[];
      defaultFormatId: number;
      folderId: number | null;
    };

type DialogProps = ImportTarget & {
  onClose: () => void;
  onImported: (deck: CompleteDeck) => void;
};

export function DeckImportDialog(props: DialogProps) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const createdDeckIdRef = useRef<number | null>(null);
  const appliedRef = useRef(false);

  const isNew = props.target === 'new';
  const existingDeck = props.target === 'existing' ? props.deck : null;
  const deckVersionRef = useRef<number | undefined>(existingDeck?.version);
  const commander = props.target === 'existing' ? props.commander : false;
  const formats = props.target === 'new' ? props.formats : [];
  const folderId = props.target === 'new' ? props.folderId : null;
  const hasCards =
    existingDeck != null &&
    existingDeck.main_board.length +
      (existingDeck.side_board?.length ?? 0) +
      (existingDeck.maybe_board?.length ?? 0) >
      0;

  const [deckId, setDeckId] = useState<number | null>(
    existingDeck != null ? existingDeck.id : null,
  );
  const [deckName, setDeckName] = useState('');
  const [formatId, setFormatId] = useState(
    props.target === 'new' ? String(props.defaultFormatId) : '',
  );
  const [description, setDescription] = useState('');
  const [source, setSource] = useState<'text' | 'url'>('text');
  const [text, setText] = useState('');
  const [url, setUrl] = useState('');
  const [mode, setMode] = useState<DeckImportRequest['mode']>(
    isNew || !hasCards ? 'replace' : 'merge',
  );
  const [preview, setPreview] = useState<DeckImportResponse | null>(null);
  const [previewing, setPreviewing] = useState(false);
  const [applying, setApplying] = useState(false);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    dialogRef.current?.showModal();
  }, []);

  // A new-deck preview creates the deck first. If the dialog closes before
  // applying, discard that temporary deck so the library stays clean.
  useEffect(
    () => () => {
      const createdId = createdDeckIdRef.current;
      if (createdId != null && !appliedRef.current) {
        void deleteDeck(createdId, deckVersionRef.current)
          .then(() => queryClient.invalidateQueries({ queryKey: ['decks'] }))
          .catch(() => undefined);
      }
    },
    [queryClient],
  );

  const resetPreview = () => {
    setPreview(null);
    setError(null);
  };

  const readyToPreview =
    (source === 'url' ? url.trim().length > 0 : text.trim().length > 0) &&
    (!isNew || deckId != null || (deckName.trim().length > 0 && formatId !== ''));

  const runImport = (id: number, dryRun: boolean) =>
    source === 'url'
      ? importDeckFromUrl(
          id,
          { url: url.trim(), mode, dry_run: dryRun },
          deckVersionRef.current,
        )
      : importDeck(id, { text, mode, dry_run: dryRun }, deckVersionRef.current);

  const ensureDeck = async (): Promise<number> => {
    if (deckId != null) return deckId;
    if (!isNew) throw new Error('Deck not loaded');
    const created = await createDeck({
      deck_name: deckName.trim(),
      format: Number(formatId),
      description: description.trim() || undefined,
    });
    if (created.id == null) throw new Error('Deck was not created');
    createdDeckIdRef.current = created.id;
    deckVersionRef.current = created.version;
    setDeckId(created.id);
    if (folderId != null) {
      const moved = await moveDeckToFolder(created.id, folderId, deckVersionRef.current);
      deckVersionRef.current = moved.version ?? deckVersionRef.current;
    }
    return created.id;
  };

  const runPreview = async () => {
    if (!readyToPreview || previewing || applying) return;
    setPreviewing(true);
    setError(null);
    try {
      const id = await ensureDeck();
      const result = await runImport(id, true);
      setPreview(result);
    } catch (cause) {
      setPreview(null);
      setError(cause);
    } finally {
      setPreviewing(false);
    }
  };

  const replaceBlocked =
    mode === 'replace' && (preview?.issues.length ?? 0) > 0;
  const canImport =
    readyToPreview &&
    !previewing &&
    !applying &&
    (preview == null ||
      (preview.summary.resolved > 0 && !replaceBlocked));

  const applyImport = async () => {
    if (!canImport) return;
    setApplying(true);
    setError(null);
    try {
      const id = await ensureDeck();
      let current = preview;
      if (current == null) {
        current = await runImport(id, true);
        setPreview(current);
        if (
          current.summary.resolved === 0 ||
          current.summary.unresolved > 0 ||
          (mode === 'replace' && current.issues.length > 0)
        ) {
          // Let the user review the report first; a second click on merge
          // applies the resolved lines, while replace stays blocked.
          return;
        }
      }
      if (
        current.summary.resolved === 0 ||
        (mode === 'replace' && current.issues.length > 0)
      ) {
        return;
      }
      const result = await runImport(id, false);
      appliedRef.current = true;
      if (result.deck) {
        props.onImported(result.deck);
      }
      props.onClose();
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
      onClose={props.onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current) props.onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <div>
            <h2 id="deck-import-title">
              {t(isNew ? 'deckImport.newTitle' : 'deckImport.title')}
            </h2>
            <p className={styles.hint}>
              {t(isNew ? 'deckImport.newHint' : 'deckImport.hint')}
            </p>
          </div>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            title={t('common.close')}
            onClick={props.onClose}
          >
            ×
          </button>
        </div>

        {isNew ? (
          <div className={styles.fields}>
            <label className="filter-field">
              <span className="filter-label">{t('decks.name')}</span>
              <span className="field">
                <input
                  value={deckName}
                  maxLength={100}
                  placeholder={t('decks.namePlaceholder')}
                  disabled={deckId != null}
                  onChange={(event) => setDeckName(event.target.value)}
                  autoFocus
                  required
                />
              </span>
            </label>
            <label className="filter-field">
              <span className="filter-label">{t('decks.format')}</span>
              <span className="field">
                <select
                  value={formatId}
                  disabled={deckId != null}
                  onChange={(event) => setFormatId(event.target.value)}
                  required
                >
                  {formats.map((format) =>
                    format.id != null ? (
                      <option key={format.id} value={format.id}>
                        {format.format_name}
                      </option>
                    ) : null,
                  )}
                </select>
              </span>
            </label>
            <label className="filter-field">
              <span className="filter-label">{t('decks.description')}</span>
              <span className="field">
                <input
                  value={description}
                  maxLength={500}
                  placeholder={t('decks.descriptionPlaceholder')}
                  disabled={deckId != null}
                  onChange={(event) => setDescription(event.target.value)}
                />
              </span>
            </label>
            {deckId != null ? (
              <p className={styles.hint}>{t('deckImport.createdHint')}</p>
            ) : null}
          </div>
        ) : (
          <>
            <div className={styles.modeRow}>
              <span className="filter-label">{t('deckImport.mode')}</span>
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
          </>
        )}

        <div className={styles.modeRow}>
          <span className="filter-label">{t('deckImport.source')}</span>
          <div className="segmented-control" role="group" aria-label={t('deckImport.source')}>
            {(['text', 'url'] as const).map((option) => (
              <button
                key={option}
                className="segment-button"
                type="button"
                aria-pressed={source === option}
                onClick={() => {
                  setSource(option);
                  resetPreview();
                }}
              >
                {t(option === 'text' ? 'deckImport.sourceText' : 'deckImport.sourceUrl')}
              </button>
            ))}
          </div>
        </div>

        {source === 'text' ? (
          <label className="filter-field">
            <span className="filter-label">{t('deckImport.textLabel')}</span>
            <span className={`field ${styles.textField}`}>
              <textarea
                ref={textareaRef}
                value={text}
                rows={isNew ? 8 : 10}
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
        ) : (
          <>
            <label className="filter-field">
              <span className="filter-label">{t('deckImport.urlLabel')}</span>
              <span className="field">
                <input
                  type="url"
                  value={url}
                  maxLength={2048}
                  placeholder={t('deckImport.urlPlaceholder')}
                  spellCheck={false}
                  onChange={(event) => {
                    setUrl(event.target.value);
                    resetPreview();
                  }}
                />
              </span>
            </label>
            <p className={styles.hint}>{t('deckImport.urlHint')}</p>
          </>
        )}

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

        {error ? (
          <div className={styles.errorBlock}>
            <FormAlert tone="error">{messageFor(error)}</FormAlert>
            {isApiError(error) && error.code === 'IMPORT_URL_UNSUPPORTED' ? (
              <button
                className="button ghost"
                type="button"
                onClick={() => {
                  setSource('text');
                  setError(null);
                  requestAnimationFrame(() => textareaRef.current?.focus());
                }}
              >
                {t('deckImport.useTextFallback')}
              </button>
            ) : null}
          </div>
        ) : null}

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={props.onClose}>
            {t('common.cancel')}
          </button>
          <button
            className="button"
            type="button"
            disabled={!readyToPreview || previewing || applying}
            onClick={() => void runPreview()}
          >
            {previewing ? t('deckImport.previewing') : t('deckImport.preview')}
          </button>
          <button
            className="button primary"
            type="button"
            disabled={!canImport}
            onClick={() => void applyImport()}
          >
            {applying ? t('deckImport.applying') : t('deckImport.apply')}
          </button>
        </div>
      </div>
    </dialog>
  );
}
