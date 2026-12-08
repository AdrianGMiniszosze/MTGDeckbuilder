import i18n from './index';

/** Formats a number with the active locale (thousands separators, grouping). */
export function formatNumber(value: number): string {
  return new Intl.NumberFormat(i18n.language).format(value);
}

/** Formats an ISO date with the active locale; returns an empty string for invalid input. */
export function formatDate(value: string | null | undefined, options?: Intl.DateTimeFormatOptions): string {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  return new Intl.DateTimeFormat(
    i18n.language,
    options ?? { day: '2-digit', month: 'short', year: 'numeric' },
  ).format(date);
}
