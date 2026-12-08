import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { requestPasswordResetRequest, resetPasswordRequest } from '../api/auth';
import { isApiError } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { PasswordField } from '../components/PasswordField';
import { TextField } from '../components/TextField';
import { useErrorMessage } from '../i18n/useErrorMessage';

function readTokenFromHash(hash: string): string | null {
  const raw = hash.replace(/^#/, '');
  if (!raw) return null;
  return new URLSearchParams(raw).get('token');
}

function utf8Length(value: string): number {
  return new TextEncoder().encode(value).length;
}

export function ResetPasswordPage() {
  const { t } = useTranslation();
  const location = useLocation();
  const [dismissedToken, setDismissedToken] = useState<string | null>(null);
  const [completed, setCompleted] = useState(false);

  const rawToken = readTokenFromHash(location.hash);
  const token = rawToken && rawToken !== dismissedToken ? rawToken : null;

  useEffect(() => {
    // A different link can arrive without leaving the route.
    if (rawToken && rawToken !== dismissedToken) setCompleted(false);
  }, [rawToken, dismissedToken]);

  const dismissToken = () => {
    setDismissedToken(rawToken);
    window.history.replaceState(null, '', '/reset-password');
  };

  return (
    <section className="page auth-container">
      <p className="eyebrow">{t('auth.eyebrow')}</p>
      <h1>{t('auth.resetPassword.title')}</h1>

      {completed ? (
        <div className="panel panel-inner auth-form">
          <h2 className="auth-subtitle">{t('auth.resetPassword.successTitle')}</h2>
          <FormAlert tone="success">{t('auth.resetPassword.successBody')}</FormAlert>
          <Link className="button primary" to="/login">
            {t('auth.verifyEmail.goToLogin')}
          </Link>
        </div>
      ) : token ? (
        <ResetConfirmForm
          key={token}
          token={token}
          onInvalid={dismissToken}
          onComplete={() => {
            setCompleted(true);
            dismissToken();
          }}
        />
      ) : (
        <ResetRequestForm />
      )}

      <p className="auth-links">
        <Link to="/login">{t('auth.verifyEmail.goToLogin')}</Link>
      </p>
    </section>
  );
}

function ResetRequestForm() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [email, setEmail] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [sent, setSent] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submitting || !email.trim()) return;
    setError(null);
    setSent(false);
    setSubmitting(true);
    try {
      await requestPasswordResetRequest(email.trim());
      setSent(true);
    } catch (failure) {
      setError(failure);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form className="panel panel-inner auth-form" onSubmit={onSubmit}>
      <p className="lede">{t('auth.resetPassword.requestDescription')}</p>
      {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}
      {sent ? <FormAlert tone="success">{t('auth.resetPassword.requestSent')}</FormAlert> : null}
      <TextField
        label={t('auth.fields.email')}
        name="email"
        type="email"
        autoComplete="email"
        autoCapitalize="none"
        required
        value={email}
        onChange={(event) => {
          setEmail(event.target.value);
        }}
      />
      <button type="submit" className="button primary" disabled={submitting}>
        {submitting ? t('common.loading') : t('auth.resetPassword.requestSubmit')}
      </button>
    </form>
  );
}

interface ResetConfirmFormProps {
  token: string;
  onInvalid: () => void;
  onComplete: () => void;
}

function ResetConfirmForm({ token, onInvalid, onComplete }: ResetConfirmFormProps) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [fieldErrors, setFieldErrors] = useState<{ password?: string; confirm?: string }>({});
  const [submitting, setSubmitting] = useState(false);

  const tokenRejected = isApiError(error) && error.status === 400;

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submitting) return;

    const next: { password?: string; confirm?: string } = {};
    if (password.length < 8) next.password = t('auth.fields.passwordTooShort');
    else if (utf8Length(password) > 72) next.password = t('auth.fields.passwordTooLong');
    if (confirm !== password) next.confirm = t('auth.fields.passwordMismatch');
    setFieldErrors(next);
    if (Object.keys(next).length > 0) return;

    setError(null);
    setSubmitting(true);
    try {
      await resetPasswordRequest(token, password);
      onComplete();
    } catch (failure) {
      setError(failure);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form className="panel panel-inner auth-form" onSubmit={onSubmit} noValidate>
      <p className="lede">{t('auth.resetPassword.confirmDescription')}</p>
      {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}
      {tokenRejected ? (
        <button type="button" className="button" onClick={onInvalid}>
          {t('auth.resetPassword.requestAnother')}
        </button>
      ) : null}

      <PasswordField
        label={t('auth.fields.newPassword')}
        name="new-password"
        autoComplete="new-password"
        hint={t('auth.fields.passwordHint')}
        required
        value={password}
        error={fieldErrors.password}
        onChange={(event) => {
          setPassword(event.target.value);
        }}
      />
      <PasswordField
        label={t('auth.fields.confirmPassword')}
        name="confirm-password"
        autoComplete="new-password"
        required
        value={confirm}
        error={fieldErrors.confirm}
        onChange={(event) => {
          setConfirm(event.target.value);
        }}
      />
      <button type="submit" className="button primary" disabled={submitting}>
        {submitting ? t('common.loading') : t('auth.resetPassword.confirmSubmit')}
      </button>
    </form>
  );
}
