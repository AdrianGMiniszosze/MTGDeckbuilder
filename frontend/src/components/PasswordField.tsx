import { useState, type InputHTMLAttributes } from 'react';
import { useTranslation } from 'react-i18next';
import { TextField } from './TextField';

type PasswordFieldProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'id' | 'type'> & {
  label: string;
  hint?: string;
  error?: string;
  id?: string;
};

/** Password input with an explicit show/hide control that works by keyboard. */
export function PasswordField(props: PasswordFieldProps) {
  const { t } = useTranslation();
  const [visible, setVisible] = useState(false);

  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      autoComplete={props.autoComplete ?? 'current-password'}
      trailing={
        <button
          type="button"
          className="field-toggle"
          aria-pressed={visible}
          aria-label={t(visible ? 'auth.fields.hidePassword' : 'auth.fields.showPassword')}
          onClick={() => {
            setVisible((current) => !current);
          }}
        >
          <span aria-hidden="true">{visible ? '◉' : '◎'}</span>
          <span className="field-toggle-label">
            {t(visible ? 'auth.fields.hide' : 'auth.fields.show')}
          </span>
        </button>
      }
    />
  );
}
