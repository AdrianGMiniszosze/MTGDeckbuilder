import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { registerRequest } from '../api/auth';
import { isApiError, validationMessagesByField } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { CountrySelect } from '../components/CountrySelect';
import { PasswordField } from '../components/PasswordField';
import { TextField } from '../components/TextField';
import { useErrorMessage } from '../i18n/useErrorMessage';

const FIELDS = ['name', 'username', 'email', 'country', 'password', 'confirm'] as const;
type FieldName = (typeof FIELDS)[number];

const EMPTY = {
  name: '',
  username: '',
  email: '',
  country: '',
  password: '',
  confirm: '',
} satisfies Record<FieldName, string>;

type FieldErrors = Partial<Record<FieldName, string>>;

/** Server-side field names for the password may differ from the form label. */
const SERVER_FIELD_ALIASES: Record<string, FieldName> = {
  hashed_password: 'password',
};

function utf8Length(value: string): number {
  return new TextEncoder().encode(value).length;
}

export function RegisterPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();

  const [values, setValues] = useState<Record<FieldName, string>>(EMPTY);
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);
  const [createdEmail, setCreatedEmail] = useState<string | null>(null);

  const setValue = (field: FieldName) => (event: { target: { value: string } }) => {
    setValues((current) => ({ ...current, [field]: event.target.value }));
  };

  const validate = (): FieldErrors => {
    const next: FieldErrors = {};
    for (const field of FIELDS) {
      if (!values[field].trim()) next[field] = t('auth.validation.required');
    }
    if (values.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email.trim())) {
      next.email = t('auth.validation.email');
    }
    if (values.password) {
      if (values.password.length < 8) {
        next.password = t('auth.fields.passwordTooShort');
      } else if (utf8Length(values.password) > 72) {
        next.password = t('auth.fields.passwordTooLong');
      }
    }
    if (values.confirm !== values.password) {
      next.confirm = t('auth.fields.passwordMismatch');
    }
    return next;
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submitting) return;

    setError(null);
    const nextErrors = validate();
    setFieldErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    setSubmitting(true);
    try {
      await registerRequest({
        name: values.name.trim(),
        username: values.username.trim(),
        email: values.email.trim(),
        country: values.country.trim(),
        password: values.password,
      });
      setCreatedEmail(values.email.trim());
    } catch (failure) {
      const serverErrors = isApiError(failure) ? validationMessagesByField(failure) : {};
      const mapped: FieldErrors = {};
      for (const [serverField, messages] of Object.entries(serverErrors)) {
        const field =
          SERVER_FIELD_ALIASES[serverField] ??
          ((FIELDS as readonly string[]).includes(serverField)
            ? (serverField as FieldName)
            : undefined);
        if (field && messages.length > 0) mapped[field] = t('auth.validation.invalid');
      }
      setFieldErrors(mapped);
      setError(failure);
    } finally {
      setSubmitting(false);
    }
  };

  if (createdEmail) {
    return (
      <section className="page auth-container">
        <p className="eyebrow">{t('auth.eyebrow')}</p>
        <h1>{t('auth.register.successTitle')}</h1>
        <div className="panel panel-inner auth-form">
          <FormAlert tone="success">
            {t('auth.register.successBody', { email: createdEmail })}
          </FormAlert>
          <Link className="button primary" to="/login" state={{ email: createdEmail }}>
            {t('auth.register.signIn')}
          </Link>
        </div>
      </section>
    );
  }

  return (
    <section className="page auth-container">
      <p className="eyebrow">{t('auth.eyebrow')}</p>
      <h1>{t('auth.register.title')}</h1>
      <p className="lede">{t('auth.register.description')}</p>

      <form className="panel panel-inner auth-form" onSubmit={onSubmit} noValidate>
        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <TextField
          label={t('auth.fields.name')}
          name="name"
          autoComplete="name"
          required
          value={values.name}
          error={fieldErrors.name}
          onChange={setValue('name')}
        />
        <TextField
          label={t('auth.fields.username')}
          name="username"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          required
          value={values.username}
          error={fieldErrors.username}
          onChange={setValue('username')}
        />
        <TextField
          label={t('auth.fields.email')}
          name="email"
          type="email"
          autoComplete="email"
          autoCapitalize="none"
          spellCheck={false}
          required
          value={values.email}
          error={fieldErrors.email}
          onChange={setValue('email')}
        />
        <CountrySelect
          label={t('auth.fields.country')}
          name="country"
          autoComplete="country-name"
          required
          value={values.country}
          error={fieldErrors.country}
          onChange={setValue('country')}
        />
        <PasswordField
          label={t('auth.fields.password')}
          name="password"
          autoComplete="new-password"
          hint={t('auth.fields.passwordHint')}
          required
          value={values.password}
          error={fieldErrors.password}
          onChange={setValue('password')}
        />
        <PasswordField
          label={t('auth.fields.confirmPassword')}
          name="confirm"
          autoComplete="new-password"
          required
          value={values.confirm}
          error={fieldErrors.confirm}
          onChange={setValue('confirm')}
        />

        <button type="submit" className="button primary" disabled={submitting}>
          {submitting ? t('auth.register.submitting') : t('auth.register.submit')}
        </button>
      </form>

      <p className="auth-links">
        {t('auth.register.haveAccount')}{' '}
        <Link to="/login">{t('auth.register.signIn')}</Link>
      </p>
    </section>
  );
}
