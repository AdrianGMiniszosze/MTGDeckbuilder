import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { getDeck, listDeckSummaries, createDeck, type DeckSummary } from '../api/decks';
import { listFormats } from '../api/formats';
import { FormAlert } from '../components/FormAlert';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './DecksPage.module.css';

type StatusFilter = 'all' | 'draft' | 'published';

export function DecksPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const { status, user } = useSession();

  const [filter, setFilter] = useState<StatusFilter>('all');
  const [name, setName] = useState('');
  const [formatId, setFormatId] = useState('');
  const [openDeck, setOpenDeck] = useState<number | null>(null);

  const formats = useQuery({
    queryKey: ['formats'],
    queryFn: listFormats,
    enabled: status === 'authenticated',
  });

  const decks = useQuery({
    queryKey: ['decks', 'summaries', user?.id ?? null, filter],
    queryFn: () => {
      if (user?.id == null) throw new Error('missing user id');
      return listDeckSummaries({
        userId: user.id,
        status: filter === 'all' ? undefined : filter,
        pageSize: 100,
        pageNumber: 0,
      });
    },
    enabled: status === 'authenticated' && user?.id != null,
  });

  useEffect(() => {
    if (!formatId && formats.data?.[0]?.id != null) {
      setFormatId(String(formats.data[0].id));
    }
  }, [formats.data, formatId]);

  const create = useMutation({
    mutationFn: () =>
      createDeck({ deck_name: name.trim(), format: Number(formatId), is_private: true }),
    onSuccess: () => {
      setName('');
      void queryClient.invalidateQueries({ queryKey: ['decks'] });
    },
  });

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!name.trim() || !formatId || create.isPending) return;
    create.mutate();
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
        <p className="eyebrow">{t('decks.eyebrow')}</p>
        <h1>{t('decks.title')}</h1>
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

  const formatName = (id?: number) =>
    formats.data?.find((format) => format.id === id)?.format_name ?? (id != null ? `#${id}` : '—');

  return (
    <section className="page">
      <p className="eyebrow">{t('decks.eyebrow')}</p>
      <h1>{t('decks.title')}</h1>
      <p className="lede">{t('decks.description')}</p>

      <form className={`panel panel-inner ${styles.create}`} onSubmit={onSubmit}>
        <h2 className="auth-subtitle">{t('decks.newDeck')}</h2>
        {create.isError ? <FormAlert tone="error">{messageFor(create.error)}</FormAlert> : null}
        {formats.isError ? <FormAlert tone="error">{t('decks.formatsError')}</FormAlert> : null}
        <div className={styles.createRow}>
          <label className="filter-field">
            <span className="filter-label">{t('decks.name')}</span>
            <span className="field">
              <input
                value={name}
                maxLength={100}
                placeholder={t('decks.namePlaceholder')}
                onChange={(event) => setName(event.target.value)}
                required
              />
            </span>
          </label>
          <label className="filter-field">
            <span className="filter-label">{t('decks.format')}</span>
            <span className="field">
              <select
                value={formatId}
                onChange={(event) => setFormatId(event.target.value)}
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
          <button
            className="button primary"
            type="submit"
            disabled={create.isPending || !name.trim() || !formatId}
          >
            {create.isPending ? t('decks.creating') : t('decks.create')}
          </button>
        </div>
      </form>

      <div className={styles.filterRow}>
        <div className="segmented-control" role="group" aria-label={t('decks.filter')}>
          {(['all', 'draft', 'published'] as const).map((option) => (
            <button
              key={option}
              className="segment-button"
              type="button"
              aria-pressed={filter === option}
              onClick={() => setFilter(option)}
            >
              {t(`decks.${option}`)}
            </button>
          ))}
        </div>
      </div>

      {decks.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(decks.error)}</FormAlert>
          <button className="button" type="button" onClick={() => decks.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : decks.isPending ? (
        <p className={styles.state} role="status">
          {t('decks.loading')}
        </p>
      ) : (decks.data?.decks.length ?? 0) === 0 ? (
        <div className="panel panel-inner">
          <h2 className="auth-subtitle">{t('decks.emptyTitle')}</h2>
          <p className="lede">{t('decks.emptyText')}</p>
        </div>
      ) : (
        <ul className={styles.list}>
          {decks.data?.decks.map((deck) => (
            <DeckCard
              key={deck.id}
              deck={deck}
              formatName={formatName(deck.format)}
              open={openDeck === deck.id}
              onToggle={() => setOpenDeck(openDeck === deck.id ? null : deck.id)}
            />
          ))}
        </ul>
      )}
    </section>
  );
}

function DeckCard({
  deck,
  formatName,
  open,
  onToggle,
}: {
  deck: DeckSummary;
  formatName: string;
  open: boolean;
  onToggle: () => void;
}) {
  const { t } = useTranslation();

  return (
    <li className={`panel panel-inner ${styles.deck}`}>
      {deck.cover_art_crop_url ? (
        <img className={styles.cover} src={deck.cover_art_crop_url} alt="" loading="lazy" />
      ) : (
        <span className={styles.coverFallback} aria-hidden="true">
          {deck.deck_name.slice(0, 1).toUpperCase()}
        </span>
      )}
      <div className={styles.deckBody}>
        <h2>{deck.deck_name}</h2>
        <p className={styles.meta}>
          <StatusBadge tone={deck.status === 'published' ? 'legal' : 'warning'}>
            {t(`decks.${deck.status ?? 'draft'}`)}
          </StatusBadge>
          <span>{formatName}</span>
        </p>
        <p className={styles.counts}>
          {t('decks.main')}: {deck.main_count} · {t('decks.sideboard')}: {deck.sideboard_count}
        </p>
        {deck.last_modification ? (
          <p className={styles.updated}>
            {t('decks.updated', { date: formatDate(deck.last_modification) })}
          </p>
        ) : null}
        <button className="button ghost" type="button" aria-expanded={open} onClick={onToggle}>
          {open ? t('decks.hideContents') : t('decks.showContents')}
        </button>
        <DeckContents deckId={deck.id} open={open} />
      </div>
    </li>
  );
}

function DeckContents({ deckId, open }: { deckId: number; open: boolean }) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const query = useQuery({
    queryKey: ['deck', deckId],
    queryFn: () => getDeck(deckId),
    enabled: open,
  });

  if (!open) return null;
  if (query.isPending) {
    return (
      <p className="lede" role="status">
        {t('common.loading')}
      </p>
    );
  }
  if (query.isError) {
    return <FormAlert tone="error">{messageFor(query.error)}</FormAlert>;
  }

  const boards = [
    { key: 'main_board', label: t('decks.main') },
    { key: 'side_board', label: t('decks.sideboard') },
    { key: 'maybe_board', label: t('decks.maybeboard') },
  ] as const;
  const rows = boards.flatMap((board) =>
    (query.data[board.key] ?? []).map((entry) => ({ ...entry, section: board.label })),
  );

  if (rows.length === 0) {
    return <p className="lede">{t('decks.noCards')}</p>;
  }

  return (
    <ul className={styles.contents}>
      {rows.map((entry, index) => (
        <li key={`${entry.section}-${entry.card_id}-${index}`}>
          <span>{entry.section}</span>
          <span>
            {entry.quantity}× {entry.card_name ?? `#${entry.card_id}`}
          </span>
          {entry.set_code ? <span>{entry.set_code.toUpperCase()}</span> : null}
        </li>
      ))}
    </ul>
  );
}
