import i18n from './index';

/** Formats an ISO date or datetime with the active locale; invalid input yields an empty string. */
export function formatDate(value: string | null | undefined, options?: Intl.DateTimeFormatOptions): string {
  if (!value) return '';
  // Date-only values are parsed at local midnight, not UTC midnight.
  const date = new Date(/^\d{4}-\d{2}-\d{2}$/.test(value) ? `${value}T00:00:00` : value);
  if (Number.isNaN(date.getTime())) return '';
  return new Intl.DateTimeFormat(
    i18n.language,
    options ?? { day: '2-digit', month: 'short', year: 'numeric' },
  ).format(date);
}
