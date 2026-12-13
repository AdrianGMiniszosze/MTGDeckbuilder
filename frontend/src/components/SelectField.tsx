import { useId, type ReactNode, type SelectHTMLAttributes } from 'react';

interface SelectFieldProps
  extends Omit<SelectHTMLAttributes<HTMLSelectElement>, 'id' | 'children'> {
  label: string;
  hint?: string;
  error?: string;
  id?: string;
  children: ReactNode;
}

/**
 * Labelled select wrapped in the shared `.field` shell. Mirrors `TextField`
 * so forms mix inputs and selects without changing the visual rhythm.
 */
export function SelectField({
  label,
  hint,
  error,
  id,
  className,
  children,
  ...rest
}: SelectFieldProps) {
  const generatedId = useId();
  const fieldId = id ?? generatedId;
  const hintId = hint ? `${fieldId}-hint` : undefined;
  const errorId = error ? `${fieldId}-error` : undefined;
  const describedBy = [hintId, errorId].filter(Boolean).join(' ') || undefined;

  return (
    <div className={['form-field', className].filter(Boolean).join(' ')}>
      <label htmlFor={fieldId}>{label}</label>
      <div className={['field', error ? 'is-invalid' : ''].filter(Boolean).join(' ')}>
        <select
          {...rest}
          id={fieldId}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
        >
          {children}
        </select>
      </div>
      {hint && !error ? (
        <p id={hintId} className="field-hint">
          {hint}
        </p>
      ) : null}
      {error ? (
        <p id={errorId} className="field-error">
          <span aria-hidden="true">⊘ </span>
          {error}
        </p>
      ) : null}
    </div>
  );
}
