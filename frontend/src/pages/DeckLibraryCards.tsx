import type { MouseEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import type { DeckSummary } from '../api/decks';
import type { Folder } from '../api/folders';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, formatRelativeDate } from '../i18n/format';
import styles from './DecksPage.module.css';

function FolderGlyph() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path
        d="M3 6.5A1.5 1.5 0 0 1 4.5 5h4l2 2h9A1.5 1.5 0 0 1 21 8.5v9A1.5 1.5 0 0 1 19.5 19h-15A1.5 1.5 0 0 1 3 17.5z"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.4"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function FolderCard({
  folder,
  deckCount,
  subfolderCount,
  coverUrl,
  href,
  onRename,
  onDelete,
}: {
  folder: Folder;
  deckCount: number | null;
  subfolderCount: number;
  coverUrl: string | null;
  href: string;
  onRename: () => void;
  onDelete: () => void;
}) {
  const { t } = useTranslation();
  const closeMenuAnd = (action: () => void) => (event: MouseEvent<HTMLButtonElement>) => {
    event.currentTarget.closest('details')?.removeAttribute('open');
    action();
  };

  return (
    <li className={`panel ${styles.folder} ${styles.card}`}>
      <Link className={styles.cardLink} to={href} aria-hidden="true" tabIndex={-1} />
      {coverUrl ? (
        <img className={styles.folderCover} src={coverUrl} alt="" loading="lazy" decoding="async" />
      ) : null}
      <div className={styles.folderBody}>
        <div className={styles.deckHead}>
          <span className={styles.folderBadge} aria-hidden="true">
            <FolderGlyph />
          </span>
          <h2 title={folder.name}>
            <Link to={href}>{folder.name}</Link>
          </h2>
          <details className={styles.actions} data-card-menu>
            <summary aria-label={t('decks.folderActions')} title={t('decks.folderActions')}>
              ⋯
            </summary>
            <div className={styles.menu}>
              <button type="button" onClick={closeMenuAnd(onRename)}>
                {t('decks.renameFolder')}
              </button>
              <button type="button" className={styles.menuDanger} onClick={closeMenuAnd(onDelete)}>
                {t('decks.deleteFolder')}
              </button>
            </div>
          </details>
        </div>
        {deckCount != null || subfolderCount > 0 ? (
          <p className={styles.folderCount}>
            {deckCount != null ? (
              <span>{t('decks.folderCount', { count: deckCount })}</span>
            ) : null}
            {subfolderCount > 0 ? (
              <span>{t('decks.subfolderCount', { count: subfolderCount })}</span>
            ) : null}
          </p>
        ) : null}
      </div>
    </li>
  );
}

export function DeckCard({
  deck,
  formatName,
  folderLabel,
  isCommander,
  canManage,
  onEdit,
  onDuplicate,
  onMove,
  onDelete,
}: {
  deck: DeckSummary;
  formatName: string;
  folderLabel: string;
  isCommander: boolean;
  canManage: boolean;
  onEdit: () => void;
  onDuplicate: () => void;
  onMove: () => void;
  onDelete: () => void;
}) {
  const { t } = useTranslation();
  const absolute = deck.last_modification
    ? formatDate(deck.last_modification, { dateStyle: 'medium', timeStyle: 'short' })
    : '';
  const href = `/decks/${deck.id}`;
  const errorCount = typeof deck.error_count === 'number' ? deck.error_count : null;
  const warningCount = typeof deck.warning_count === 'number' ? deck.warning_count : null;
  const validationStatus = deck.validation_status ?? null;
  const validationTone =
    validationStatus === 'legal'
      ? styles.validationLegal
      : validationStatus === 'illegal'
        ? styles.validationIllegal
        : styles.validationUnknown;
  const hasValidation =
    validationStatus != null ||
    (errorCount != null && errorCount > 0) ||
    (warningCount != null && warningCount > 0);

  const closeMenuAnd = (action: () => void) => (event: MouseEvent<HTMLButtonElement>) => {
    event.currentTarget.closest('details')?.removeAttribute('open');
    action();
  };

  return (
    <li className={`panel panel-inner ${styles.deck} ${styles.card}`}>
      <Link className={styles.cardLink} to={href} aria-hidden="true" tabIndex={-1} />
      {deck.cover_art_crop_url ? (
        <img className={styles.cover} src={deck.cover_art_crop_url} alt="" loading="lazy" />
      ) : (
        <span className={styles.coverFallback} aria-hidden="true">
          {deck.deck_name.slice(0, 1).toUpperCase()}
        </span>
      )}
      <div className={styles.deckBody}>
        <div className={styles.deckHead}>
          <h2 title={deck.deck_name}>
            <Link to={href}>{deck.deck_name}</Link>
          </h2>
          <details className={styles.actions} data-card-menu>
            <summary aria-label={t('decks.actions')} title={t('decks.actions')}>
              ⋯
            </summary>
            <div className={styles.menu}>
              {canManage ? (
                <button type="button" onClick={closeMenuAnd(onEdit)}>
                  {t('decks.edit')}
                </button>
              ) : null}
              <button type="button" onClick={closeMenuAnd(onDuplicate)}>
                {t('decks.duplicate')}
              </button>
              {canManage ? (
                <>
                  <button type="button" onClick={closeMenuAnd(onMove)}>
                    {t('decks.move')}
                  </button>
                  <button
                    type="button"
                    className={styles.menuDanger}
                    onClick={closeMenuAnd(onDelete)}
                  >
                    {t('decks.delete')}
                  </button>
                </>
              ) : null}
            </div>
          </details>
        </div>
        <p className={styles.meta}>
          <span>{formatName}</span>
          {folderLabel ? <span>{t('decks.folderValue', { name: folderLabel })}</span> : null}
        </p>
        <div className={styles.deckFoot}>
          <StatusBadge tone={deck.status === 'published' ? 'legal' : 'warning'}>
            {t(`decks.${deck.status ?? 'draft'}`)}
          </StatusBadge>
          <span className={styles.counts}>
            {t('decks.main')}: {deck.main_count}
            {isCommander ? null : (
              <>
                {' · '}
                {t('decks.sideboard')}: {deck.sideboard_count}
              </>
            )}
            {deck.maybeboard_count ? ` · ${t('decks.maybeboard')}: ${deck.maybeboard_count}` : ''}
          </span>
        </div>
        {hasValidation ? (
          <p className={styles.validation}>
            {validationStatus ? (
              <span className={`${styles.validationItem} ${validationTone}`}>
                {t(`decks.validationStatus.${validationStatus}`)}
              </span>
            ) : null}
            {errorCount != null && errorCount > 0 ? (
              <span className={`${styles.validationItem} ${styles.validationError}`}>
                {t('decks.errors', { count: errorCount })}
              </span>
            ) : null}
            {warningCount != null && warningCount > 0 ? (
              <span className={`${styles.validationItem} ${styles.validationWarning}`}>
                {t('decks.warnings', { count: warningCount })}
              </span>
            ) : null}
          </p>
        ) : null}
        {deck.last_modification ? (
          <p className={styles.updated} title={absolute}>
            {t('decks.updated', { date: formatRelativeDate(deck.last_modification) })}
          </p>
        ) : null}
      </div>
    </li>
  );
}
