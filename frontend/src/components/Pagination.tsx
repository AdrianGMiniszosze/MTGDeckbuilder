import { useTranslation } from 'react-i18next';
import type { components } from '../api/schema';
import styles from './Pagination.module.css';

type PageInfo = components['schemas']['PageInfo'];

interface PaginationProps {
  pageInfo: PageInfo;
  onPageChange: (page: number) => void;
  disabled?: boolean;
}

/** 0-indexed `PageInfo` from the API, rendered as 1-indexed text for humans. */
export function Pagination({ pageInfo, onPageChange, disabled = false }: PaginationProps) {
  const { t } = useTranslation();
  const total = Math.max(pageInfo.total_pages, 1);

  return (
    <nav className={styles.bar} aria-label={t('common.pagination')}>
      <button
        type="button"
        className="button"
        disabled={disabled || !pageInfo.has_previous_page}
        onClick={() => onPageChange(pageInfo.current_page - 1)}
      >
        <span aria-hidden="true">←</span> {t('common.previous')}
      </button>

      <p className={styles.status} aria-live="polite">
        {t('common.pageOf', { page: pageInfo.current_page + 1, total })}
      </p>

      <button
        type="button"
        className="button"
        disabled={disabled || !pageInfo.has_next_page}
        onClick={() => onPageChange(pageInfo.current_page + 1)}
      >
        {t('common.next')} <span aria-hidden="true">→</span>
      </button>
    </nav>
  );
}
