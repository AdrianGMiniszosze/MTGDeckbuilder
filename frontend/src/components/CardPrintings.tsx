import { useEffect, useId, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { getCardPrintings, type Card, type CardPrinting } from '../api/cards';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { CardArtwork } from './CardArtwork';
import { FormAlert } from './FormAlert';
import { Pagination } from './Pagination';
import styles from './CardPrintings.module.css';

const STRIP_SIZE = 8;
const PICKER_SIZE = 24;

function PrintingThumb({ printing, label }: { printing: CardPrinting; label: string }) {
  return (
    <span className={`${styles.thumb} ${printing.layout === 'split' ? styles.thumbSplit : ''}`}>
      <CardArtwork
        imageUrl={printing.image_url}
        layout={printing.layout}
        size="small"
        alt={label}
        fallbackLabel={printing.set_code?.toUpperCase() ?? '—'}
      />
    </span>
  );
}

function printingLabel(printing: CardPrinting): string {
  const parts = [
    printing.set_name,
    printing.set_code?.toUpperCase(),
    printing.collector_number ? `#${printing.collector_number}` : null,
  ].filter(Boolean);
  return parts.join(' · ');
}

export function CardPrintings({
  card,
  onPrintingSelect,
  navigateOnSelect = true,
}: {
  card: Card;
  onPrintingSelect?: (printing: CardPrinting) => void;
  navigateOnSelect?: boolean;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const navigate = useNavigate();
  const headingId = useId();

  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [announcement, setAnnouncement] = useState('');
  const toggleRef = useRef<HTMLButtonElement>(null);
  const query = useDebouncedValue(search.trim(), 250);
  const identity = card.oracle_id ?? card.id;

  const strip = useQuery({
    queryKey: ['card', identity, 'printings', 'strip'],
    queryFn: () => getCardPrintings(card.id as number, { pageSize: STRIP_SIZE }),
    enabled: card.id != null,
  });

  const picker = useQuery({
    queryKey: ['card', identity, 'printings', 'picker', query, page],
    queryFn: () =>
      getCardPrintings(card.id as number, {
        pageSize: PICKER_SIZE,
        pageNumber: page,
        q: query || undefined,
      }),
    enabled: open && card.id != null,
  });

  useEffect(() => {
    setOpen(false);
    setSearch('');
    setPage(0);
  }, [card.id]);

  useEffect(() => {
    setPage(0);
  }, [query]);

  const total = strip.data?.total_count ?? 0;
  const others = (strip.data?.items ?? []).filter((printing) => printing.id !== card.id);

  const choose = (printing: CardPrinting) => {
    setOpen(false);
    if (printing.id !== card.id) {
      onPrintingSelect?.(printing);
      setAnnouncement(
        t('cardPage.printingChanged', {
          set: printing.set_name ?? '',
          code: printing.set_code?.toUpperCase() ?? '',
          number: printing.collector_number,
        }),
      );
      if (navigateOnSelect) {
        navigate(`/cards/${printing.id}`, { replace: true });
      }
      requestAnimationFrame(() => toggleRef.current?.focus());
    }
  };

  const pickerItems = picker.data?.items ?? [];

  return (
    <section className={styles.section} aria-labelledby={headingId}>
      <header className={styles.head}>
        <h2 className={styles.title} id={headingId}>
          {t('cardPage.printings')}
        </h2>
        {total > 0 ? (
          <span className={styles.count}>{t('cardPage.printingsCount', { count: total })}</span>
        ) : null}
      </header>

      <span className="sr-only" role="status" aria-live="polite">
        {announcement}
      </span>

      <p className={styles.currentLine}>
        <span>
          {[card.set_name, card.set_code?.toUpperCase(), card.collector_number ? `#${card.collector_number}` : null]
            .filter(Boolean)
            .join(' · ')}
        </span>
        <span className={styles.currentBadge}>✓ {t('cardPage.currentPrinting')}</span>
      </p>

      {strip.isPending ? (
        <div className={styles.strip} aria-hidden="true">
          {Array.from({ length: 6 }, (_, index) => (
            <span key={index} className={`${styles.tileSkeleton} ${styles.skeleton}`} />
          ))}
        </div>
      ) : strip.isError ? (
        <FormAlert tone="error">{messageFor(strip.error)}</FormAlert>
      ) : total <= 1 ? (
        <p className={styles.note}>{t('cardPage.onlyPrinting')}</p>
      ) : (
        <ul className={styles.strip} aria-label={t('cardPage.otherPrintings')}>
          {others.map((printing) => (
            <li key={printing.id}>
              <button
                className={styles.tile}
                type="button"
                title={printingLabel(printing)}
                onClick={() => choose(printing)}
              >
                <PrintingThumb printing={printing} label="" />
                <span className={styles.tileCode}>{printing.set_code?.toUpperCase()}</span>
                <span className={styles.tileCollector}>#{printing.collector_number}</span>
              </button>
            </li>
          ))}
        </ul>
      )}

      {total > 1 ? (
        <button
          ref={toggleRef}
          className={`button ${styles.toggle}`}
          type="button"
          aria-expanded={open}
          aria-controls={`${headingId}-picker`}
          onClick={() => setOpen((current) => !current)}
        >
          {open
            ? t('cardPage.hidePrintings')
            : t('cardPage.viewAllPrintings', { count: total })}
        </button>
      ) : null}

      {open ? (
        <div className={styles.picker} id={`${headingId}-picker`}>
          <div className={styles.searchRow}>
            <label className="sr-only" htmlFor={`${headingId}-search`}>
              {t('cardPage.printingSearchLabel')}
            </label>
            <div className={`field ${styles.searchField}`}>
              <span aria-hidden="true">⌕</span>
              <input
                id={`${headingId}-search`}
                type="search"
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder={t('cardPage.printingSearch')}
                autoComplete="off"
                autoCapitalize="none"
                spellCheck={false}
                maxLength={100}
              />
            </div>
            {picker.data ? (
              <span className={styles.pickerCount}>
                {t('cardPage.printingsCount', { count: picker.data.total_count })}
              </span>
            ) : null}
          </div>

          {picker.isPending ? (
            <div className={styles.grid} aria-hidden="true">
              {Array.from({ length: 8 }, (_, index) => (
                <span key={index} className={`${styles.gridSkeleton} ${styles.skeleton}`} />
              ))}
            </div>
          ) : picker.isError ? (
            <FormAlert tone="error">{messageFor(picker.error)}</FormAlert>
          ) : pickerItems.length === 0 ? (
            <p className={styles.note}>{t('cardPage.printingEmpty')}</p>
          ) : (
            <ul className={styles.grid}>
              {pickerItems.map((printing) => {
                const isCurrent = printing.id === card.id;
                return (
                  <li key={printing.id}>
                    <button
                      className={`${styles.gridItem} ${isCurrent ? styles.isCurrent : ''}`}
                      type="button"
                      aria-current={isCurrent ? 'true' : undefined}
                      onClick={() => choose(printing)}
                    >
                      <PrintingThumb printing={printing} label="" />
                      <span className={styles.gridMeta}>
                        <span className={styles.gridSet}>
                          {printing.set_code?.toUpperCase()}
                          {printing.collector_number ? ` · #${printing.collector_number}` : null}
                        </span>
                        <span className={styles.gridName}>{printing.set_name}</span>
                        <span className={styles.gridYear}>
                          {printing.released_at?.slice(0, 4) ?? ''}
                        </span>
                      </span>
                      {isCurrent ? (
                        <span className={styles.gridCurrent}>✓ {t('cardPage.currentPrinting')}</span>
                      ) : null}
                    </button>
                  </li>
                );
              })}
            </ul>
          )}

          {picker.data && picker.data.page_info.total_pages > 1 ? (
            <Pagination
              pageInfo={picker.data.page_info}
              onPageChange={setPage}
              disabled={picker.isFetching}
            />
          ) : null}
        </div>
      ) : null}
    </section>
  );
}
