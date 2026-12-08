import type { ReactNode } from 'react';
import styles from './StatusBadge.module.css';

export type StatusTone = 'legal' | 'warning' | 'error' | 'neutral';

const ICONS: Record<StatusTone, string> = {
  legal: '✓',
  warning: '◆',
  error: '⊘',
  neutral: '•',
};

interface StatusBadgeProps {
  tone: StatusTone;
  children: ReactNode;
  className?: string;
}

/**
 * Colour is never the only signal: every badge shows an icon and a text label.
 * The border style also differs per tone (solid, dashed, thick left bar).
 */
export function StatusBadge({ tone, children, className }: StatusBadgeProps) {
  return (
    <span className={[styles.badge, styles[tone], className].filter(Boolean).join(' ')}>
      <span className={styles.icon} aria-hidden="true">
        {ICONS[tone]}
      </span>
      {children}
    </span>
  );
}
