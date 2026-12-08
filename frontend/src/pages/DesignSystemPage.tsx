import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ManaCost } from '../components/ManaCost';
import { Pagination } from '../components/Pagination';
import { StatusBadge } from '../components/StatusBadge';
import { SYMBOL_TOKENS } from '../mana/symbols';
import type { components } from '../api/schema';
import styles from './DesignSystemPage.module.css';

const DEMO_PAGE_INFO: components['schemas']['PageInfo'] = {
  current_page: 1,
  page_size: 20,
  total_pages: 8,
  has_next_page: true,
  has_previous_page: true,
};

const TOKENS = [
  { name: '--bg', label: 'design.tokens.bg', color: 'var(--bg)' },
  { name: '--panel', label: 'design.tokens.panel', color: 'var(--panel)' },
  { name: '--field-bg', label: 'design.tokens.field', color: 'var(--field-bg)' },
  { name: '--line', label: 'design.tokens.line', color: 'var(--line)' },
  { name: '--text', label: 'design.tokens.text', color: 'var(--text)' },
  { name: '--muted', label: 'design.tokens.muted', color: 'var(--muted)' },
  { name: '--cyan', label: 'design.tokens.cyan', color: 'var(--cyan)' },
  { name: '--amber', label: 'design.tokens.amber', color: 'var(--amber)' },
  { name: '--crimson', label: 'design.tokens.crimson', color: 'var(--crimson)' },
] as const;

export function DesignSystemPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(DEMO_PAGE_INFO.current_page);

  const pageInfo: components['schemas']['PageInfo'] = {
    ...DEMO_PAGE_INFO,
    current_page: page,
    has_previous_page: page > 0,
    has_next_page: page < DEMO_PAGE_INFO.total_pages - 1,
  };

  return (
    <section className="page">
      <p className="eyebrow">{t('design.eyebrow')}</p>
      <h1>{t('design.title')}</h1>
      <p className="lede">{t('design.description')}</p>

      <div className={styles.grid}>
        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.tokens')}</h2>
          <div className={styles.swatches}>
            {TOKENS.map((token) => (
              <div key={token.name} className={styles.swatch}>
                <div className={styles.swatchColor} style={{ background: token.color }} />
                <div className={styles.swatchMeta}>
                  <span>{t(token.label)}</span>
                  <code>{token.name}</code>
                </div>
              </div>
            ))}
          </div>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.typography')}</h2>
          <h1>{t('design.sample.cardName')}</h1>
          <p className="lede">{t('design.sample.cardType')} · {t('design.sample.oracle')}</p>
          <p className="code-tag">{'{2}{W}{U} · EN · 123/456 · M'}</p>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.actions')}</h2>
          <div className={styles.row}>
            <button type="button" className="button primary">
              {t('common.save')}
            </button>
            <button type="button" className="button">
              {t('common.retry')}
            </button>
            <button type="button" className="button ghost">
              {t('common.cancel')}
            </button>
            <button type="button" className="button danger">
              {t('common.close')}
            </button>
            <button type="button" className="button" disabled>
              {t('common.loading')}
            </button>
          </div>
          <div className={styles.row}>
            <button type="button" className="chip" aria-pressed="true">
              <ManaCost value="{W}" />
              <span>W</span>
            </button>
            <button type="button" className="chip" aria-pressed="false">
              <ManaCost value="{U}" />
              <span>U</span>
            </button>
          </div>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.fields')}</h2>
          <div className={styles.row}>
            <label className="field" style={{ flex: '1 1 220px' }}>
              <span className="sr-only">{t('common.search')}</span>
              <input type="search" placeholder={t('common.search')} />
              <kbd>/</kbd>
            </label>
            <button type="button" className="button primary">
              {t('common.search')}
            </button>
          </div>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.alerts')}</h2>
          <div className={styles.stack}>
            <div className="alert-box error">
              <span aria-hidden="true">⊘</span>
              <span>{t('design.sample.error')}</span>
            </div>
            <div className="alert-box warning">
              <span aria-hidden="true">◆</span>
              <span>{t('design.sample.warning')}</span>
            </div>
            <div className="alert-box success">
              <span aria-hidden="true">✓</span>
              <span>{t('design.sample.success')}</span>
            </div>
          </div>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.legalities')}</h2>
          <ul className="legality-list">
            <li className="legality legal">
              <span>Standard</span>
              <span className="legality-status">
                <span aria-hidden="true">✓</span> {t('legality.legal')}
              </span>
            </li>
            <li className="legality not_legal">
              <span>Modern</span>
              <span className="legality-status">
                <span aria-hidden="true">–</span> {t('legality.not_legal')}
              </span>
            </li>
            <li className="legality banned">
              <span>Legacy</span>
              <span className="legality-status">
                <span aria-hidden="true">⊘</span> {t('legality.banned')}
              </span>
            </li>
            <li className="legality restricted">
              <span>Vintage</span>
              <span className="legality-status">
                <span aria-hidden="true">!</span> {t('legality.restricted')}
              </span>
            </li>
          </ul>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.badges')}</h2>
          <div className={styles.row}>
            <StatusBadge tone="legal">{t('status.legal')}</StatusBadge>
            <StatusBadge tone="warning">{t('status.warning')}</StatusBadge>
            <StatusBadge tone="error">{t('status.error')}</StatusBadge>
            <StatusBadge tone="neutral">{t('status.neutral')}</StatusBadge>
          </div>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.mana')}</h2>
          <div className={styles.stack}>
            <ManaCost value="{2}{W}{U}" />
            <ManaCost value="{X}{R}{R}" />
            <ManaCost value="{6}" />
            <ManaCost value="{10}" />
            <ManaCost value="{3}{C}" />
            <ManaCost value="{R/W}" />
            <ManaCost value="{2/W}{2/W}{2/W}" />
            <ManaCost value="{1}{B/P}{B/P}" />
            <ManaCost value="{G}{U}{S}" />
            <ManaCost value="{W/U/P}" />
          </div>
          <p className={styles.catalogueTitle}>
            {t('design.symbolCatalogue', { count: SYMBOL_TOKENS.length })}
          </p>
          <ul className={styles.symbolGrid}>
            {SYMBOL_TOKENS.map((token) => (
              <li key={token}>
                <ManaCost value={`{${token}}`} />
                <code>{token}</code>
              </li>
            ))}
          </ul>
        </section>

        <section className="panel panel-inner">
          <h2 className={styles.sectionTitle}>{t('design.sections.pagination')}</h2>
          <Pagination pageInfo={pageInfo} onPageChange={setPage} />
        </section>
      </div>
    </section>
  );
}
