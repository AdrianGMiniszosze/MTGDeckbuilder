import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import i18n from './index';
import { formatDate, formatNumber } from './format';

describe('format helpers', () => {
  beforeEach(async () => {
    await i18n.changeLanguage('es');
  });

  afterEach(async () => {
    await i18n.changeLanguage('es');
  });

  it('formats numbers with the active locale', async () => {
    expect(formatNumber(1234.56)).toBe(new Intl.NumberFormat('es').format(1234.56));

    await i18n.changeLanguage('en');
    expect(formatNumber(1234.56)).toBe(new Intl.NumberFormat('en').format(1234.56));
  });

  it('formats a fixed date in UTC without depending on the machine timezone', async () => {
    const value = '2026-12-08T12:00:00Z';
    const options: Intl.DateTimeFormatOptions = {
      timeZone: 'UTC',
      day: '2-digit',
      month: 'short',
      year: 'numeric',
    };

    expect(formatDate(value, options)).toBe(new Intl.DateTimeFormat('es', options).format(new Date(value)));

    await i18n.changeLanguage('en');
    expect(formatDate(value, options)).toBe(new Intl.DateTimeFormat('en', options).format(new Date(value)));
  });

  it('returns an empty string for missing or invalid dates', () => {
    expect(formatDate(null)).toBe('');
    expect(formatDate(undefined)).toBe('');
    expect(formatDate('')).toBe('');
    expect(formatDate('not-a-date')).toBe('');
  });
});
