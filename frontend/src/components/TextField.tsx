import { useId, type InputHTMLAttributes, type ReactNode } from 'react';

interface TextFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> {
  label: string;
  hint?: string;
  error?: string;
  id?: string;
  trailing?: ReactNode;
}

/**
 * Labelled input wrapped in the shared `.field` shell. Errors always show an
 * icon and text, never colour alone, and are linked with aria-describedby.
 */
export function TextField({
  label,
  hint,
  error,
  id,
  trailing,
  className,
  ...rest
}: TextFieldProps) {
  const generatedId = useId();
  const fieldId = id ?? generatedId;
  const hintId = hint ? `${fieldId}-hint` : undefined;
  const errorId = error ? `${fieldId}-error` : undefined;
  const describedBy = [hintId, errorId].filter(Boolean).join(' ') || undefined;

  return (
    <div className={['form-field', className].filter(Boolean).join(' ')}>
      <label htmlFor={fieldId}>{label}</label>
      <div className={['field', error ? 'is-invalid' : ''].filter(Boolean).join(' ')}>
        <input
          {...rest}
          id={fieldId}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
        />
        {trailing}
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
