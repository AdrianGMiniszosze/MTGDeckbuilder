import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import en from './locales/en.json';
import es from './locales/es.json';

export const SUPPORTED_LANGUAGES = ['es', 'en'] as const;
export type Language = (typeof SUPPORTED_LANGUAGES)[number];

const STORAGE_KEY = 'mtg.lang';

export function isLanguage(value: unknown): value is Language {
  return typeof value === 'string' && (SUPPORTED_LANGUAGES as readonly string[]).includes(value);
}

function detectLanguage(): Language {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (isLanguage(stored)) return stored;
  } catch {
    // Storage can be unavailable in private modes; fall back to the browser.
  }
  if (typeof navigator !== 'undefined') {
    const short = navigator.language.slice(0, 2).toLowerCase();
    if (isLanguage(short)) return short;
  }
  return 'es';
}

function syncDocument(language: string) {
  if (typeof document !== 'undefined') {
    document.documentElement.lang = language;
  }
  try {
    localStorage.setItem(STORAGE_KEY, language);
  } catch {
    // Ignore storage failures.
  }
}

void i18n.use(initReactI18next).init({
  resources: {
    es: { translation: es },
    en: { translation: en },
  },
  lng: detectLanguage(),
  fallbackLng: 'en',
  supportedLngs: [...SUPPORTED_LANGUAGES],
  interpolation: { escapeValue: false },
  returnNull: false,
});

syncDocument(i18n.language);
i18n.on('languageChanged', syncDocument);

/** Maps a backend error code to a translated message key, with a safe fallback. */
export function errorMessageKey(code: string | null | undefined): string {
  if (code && i18n.exists(`errors.${code}`)) return `errors.${code}`;
  return 'errors.UNKNOWN';
}

/** Maps a deck validation issue code to a translated message key. */
export function issueMessageKey(code: string | null | undefined): string {
  if (code && i18n.exists(`issues.${code}`)) return `issues.${code}`;
  return 'issues.LEGALITY_UNKNOWN';
}

export default i18n;
