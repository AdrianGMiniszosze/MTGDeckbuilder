import type { ReactNode } from 'react';

const ICONS = {
  error: '⊘',
  warning: '◆',
  success: '✓',
} as const;

interface FormAlertProps {
  tone: keyof typeof ICONS;
  children: ReactNode;
}

/** Inline callout: icon + border style + text, so tone never relies on colour. */
export function FormAlert({ tone, children }: FormAlertProps) {
  return (
    <div className={`alert-box ${tone}`} role={tone === 'error' ? 'alert' : 'status'}>
      <span aria-hidden="true">{ICONS[tone]}</span>
      <span>{children}</span>
    </div>
  );
}
