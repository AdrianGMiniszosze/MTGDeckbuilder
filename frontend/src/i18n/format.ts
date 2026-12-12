import i18n from './index';

function parseDate(value: string): Date {
  // Date-only values are parsed at local midnight, not UTC midnight.
  return new Date(/^\d{4}-\d{2}-\d{2}$/.test(value) ? `${value}T00:00:00` : value);
}

/** Formats an ISO date or datetime with the active locale; invalid input yields an empty string. */
export function formatDate(value: string | null | undefined, options?: Intl.DateTimeFormatOptions): string {
  if (!value) return '';
  const date = parseDate(value);
  if (Number.isNaN(date.getTime())) return '';
  return new Intl.DateTimeFormat(
    i18n.language,
    options ?? { day: '2-digit', month: 'short', year: 'numeric' },
  ).format(date);
}

/** Human relative time in the active locale ("hace 2 h" / "2 hours ago"). */
export function formatRelativeDate(
  value: string | null | undefined,
  now: Date = new Date(),
): string {
  if (!value) return '';
  const date = parseDate(value);
  if (Number.isNaN(date.getTime())) return '';
  const diffMs = date.getTime() - now.getTime();
  const abs = Math.abs(diffMs);
  const formatter = new Intl.RelativeTimeFormat(i18n.language, { numeric: 'auto' });

  if (abs < 60_000) return formatter.format(Math.round(diffMs / 1_000), 'second');
  if (abs < 3_600_000) return formatter.format(Math.round(diffMs / 60_000), 'minute');
  if (abs < 86_400_000) return formatter.format(Math.round(diffMs / 3_600_000), 'hour');
  if (abs < 2_592_000_000) return formatter.format(Math.round(diffMs / 86_400_000), 'day');
  if (abs < 31_536_000_000) {
    return formatter.format(Math.round(diffMs / 2_592_000_000), 'month');
  }
  return formatter.format(Math.round(diffMs / 31_536_000_000), 'year');
}
