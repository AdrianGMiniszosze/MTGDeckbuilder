import { useState } from 'react';
import { useTranslation } from 'react-i18next';

const THEMES = ['obsidian', 'arcane'] as const;
type Theme = (typeof THEMES)[number];

const STORAGE_KEY = 'mtg.theme';
const GLYPHS: Record<Theme, string> = { obsidian: '●', arcane: '◆' };

function readTheme(): Theme {
  if (typeof document !== 'undefined' && document.documentElement.dataset.theme === 'arcane') {
    return 'arcane';
  }
  return 'obsidian';
}

export function ThemeSwitcher() {
  const { t } = useTranslation();
  const [theme, setTheme] = useState<Theme>(readTheme);

  const apply = (next: Theme) => {
    document.documentElement.dataset.theme = next;
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch {
      // Ignore storage failures.
    }
    setTheme(next);
  };

  return (
    <div className="lang-switcher" role="group" aria-label={t('theme.label')}>
      {THEMES.map((option) => (
        <button
          key={option}
          type="button"
          aria-pressed={theme === option}
          aria-label={t(`theme.${option}`)}
          title={t(`theme.${option}`)}
          onClick={() => apply(option)}
        >
          <span aria-hidden="true">{GLYPHS[option]}</span>
        </button>
      ))}
    </div>
  );
}
