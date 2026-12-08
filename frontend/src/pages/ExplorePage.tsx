import { useEffect, useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { searchCards, type CardRarity } from '../api/cards';
import { CardArtwork } from '../components/CardArtwork';
import { FormAlert } from '../components/FormAlert';
import { ManaCost } from '../components/ManaCost';
import { Pagination } from '../components/Pagination';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './ExplorePage.module.css';

const PAGE_SIZE = 20;
const RARITIES: CardRarity[] = ['common', 'uncommon', 'rare', 'mythic', 'special', 'bonus'];
const SORTS = ['name', 'cmc', 'rarity', 'type', 'power', 'toughness', 'set'] as const;
type SortBy = (typeof SORTS)[number];

interface Filters {
  name: string;
  keywords: string;
  rarity: string;
  setId: string;
  sortBy: SortBy;
  sortOrder: 'asc' | 'desc';
  page: number;
}

function readFilters(params: URLSearchParams): Filters {
  const sortBy = params.get('sort_by');
  return {
    name: params.get('name') ?? '',
    keywords: params.get('keywords') ?? '',
    rarity: params.get('rarity') ?? '',
    setId: params.get('set_id') ?? params.get('set') ?? '',
    sortBy: SORTS.includes(sortBy as SortBy) ? (sortBy as SortBy) : 'name',
    sortOrder: params.get('sort_order') === 'desc' ? 'desc' : 'asc',
    page: Math.max(0, Number(params.get('pagenumber') ?? 0) || 0),
  };
}

export function ExplorePage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [params, setParams] = useSearchParams();
  const filters = readFilters(params);

  const [name, setName] = useState(filters.name);
  const [keywords, setKeywords] = useState(filters.keywords);
  const [rarity, setRarity] = useState(filters.rarity);
  const [sortBy, setSortBy] = useState<SortBy>(filters.sortBy);
  const [sortOrder, setSortOrder] = useState<'asc' | 'desc'>(filters.sortOrder);

  useEffect(() => {
    setName(filters.name);
    setKeywords(filters.keywords);
    setRarity(filters.rarity);
    setSortBy(filters.sortBy);
    setSortOrder(filters.sortOrder);
  }, [filters.name, filters.keywords, filters.rarity, filters.sortBy, filters.sortOrder]);

  const result = useQuery({
    queryKey: ['explore', params.toString()],
    queryFn: () => {
      const setId = Number(filters.setId);
      return searchCards({
        name: filters.name || undefined,
        keywords: filters.keywords || undefined,
        rarity: (filters.rarity || undefined) as CardRarity | undefined,
        setId: Number.isInteger(setId) && setId > 0 ? setId : undefined,
        sortBy: filters.sortBy,
        sortOrder: filters.sortOrder,
        unique: true,
        pageSize: PAGE_SIZE,
        pageNumber: filters.page,
      });
    },
  });

  const apply = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const next = new URLSearchParams();
    if (name.trim()) next.set('name', name.trim());
    if (keywords.trim()) next.set('keywords', keywords.trim());
    if (rarity) next.set('rarity', rarity);
    if (filters.setId) next.set('set_id', filters.setId);
    if (sortBy !== 'name') next.set('sort_by', sortBy);
    if (sortOrder !== 'asc') next.set('sort_order', sortOrder);
    setParams(next);
  };

  const clear = () => {
    setName('');
    setKeywords('');
    setRarity('');
    setSortBy('name');
    setSortOrder('asc');
    setParams(new URLSearchParams());
  };

  const clearSet = () => {
    const next = new URLSearchParams(params);
    next.delete('set_id');
    setParams(next);
  };

  const changePage = (page: number) => {
    const next = new URLSearchParams(params);
    if (page > 0) next.set('pagenumber', String(page));
    else next.delete('pagenumber');
    setParams(next);
  };

  const hasFilters = Boolean(
    filters.name || filters.keywords || filters.rarity || filters.setId ||
      filters.sortBy !== 'name' || filters.sortOrder !== 'asc',
  );
  const cards = result.data?.cards ?? [];

  return (
    <section className="page">
      <p className="eyebrow">{t('explore.eyebrow')}</p>
      <h1>{t('explore.title')}</h1>
      <p className="lede">{t('explore.description')}</p>

      <form className={`panel panel-inner ${styles.filters}`} onSubmit={apply} role="search">
        <label className="filter-field">
          <span className="filter-label">{t('explore.name')}</span>
          <span className="field">
            <input
              type="search"
              value={name}
              maxLength={200}
              placeholder={t('explore.namePlaceholder')}
              onChange={(event) => setName(event.target.value)}
            />
          </span>
        </label>

        <label className="filter-field">
          <span className="filter-label">{t('explore.keywords')}</span>
          <span className="field">
            <input
              type="search"
              value={keywords}
              maxLength={100}
              placeholder={t('explore.keywordsPlaceholder')}
              onChange={(event) => setKeywords(event.target.value)}
            />
          </span>
        </label>

        <label className="filter-field">
          <span className="filter-label">{t('explore.rarity')}</span>
          <span className="field">
            <select value={rarity} onChange={(event) => setRarity(event.target.value)}>
              <option value="">{t('explore.anyRarity')}</option>
              {RARITIES.map((option) => (
                <option key={option} value={option}>
                  {t(`rarity.${option}`)}
                </option>
              ))}
            </select>
          </span>
        </label>

        <label className="filter-field">
          <span className="filter-label">{t('explore.sort')}</span>
          <span className="field">
            <select value={sortBy} onChange={(event) => setSortBy(event.target.value as SortBy)}>
              {SORTS.map((option) => (
                <option key={option} value={option}>
                  {t(`explore.sort${option.charAt(0).toUpperCase()}${option.slice(1)}`)}
                </option>
              ))}
            </select>
          </span>
        </label>

        <label className="filter-field">
          <span className="filter-label">{t('explore.order')}</span>
          <span className="field">
            <select
              value={sortOrder}
              onChange={(event) => setSortOrder(event.target.value === 'desc' ? 'desc' : 'asc')}
            >
              <option value="asc">{t('explore.ascending')}</option>
              <option value="desc">{t('explore.descending')}</option>
            </select>
          </span>
        </label>

        <div className={styles.actions}>
          <button className="button primary" type="submit">
            {t('explore.apply')}
          </button>
          <button className="button ghost" type="button" onClick={clear}>
            {t('explore.clear')}
          </button>
          {filters.setId ? (
            <button className="chip" type="button" onClick={clearSet}>
              {t('explore.setFilter', { id: filters.setId })} ×
            </button>
          ) : null}
        </div>
      </form>

      {result.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(result.error)}</FormAlert>
          <button className="button" type="button" onClick={() => result.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : result.isPending ? (
        <p className={styles.state} role="status">
          {t('explore.loading')}
        </p>
      ) : cards.length === 0 ? (
        <div className={`panel panel-inner ${styles.empty}`}>
          <h2>{t('explore.emptyTitle')}</h2>
          <p className="lede">{t('explore.emptyText')}</p>
          {hasFilters ? (
            <button className="button" type="button" onClick={clear}>
              {t('explore.clear')}
            </button>
          ) : null}
        </div>
      ) : (
        <>
          <div className={styles.resultsHead}>
            <p className="results-count">
              <strong>{t('explore.results', { total: result.data?.total_count ?? cards.length })}</strong>
            </p>
          </div>
          <ul className="card-grid" role="list">
            {cards.map((card) => {
              const id = card.id;
              if (id == null) return null;
              return (
                <li key={id}>
                  <Link className="card card-open" to={`/cards/${id}`}>
                    <span className="card-media">
                      <CardArtwork
                        imageUrl={card.image_url}
                        layout={card.layout}
                        size="small"
                        alt=""
                        fallbackLabel={card.card_name}
                      />
                    </span>
                    <h2>{card.card_name}</h2>
                    <p className="card-meta">
                      <ManaCost value={card.mana_cost} />
                      <span>{t(`rarity.${card.rarity}`)}</span>
                    </p>
                  </Link>
                </li>
              );
            })}
          </ul>
          {result.data && result.data.page_info.total_pages > 1 ? (
            <Pagination
              pageInfo={result.data.page_info}
              onPageChange={changePage}
              disabled={result.isFetching}
            />
          ) : null}
        </>
      )}
    </section>
  );
}
