import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useSearchParams } from 'react-router';
import {
  createDeck,
  deleteDeck,
  duplicateDeck,
  listAllDeckSummaries,
  moveDeckToFolder,
  type DeckSummary,
} from '../api/decks';
import {
  createFolder,
  deleteFolder,
  listFolders,
  renameFolder,
  type Folder,
} from '../api/folders';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { StatusBadge } from '../components/StatusBadge';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { formatDate, formatRelativeDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import { DeckEditDialog } from './DeckEditDialog';
import { DeckImportDialog } from './DeckImportDialog';
import {
  buildFolderOptions,
  childFolders,
  deckInFolder,
  folderCoverUrl,
  folderDeckCount,
  folderName,
  folderPath,
  sortDecksByRecent,
  type DeckStatusFilter,
} from '../utils/deckLibrary';
import styles from './DecksPage.module.css';

type DialogState =
  | { kind: 'create' }
  | { kind: 'duplicate'; deck: DeckSummary }
  | { kind: 'move'; deck: DeckSummary }
  | { kind: 'delete'; deck: DeckSummary }
  | { kind: 'folder' }
  | { kind: 'renameFolder'; folder: Folder }
  | { kind: 'deleteFolder'; folder: Folder };

export function DecksPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const { status, user } = useSession();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  const folderParam = searchParams.get('folder');
  const folderId = folderParam && /^\d+$/.test(folderParam) ? Number(folderParam) : null;

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<DeckStatusFilter>('all');
  const [withIssues, setWithIssues] = useState(false);
  const [dialog, setDialog] = useState<DialogState | null>(null);
  const dialogRef = useRef<HTMLDialogElement>(null);

  const [createName, setCreateName] = useState('');
  const [createFormatId, setCreateFormatId] = useState('');
  const [createDescription, setCreateDescription] = useState('');
  const [duplicateName, setDuplicateName] = useState('');
  const [editDeckId, setEditDeckId] = useState<number | null>(null);
  const [importOpen, setImportOpen] = useState(false);
  const [moveFolderId, setMoveFolderId] = useState('');
  const [newFolderName, setNewFolderName] = useState('');
  const [newFolderParent, setNewFolderParent] = useState('');
  const [folderRenameName, setFolderRenameName] = useState('');

  const formats = useQuery({
    queryKey: ['formats'],
    queryFn: listFormats,
    enabled: status === 'authenticated',
  });

  const debouncedSearch = useDebouncedValue(search.trim(), 250);
  const querySearch = search.trim() ? debouncedSearch : '';
  const hasServerFilters =
    querySearch.length > 0 || statusFilter !== 'all' || withIssues;

  const decks = useQuery({
    queryKey: [
      'decks',
      'filtered',
      user?.id ?? null,
      querySearch,
      statusFilter,
      withIssues,
    ],
    queryFn: () => {
      if (user?.id == null) throw new Error('missing user id');
      return listAllDeckSummaries(user.id, {
        name: querySearch || undefined,
        status: statusFilter === 'all' ? undefined : statusFilter,
        hasIssues: withIssues ? true : undefined,
        includeValidation: true,
      });
    },
    enabled: status === 'authenticated' && user?.id != null,
  });

  const library = useQuery({
    queryKey: ['decks', 'library', user?.id ?? null],
    queryFn: () => {
      if (user?.id == null) throw new Error('missing user id');
      return listAllDeckSummaries(user.id, { includeValidation: true });
    },
    enabled:
      status === 'authenticated' && user?.id != null && hasServerFilters,
  });

  const folders = useQuery({
    queryKey: ['folders', user?.id ?? null],
    queryFn: listFolders,
    enabled: status === 'authenticated' && user?.id != null,
  });

  const foldersData = folders.data ?? [];
  const currentFolder = folderId != null
    ? foldersData.find((folder) => folder.id === folderId) ?? null
    : null;
  const currentFolderId = currentFolder?.id ?? null;
  const path = currentFolderId != null ? folderPath(foldersData, currentFolderId) : [];
  const subfolders = childFolders(foldersData, currentFolderId);
  const canCreateFolder = currentFolder == null || currentFolder.parent_id == null;
  const topLevelFolders = childFolders(foldersData, null);

  useEffect(() => {
    if (!createFormatId && formats.data?.[0]?.id != null) {
      setCreateFormatId(String(formats.data[0].id));
    }
  }, [formats.data, createFormatId]);

  useEffect(() => {
    const element = dialogRef.current;
    if (!element) return;
    if (dialog && !element.open) {
      element.showModal();
      requestAnimationFrame(() => {
        element.querySelector<HTMLElement>('input, select')?.focus();
      });
    } else if (!dialog && element.open) {
      element.close();
    }
  }, [dialog]);

  useEffect(() => {
    const menuSelector = 'details[data-card-menu][open]';
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node | null;
      document.querySelectorAll<HTMLDetailsElement>(menuSelector).forEach((menu) => {
        if (!target || !menu.contains(target)) menu.removeAttribute('open');
      });
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      document.querySelectorAll<HTMLDetailsElement>(menuSelector).forEach((menu) => {
        menu.removeAttribute('open');
        menu.querySelector<HTMLElement>('summary')?.focus();
      });
    };
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, []);

  const invalidateLibrary = () => {
    void queryClient.invalidateQueries({ queryKey: ['decks'] });
    void queryClient.invalidateQueries({ queryKey: ['folders'] });
  };

  const finish = () => {
    setDialog(null);
    invalidateLibrary();
  };

  const create = useMutation({
    mutationFn: async () => {
      const deck = await createDeck({
        deck_name: createName.trim(),
        format: Number(createFormatId),
        description: createDescription.trim() || undefined,
      });
      if (currentFolderId != null && deck.id != null) {
        await moveDeckToFolder(deck.id, currentFolderId);
      }
      return deck;
    },
    onSuccess: (deck) => {
      finish();
      if (deck.id != null) navigate(`/decks/${deck.id}`);
    },
  });

  const duplicate = useMutation({
    mutationFn: ({ deck, name }: { deck: DeckSummary; name: string }) =>
      duplicateDeck(deck.id, name.trim() || undefined),
    onSuccess: (copy) => {
      finish();
      if (copy.id != null) navigate(`/decks/${copy.id}`);
    },
  });

  const move = useMutation({
    mutationFn: ({ deck, folderId }: { deck: DeckSummary; folderId: string }) =>
      moveDeckToFolder(deck.id, folderId ? Number(folderId) : null),
    onSuccess: finish,
  });

  const remove = useMutation({
    mutationFn: (deck: DeckSummary) => deleteDeck(deck.id),
    onSuccess: finish,
  });

  const addFolder = useMutation({
    mutationFn: () =>
      createFolder(newFolderName, newFolderParent ? Number(newFolderParent) : null),
    onSuccess: () => {
      setDialog(null);
      setNewFolderName('');
      setNewFolderParent('');
      invalidateLibrary();
    },
  });

  const renameFolderMutation = useMutation({
    mutationFn: ({ folder, name }: { folder: Folder; name: string }) =>
      renameFolder(folder.id, name),
    onSuccess: finish,
  });

  const deleteFolderMutation = useMutation({
    mutationFn: (folder: Folder) => deleteFolder(folder.id),
    onSuccess: (_, folder) => {
      setDialog(null);
      if (currentFolderId === folder.id) {
        navigate(
          folder.parent_id != null ? `/decks?folder=${folder.parent_id}` : '/decks',
        );
      }
      invalidateLibrary();
    },
  });

  const folderOptions = buildFolderOptions(foldersData);
  const unfilteredCache = queryClient.getQueryData<DeckSummary[]>([
    'decks',
    'filtered',
    user?.id ?? null,
    '',
    'all',
    false,
  ]);
  const allDecks = hasServerFilters
    ? (library.data ?? unfilteredCache ?? [])
    : (decks.data ?? []);
  const serverDecks = decks.data ?? [];
  const decksLoading =
    decks.isPending ||
    (hasServerFilters && library.isPending && unfilteredCache == null);
  const decksError = decks.isError
    ? decks.error
    : hasServerFilters && library.isError
      ? library.error
      : null;
  const searching = querySearch.length > 0;
  const visibleDecks = sortDecksByRecent(
    searching
      ? serverDecks
      : serverDecks.filter((deck) => deckInFolder(deck, currentFolderId)),
  );
  const visibleFolders = searching ? [] : subfolders;
  const hasFilters = searching || statusFilter !== 'all' || withIssues;

  const formatName = (id?: number) =>
    formats.data?.find((format) => format.id === id)?.format_name ?? (id != null ? `#${id}` : '—');

  // Commander has no sideboard, so the summary omits that count entirely.
  const isCommanderFormat = (id?: number) =>
    formats.data?.some((format) => format.id === id && format.requires_commander) ?? false;

  const clearFilters = () => {
    setSearch('');
    setStatusFilter('all');
    setWithIssues(false);
  };

  const openCreate = () => {
    setCreateName('');
    setCreateDescription('');
    if (!createFormatId && formats.data?.[0]?.id != null) {
      setCreateFormatId(String(formats.data[0].id));
    }
    setDialog({ kind: 'create' });
  };

  const openEdit = (deck: DeckSummary) => {
    setEditDeckId(deck.id);
  };

  const openDuplicate = (deck: DeckSummary) => {
    const suffix = t('decks.duplicateSuffix');
    setDuplicateName(`${deck.deck_name.slice(0, Math.max(0, 100 - suffix.length))}${suffix}`);
    setDialog({ kind: 'duplicate', deck });
  };

  const openMove = (deck: DeckSummary) => {
    setMoveFolderId(deck.folder_id != null ? String(deck.folder_id) : '');
    setDialog({ kind: 'move', deck });
  };

  const openNewFolder = () => {
    setNewFolderName('');
    setNewFolderParent(
      currentFolder != null && currentFolder.parent_id == null ? String(currentFolder.id) : '',
    );
    setDialog({ kind: 'folder' });
  };

  const openRenameFolder = (folder: Folder) => {
    setFolderRenameName(folder.name);
    setDialog({ kind: 'renameFolder', folder });
  };

  if (status === 'loading') {
    return (
      <section className="page">
        <p className="lede" role="status">
          {t('decks.loading')}
        </p>
      </section>
    );
  }

  if (status !== 'authenticated' || user == null) {
    return (
      <section className="page">
        <h1 className="sr-only">{t('decks.title')}</h1>
        <div className="panel panel-inner">
          <h2 className="auth-subtitle">{t('decks.signInTitle')}</h2>
          <p className="lede">{t('decks.signInText')}</p>
          <Link className="button primary" to="/login" state={{ from: '/decks' }}>
            {t('decks.signIn')}
          </Link>
        </div>
      </section>
    );
  }

  const dialogTitle = dialog
    ? {
        create: t('decks.newDeck'),
        duplicate: t('decks.duplicateTitle'),
        move: t('decks.moveTitle'),
        delete: t('decks.deleteTitle'),
        folder: t('decks.newFolderTitle'),
        renameFolder: t('decks.renameFolderTitle'),
        deleteFolder: t('decks.deleteFolderTitle'),
      }[dialog.kind]
    : '';

  const dialogError = dialog
    ? {
        create: create.error,
        duplicate: duplicate.error,
        move: move.error,
        delete: remove.error,
        folder: addFolder.error,
        renameFolder: renameFolderMutation.error,
        deleteFolder: deleteFolderMutation.error,
      }[dialog.kind]
    : null;

  const busy =
    create.isPending ||
    duplicate.isPending ||
    move.isPending ||
    remove.isPending ||
    addFolder.isPending ||
    renameFolderMutation.isPending ||
    deleteFolderMutation.isPending;

  const hasAnyContent = allDecks.length > 0 || foldersData.length > 0;
  const isEmptyFolder = currentFolderId != null && !hasFilters;
  const nothingVisible = visibleFolders.length === 0 && visibleDecks.length === 0;

  return (
    <section className="page">
      <h1 className="sr-only">{t('decks.title')}</h1>

      {currentFolderId != null ? (
        <nav className={styles.breadcrumb} aria-label={t('decks.breadcrumb')}>
          <Link className={styles.crumbLink} to="/decks">
            {t('decks.title')}
          </Link>
          {path.map((folder, index) => (
            <span key={folder.id} className={styles.crumb}>
              <span className={styles.crumbSep} aria-hidden="true">
                /
              </span>
              {index === path.length - 1 ? (
                <span aria-current="page">{folder.name}</span>
              ) : (
                <Link className={styles.crumbLink} to={`/decks?folder=${folder.id}`}>
                  {folder.name}
                </Link>
              )}
            </span>
          ))}
        </nav>
      ) : null}

      <div className={styles.toolbar}>
        <label className={`filter-field ${styles.search}`}>
          <span className="filter-label">{t('decks.search')}</span>
          <span className="field">
            <input
              type="search"
              value={search}
              placeholder={t('decks.searchPlaceholder')}
              onChange={(event) => setSearch(event.target.value)}
            />
          </span>
        </label>

        <div className={styles.filterGroup}>
          <div className="segmented-control" role="group" aria-label={t('decks.filter')}>
            {(['all', 'draft', 'pending_review', 'published'] as const).map((option) => (
              <button
                key={option}
                className="segment-button"
                type="button"
                aria-pressed={statusFilter === option}
                onClick={() => setStatusFilter(option)}
              >
                {t(`decks.${option}`)}
              </button>
            ))}
          </div>
          <button
            className={`button ghost ${styles.issuesToggle}`}
            type="button"
            aria-pressed={withIssues}
            onClick={() => setWithIssues((value) => !value)}
          >
            {t('decks.withIssues')}
          </button>
        </div>

        <div className={styles.toolbarActions}>
          <button className="button primary" type="button" onClick={openCreate}>
            {t('decks.newDeck')}
          </button>
          <button
            className="button ghost"
            type="button"
            disabled={!formats.data?.some((format) => format.id != null)}
            onClick={() => setImportOpen(true)}
          >
            {t('decks.importList')}
          </button>
          {canCreateFolder ? (
            <button className="button ghost" type="button" onClick={openNewFolder}>
              {t('decks.newFolder')}
            </button>
          ) : null}
          <p className={styles.librarySummary}>
            <span>{t('decks.libraryDeckCount', { count: allDecks.length })}</span>
            <span aria-hidden="true">·</span>
            <span>{t('decks.libraryFolderCount', { count: foldersData.length })}</span>
          </p>
        </div>
      </div>

      {folders.isError ? (
        <FormAlert tone="error">{t('decks.foldersError')}</FormAlert>
      ) : null}

      {decksError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(decksError)}</FormAlert>
          <button
            className="button"
            type="button"
            onClick={() => {
              void decks.refetch();
              if (hasServerFilters) void library.refetch();
            }}
          >
            {t('common.retry')}
          </button>
        </div>
      ) : decksLoading ? (
        <p className={styles.state} role="status">
          {t('decks.loading')}
        </p>
      ) : !hasAnyContent ? (
        <div className={`panel panel-inner ${styles.empty}`}>
          <h2 className="auth-subtitle">{t('decks.emptyTitle')}</h2>
          <p className="lede">{t('decks.emptyText')}</p>
          <button className="button primary" type="button" onClick={openCreate}>
            {t('decks.newDeck')}
          </button>
        </div>
      ) : nothingVisible ? (
        <div className={`panel panel-inner ${styles.empty}`}>
          <h2 className="auth-subtitle">
            {isEmptyFolder ? t('decks.folderEmptyTitle') : t('decks.noMatches')}
          </h2>
          <p className="lede">
            {isEmptyFolder ? t('decks.folderEmptyText') : t('decks.noMatchesText')}
          </p>
          {hasFilters ? (
            <button className="button" type="button" onClick={clearFilters}>
              {t('decks.clearFilters')}
            </button>
          ) : (
            <button className="button primary" type="button" onClick={openCreate}>
              {t('decks.newDeck')}
            </button>
          )}
        </div>
      ) : (
        <ul className={styles.list}>
          {visibleFolders.map((folder) => (
            <FolderCard
              key={folder.id}
              folder={folder}
              deckCount={folderDeckCount(foldersData, allDecks, folder.id)}
              subfolderCount={childFolders(foldersData, folder.id).length}
              coverUrl={folderCoverUrl(foldersData, allDecks, folder.id)}
              href={`/decks?folder=${folder.id}`}
              onRename={() => openRenameFolder(folder)}
              onDelete={() => setDialog({ kind: 'deleteFolder', folder })}
            />
          ))}
          {visibleDecks.map((deck) => (
            <DeckCard
              key={deck.id}
              deck={deck}
              formatName={formatName(deck.format)}
              isCommander={isCommanderFormat(deck.format)}
              folderLabel={
                searching || (deck.folder_id ?? null) !== currentFolderId
                  ? folderName(foldersData, deck.folder_id)
                  : ''
              }
              onEdit={() => openEdit(deck)}
              canManage={user?.id === deck.user_id}
              onDuplicate={() => openDuplicate(deck)}
              onMove={() => openMove(deck)}
              onDelete={() => setDialog({ kind: 'delete', deck })}
            />
          ))}
        </ul>
      )}

      <dialog
        ref={dialogRef}
        className={styles.dialog}
        aria-labelledby="deck-dialog-title"
        onClose={() => setDialog(null)}
      >
        {dialog ? (
          <div className={styles.dialogBody}>
            <div className={styles.dialogHead}>
              <h2 id="deck-dialog-title">{dialogTitle}</h2>
              <button
                className={styles.dialogClose}
                type="button"
                aria-label={t('common.close')}
                title={t('common.close')}
                onClick={() => setDialog(null)}
              >
                <svg viewBox="0 0 24 24" aria-hidden="true">
                  <path
                    d="M6 6l12 12M18 6L6 18"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.8"
                    strokeLinecap="round"
                  />
                </svg>
              </button>
            </div>

            {dialogError ? <FormAlert tone="error">{messageFor(dialogError)}</FormAlert> : null}

            {dialog.kind === 'create' ? (
              <form className={styles.dialogForm} onSubmit={(event) => {
                event.preventDefault();
                if (createName.trim() && createFormatId) create.mutate();
              }}>
                {currentFolder ? (
                  <p className={styles.dialogHint}>
                    {t('decks.createInFolder', { name: currentFolder.name })}
                  </p>
                ) : null}
                <label className="filter-field">
                  <span className="filter-label">{t('decks.name')}</span>
                  <span className="field">
                    <input
                      value={createName}
                      maxLength={100}
                      placeholder={t('decks.namePlaceholder')}
                      onChange={(event) => setCreateName(event.target.value)}
                      autoFocus
                      required
                    />
                  </span>
                </label>
                <label className="filter-field">
                  <span className="filter-label">{t('decks.format')}</span>
                  <span className="field">
                    <select
                      value={createFormatId}
                      onChange={(event) => setCreateFormatId(event.target.value)}
                      required
                    >
                      {(formats.data ?? []).map((format) =>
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
                      value={createDescription}
                      maxLength={500}
                      placeholder={t('decks.descriptionPlaceholder')}
                      onChange={(event) => setCreateDescription(event.target.value)}
                    />
                  </span>
                </label>
                {formats.isError ? <FormAlert tone="error">{t('decks.formatsError')}</FormAlert> : null}
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button
                    className="button primary"
                    type="submit"
                    disabled={busy || !createName.trim() || !createFormatId}
                  >
                    {create.isPending ? t('decks.creating') : t('decks.create')}
                  </button>
                </div>
              </form>
            ) : null}

            {dialog.kind === 'duplicate' ? (
              <form className={styles.dialogForm} onSubmit={(event) => {
                event.preventDefault();
                duplicate.mutate({ deck: dialog.deck, name: duplicateName });
              }}>
                <p className={styles.dialogHint}>
                  {t('decks.duplicateHelp', { name: dialog.deck.deck_name })}
                </p>
                <label className="filter-field">
                  <span className="filter-label">{t('decks.name')}</span>
                  <span className="field">
                    <input
                      value={duplicateName}
                      maxLength={100}
                      placeholder={t('decks.duplicatePlaceholder')}
                      onChange={(event) => setDuplicateName(event.target.value)}
                      autoFocus
                    />
                  </span>
                </label>
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button
                    className="button primary"
                    type="submit"
                    disabled={busy || !duplicateName.trim()}
                  >
                    {duplicate.isPending ? t('decks.duplicating') : t('decks.duplicate')}
                  </button>
                </div>
              </form>
            ) : null}

            {dialog.kind === 'move' ? (
              <form className={styles.dialogForm} onSubmit={(event) => {
                event.preventDefault();
                move.mutate({ deck: dialog.deck, folderId: moveFolderId });
              }}>
                <label className="filter-field">
                  <span className="filter-label">{t('decks.folder')}</span>
                  <span className="field">
                    <select
                      value={moveFolderId}
                      onChange={(event) => setMoveFolderId(event.target.value)}
                      autoFocus
                    >
                      <option value="">{t('decks.rootFolder')}</option>
                      {folderOptions.map((option) => (
                        <option key={option.id} value={option.id}>
                          {option.depth === 1 ? `— ${option.name}` : option.name}
                        </option>
                      ))}
                    </select>
                  </span>
                </label>
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button className="button primary" type="submit" disabled={busy}>
                    {move.isPending ? t('decks.moving') : t('decks.move')}
                  </button>
                </div>
              </form>
            ) : null}

            {dialog.kind === 'delete' ? (
              <div className={styles.dialogForm}>
                <p className={styles.dialogHint}>
                  {t('decks.deleteConfirm', { name: dialog.deck.deck_name })}
                </p>
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button
                    className="button danger"
                    type="button"
                    disabled={busy}
                    onClick={() => remove.mutate(dialog.deck)}
                  >
                    {remove.isPending ? t('decks.deleting') : t('decks.delete')}
                  </button>
                </div>
              </div>
            ) : null}

            {dialog.kind === 'folder' ? (
              <form className={styles.dialogForm} onSubmit={(event) => {
                event.preventDefault();
                if (newFolderName.trim()) addFolder.mutate();
              }}>
                <label className="filter-field">
                  <span className="filter-label">{t('decks.folderName')}</span>
                  <span className="field">
                    <input
                      value={newFolderName}
                      maxLength={100}
                      onChange={(event) => setNewFolderName(event.target.value)}
                      autoFocus
                      required
                    />
                  </span>
                </label>
                <label className="filter-field">
                  <span className="filter-label">{t('decks.folderParent')}</span>
                  <span className="field">
                    <select
                      value={newFolderParent}
                      onChange={(event) => setNewFolderParent(event.target.value)}
                    >
                      <option value="">{t('decks.folderRoot')}</option>
                      {topLevelFolders.map((folder) => (
                        <option key={folder.id} value={folder.id}>
                          {folder.name}
                        </option>
                      ))}
                    </select>
                  </span>
                </label>
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button className="button primary" type="submit" disabled={busy || !newFolderName.trim()}>
                    {addFolder.isPending ? t('decks.creating') : t('decks.createFolder')}
                  </button>
                </div>
              </form>
            ) : null}

            {dialog.kind === 'renameFolder' ? (
              <form className={styles.dialogForm} onSubmit={(event) => {
                event.preventDefault();
                if (folderRenameName.trim()) {
                  renameFolderMutation.mutate({
                    folder: dialog.folder,
                    name: folderRenameName.trim(),
                  });
                }
              }}>
                <label className="filter-field">
                  <span className="filter-label">{t('decks.folderName')}</span>
                  <span className="field">
                    <input
                      value={folderRenameName}
                      maxLength={100}
                      onChange={(event) => setFolderRenameName(event.target.value)}
                      autoFocus
                      required
                    />
                  </span>
                </label>
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button
                    className="button primary"
                    type="submit"
                    disabled={busy || !folderRenameName.trim()}
                  >
                    {renameFolderMutation.isPending ? t('decks.saving') : t('common.save')}
                  </button>
                </div>
              </form>
            ) : null}

            {dialog.kind === 'deleteFolder' ? (
              <div className={styles.dialogForm}>
                <p className={styles.dialogHint}>
                  {t('decks.deleteFolderConfirm', { name: dialog.folder.name })}
                </p>
                <div className={styles.dialogActions}>
                  <button className="button ghost" type="button" onClick={() => setDialog(null)}>
                    {t('common.cancel')}
                  </button>
                  <button
                    className="button danger"
                    type="button"
                    disabled={busy}
                    onClick={() => deleteFolderMutation.mutate(dialog.folder)}
                  >
                    {deleteFolderMutation.isPending ? t('decks.deleting') : t('decks.delete')}
                  </button>
                </div>
              </div>
            ) : null}
          </div>
        ) : null}
      </dialog>

      {importOpen && formats.data && formats.data.length > 0 ? (
        <DeckImportDialog
          target="new"
          formats={formats.data}
          defaultFormatId={Number(createFormatId) || formats.data[0]?.id || 0}
          folderId={currentFolderId}
          onClose={() => setImportOpen(false)}
          onImported={(deck) => {
            setImportOpen(false);
            void queryClient.invalidateQueries({ queryKey: ['decks'] });
            if (deck.id != null) navigate(`/decks/${deck.id}`);
          }}
        />
      ) : null}

      {editDeckId != null ? (
        <DeckEditDialog deckId={editDeckId} onClose={() => setEditDeckId(null)} />
      ) : null}
    </section>
  );
}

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

function FolderCard({
  folder,
  deckCount,
  subfolderCount,
  coverUrl,
  href,
  onRename,
  onDelete,
}: {
  folder: Folder;
  deckCount: number;
  subfolderCount: number;
  coverUrl: string | null;
  href: string;
  onRename: () => void;
  onDelete: () => void;
}) {
  const { t } = useTranslation();
  const closeMenuAnd = (action: () => void) => (event: React.MouseEvent<HTMLButtonElement>) => {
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
        <p className={styles.folderCount}>
          <span>{t('decks.folderCount', { count: deckCount })}</span>
          {subfolderCount > 0 ? (
            <span>{t('decks.subfolderCount', { count: subfolderCount })}</span>
          ) : null}
        </p>
      </div>
    </li>
  );
}

function DeckCard({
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

  const closeMenuAnd = (action: () => void) => (event: React.MouseEvent<HTMLButtonElement>) => {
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
