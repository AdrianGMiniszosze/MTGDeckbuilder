import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  deleteCollectionEntry,
  listCollection,
  updateCollectionEntry,
  type CollectionEntry,
  type CollectionSort,
} from '../api/collection';
import { isApiError } from '../api/errors';
import { CardArtwork } from '../components/CardArtwork';
import { FormAlert } from '../components/FormAlert';
import { ManaCost } from '../components/ManaCost';
import { Pagination } from '../components/Pagination';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { formatDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './CollectionPage.module.css';

const RARITIES = ['common', 'uncommon', 'rare', 'mythic', 'special', 'bonus'] as const;
const FINISHES = ['nonfoil', 'foil', 'etched'] as const;
const CONDITIONS = [
  'mint',
  'near_mint',
  'lightly_played',
  'moderately_played',
  'heavily_played',
  'damaged',
] as const;
const LANGUAGES = ['en', 'es', 'fr', 'de', 'it', 'pt', 'ja', 'ko', 'ru', 'zhs', 'zht'] as const;
const SORTS: CollectionSort[] = ['name', 'set', 'rarity', 'quantity', 'updated_at'];
const PAGE_SIZE = 20;
const MAX_QUANTITY = 9999;

export function CollectionPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const { status, user } = useSession();
  const queryClient = useQueryClient();

  const [search, setSearch] = useState('');
  const [setCode, setSetCode] = useState('');
  const querySearch = useDebouncedValue(search.trim(), 250);
  const querySet = useDebouncedValue(setCode.trim(), 250);
  const [rarity, setRarity] = useState('');
  const [finish, setFinish] = useState('');
  const [condition, setCondition] = useState('');
  const [language, setLanguage] = useState('');
  const [sort, setSort] = useState<CollectionSort>('name');
  const [direction, setDirection] = useState<'asc' | 'desc'>('asc');
  const [page, setPage] = useState(0);
  const [actionError, setActionError] = useState<unknown>(null);

  useEffect(() => {
    setPage(0);
  }, [querySearch, querySet, rarity, finish, condition, language, sort, direction]);

  const collection = useQuery({
    queryKey: [
      'collection',
      user?.id ?? null,
      { querySearch, querySet, rarity, finish, condition, language, sort, direction, page },
    ],
    queryFn: () =>
      listCollection({
        search: querySearch || undefined,
        set: querySet || undefined,
        rarity: (rarity || undefined) as CollectionEntry['rarity'],
        finish: (finish || undefined) as CollectionEntry['finish'],
        condition: (condition || undefined) as CollectionEntry['condition'],
        language: language || undefined,
        sort,
        direction,
        pageSize: PAGE_SIZE,
        pageNumber: page,
      }),
    enabled: status === 'authenticated' && user?.id != null,
  });

  const quantityMutation = useMutation({
    mutationFn: ({ entry, quantity }: { entry: CollectionEntry; quantity: number }) =>
      updateCollectionEntry(entry.id, quantity),
    onMutate: () => setActionError(null),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['collection'] }),
    onError: (error) => setActionError(error),
  });

  const deleteMutation = useMutation({
    mutationFn: (entryId: number) => deleteCollectionEntry(entryId),
    onMutate: () => setActionError(null),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['collection'] }),
    onError: (error) => setActionError(error),
  });

  const hasFilters = Boolean(
    querySearch || querySet || rarity || finish || condition || language || sort !== 'name' || direction !== 'asc',
  );
  const invalidFilterError =
    collection.isError &&
    isApiError(collection.error) &&
    collection.error.code === 'INVALID_COLLECTION_DATA' &&
    hasFilters;
  const busy =
    quantityMutation.isPending
      ? quantityMutation.variables?.entry.id
      : deleteMutation.isPending
        ? deleteMutation.variables
        : null;

  const clearFilters = () => {
    setSearch('');
    setSetCode('');
    setRarity('');
    setFinish('');
    setCondition('');
    setLanguage('');
    setSort('name');
    setDirection('asc');
  };

  if (status === 'loading') {
    return (
      <section className="page">
        <p className="lede" role="status">
          {t('common.loading')}
        </p>
      </section>
    );
  }

  if (status !== 'authenticated' || user == null) {
    return (
      <section className="page">
        <h1 className="sr-only">{t('collection.title')}</h1>
        <div className="panel panel-inner">
          <h2 className="auth-subtitle">{t('collection.signInTitle')}</h2>
          <p className="lede">{t('collection.signInText')}</p>
          <Link className="button primary" to="/login" state={{ from: '/collection' }}>
            {t('collection.signIn')}
          </Link>
        </div>
      </section>
    );
  }

  const entries = collection.data?.collection ?? [];
  const pageInfo = collection.data?.page_info;

  return (
    <section className="page">
      <h1 className="sr-only">{t('collection.title')}</h1>
      {collection.data ? (
        <p className={styles.summary}>
          {t('collection.summary', {
            entries: collection.data.total_entries,
            cards: collection.data.total_cards,
          })}
        </p>
      ) : null}

      <form className={`panel panel-inner ${styles.filters}`} onSubmit={(event) => event.preventDefault()}>
        <label className="filter-field">
          <span className="filter-label">{t('collection.search')}</span>
          <span className="field">
            <input
              type="search"
              value={search}
              maxLength={200}
              placeholder={t('collection.searchPlaceholder')}
              onChange={(event) => setSearch(event.target.value)}
            />
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('collection.setCode')}</span>
          <span className="field">
            <input
              value={setCode}
              maxLength={10}
              placeholder="DMU"
              autoCapitalize="characters"
              onChange={(event) => setSetCode(event.target.value)}
            />
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('collection.rarity')}</span>
          <span className="field">
            <select value={rarity} onChange={(event) => setRarity(event.target.value)}>
              <option value="">{t('collection.all')}</option>
              {RARITIES.map((option) => (
                <option key={option} value={option}>
                  {t(`rarity.${option}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('collection.finish')}</span>
          <span className="field">
            <select value={finish} onChange={(event) => setFinish(event.target.value)}>
              <option value="">{t('collection.all')}</option>
              {FINISHES.map((option) => (
                <option key={option} value={option}>
                  {t(`deckPage.finishes.${option}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('collection.condition')}</span>
          <span className="field">
            <select value={condition} onChange={(event) => setCondition(event.target.value)}>
              <option value="">{t('collection.all')}</option>
              {CONDITIONS.map((option) => (
                <option key={option} value={option}>
                  {t(`collection.conditions.${option}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('collection.language')}</span>
          <span className="field">
            <select value={language} onChange={(event) => setLanguage(event.target.value)}>
              <option value="">{t('collection.all')}</option>
              {LANGUAGES.map((option) => (
                <option key={option} value={option}>
                  {t(`collection.languages.${option}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('collection.sort')}</span>
          <span className="field">
            <select
              value={sort}
              onChange={(event) => setSort(event.target.value as CollectionSort)}
            >
              {SORTS.map((option) => (
                <option key={option} value={option}>
                  {t(`collection.sorts.${option}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <div className={styles.filterActions}>
          <button
            className="button ghost"
            type="button"
            onClick={() => setDirection((current) => (current === 'asc' ? 'desc' : 'asc'))}
            title={t('collection.toggleDirection')}
          >
            <span aria-hidden="true">{direction === 'asc' ? '↑' : '↓'}</span>{' '}
            {t(direction === 'asc' ? 'collection.ascending' : 'collection.descending')}
          </button>
          {hasFilters && !invalidFilterError ? (
            <button className="button ghost" type="button" onClick={clearFilters}>
              {t('collection.clear')}
            </button>
          ) : null}
        </div>
      </form>

      {actionError ? <FormAlert tone="error">{messageFor(actionError)}</FormAlert> : null}

      {collection.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(collection.error)}</FormAlert>
          {invalidFilterError ? (
            <button className="button" type="button" onClick={clearFilters}>
              {t('collection.clear')}
            </button>
          ) : (
            <button className="button" type="button" onClick={() => collection.refetch()}>
              {t('common.retry')}
            </button>
          )}
        </div>
      ) : collection.isPending ? (
        <p className={styles.state} role="status">
          {t('common.loading')}
        </p>
      ) : entries.length === 0 ? (
        <div className={`panel panel-inner ${styles.empty}`}>
          <h2 className="auth-subtitle">
            {hasFilters ? t('collection.noMatchesTitle') : t('collection.emptyTitle')}
          </h2>
          <p className="lede">
            {hasFilters ? t('collection.noMatchesText') : t('collection.emptyText')}
          </p>
          {hasFilters ? (
            <button className="button" type="button" onClick={clearFilters}>
              {t('collection.clear')}
            </button>
          ) : (
            <Link className="button primary" to="/explore">
              {t('collection.explore')}
            </Link>
          )}
        </div>
      ) : (
        <>
          <ul className={styles.list}>
            {entries.map((entry) => {
              const name = entry.card_name;
              const isBusy = busy === entry.id;
              const updated = formatDate(entry.updated_at, {
                dateStyle: 'medium',
                timeStyle: 'short',
              });
              return (
                <li key={entry.id} className={styles.row}>
                  <Link className={styles.thumb} to={`/cards/${entry.card_id}`} aria-label={name}>
                    <CardArtwork
                      imageUrl={entry.image_url}
                      size="small"
                      alt=""
                      fallbackLabel={name.slice(0, 1)}
                    />
                  </Link>
                  <div className={styles.info}>
                    <Link className={styles.name} to={`/cards/${entry.card_id}`}>
                      {name}
                    </Link>
                    <span className={styles.meta}>
                      {entry.set_code?.toUpperCase() ?? '—'}
                      {entry.collector_number ? ` · #${entry.collector_number}` : ''}
                      {entry.rarity ? ` · ${t(`rarity.${entry.rarity}`)}` : ''}
                    </span>
                    <span className={styles.badges}>
                      <span className={styles.badge}>
                        {t(`deckPage.finishes.${entry.finish}`)}
                      </span>
                      <span className={styles.badge}>
                        {t(`collection.conditions.${entry.condition}`)}
                      </span>
                      <span className={styles.badge}>
                        {t(`collection.languages.${entry.language}`, {
                          defaultValue: entry.language.toUpperCase(),
                        })}
                      </span>
                    </span>
                    {updated ? (
                      <time className={styles.updated} dateTime={entry.updated_at}>
                        {t('collection.updatedAt', { date: updated })}
                      </time>
                    ) : null}
                  </div>
                  <ManaCost value={entry.mana_cost} className={styles.mana} />
                  <span className={styles.stepper}>
                    <button
                      className={styles.stepButton}
                      type="button"
                      aria-label={t('collection.decrease', { name })}
                      disabled={isBusy || entry.quantity <= 1}
                      onClick={() =>
                        quantityMutation.mutate({ entry, quantity: entry.quantity - 1 })
                      }
                    >
                      −
                    </button>
                    <span className={styles.quantity} aria-live="polite">
                      {entry.quantity}
                    </span>
                    <button
                      className={styles.stepButton}
                      type="button"
                      aria-label={t('collection.increase', { name })}
                      disabled={isBusy || entry.quantity >= MAX_QUANTITY}
                      onClick={() =>
                        quantityMutation.mutate({ entry, quantity: entry.quantity + 1 })
                      }
                    >
                      +
                    </button>
                  </span>
                  <button
                    className={styles.remove}
                    type="button"
                    aria-label={t('collection.removeEntry', { name })}
                    title={t('collection.remove')}
                    disabled={isBusy}
                    onClick={() => deleteMutation.mutate(entry.id)}
                  >
                    ×
                  </button>
                </li>
              );
            })}
          </ul>
          {pageInfo && pageInfo.total_pages > 1 ? (
            <Pagination
              pageInfo={pageInfo}
              onPageChange={setPage}
              disabled={collection.isFetching}
            />
          ) : null}
        </>
      )}
    </section>
  );
}
