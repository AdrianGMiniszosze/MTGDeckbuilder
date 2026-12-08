import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import { isApiError } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { PasswordField } from '../components/PasswordField';
import { TextField } from '../components/TextField';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';

interface LoginLocationState {
  from?: string;
  email?: string;
}

export function LoginPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const navigate = useNavigate();
  const location = useLocation();
  const state = (location.state ?? null) as LoginLocationState | null;
  const { status, signIn } = useSession();
  const redirectTo = state?.from?.startsWith('/') ? state.from : '/account';

  const [identifier, setIdentifier] = useState(state?.email ?? '');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [needsVerification, setNeedsVerification] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (status === 'authenticated') {
      navigate(redirectTo, { replace: true });
    }
  }, [status, navigate, redirectTo]);

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submitting) return;

    setError(null);
    setNeedsVerification(false);
    setSubmitting(true);
    try {
      await signIn({ username: identifier.trim(), password });
      navigate(redirectTo, { replace: true });
    } catch (failure) {
      setError(failure);
      setNeedsVerification(isApiError(failure) && failure.code === 'EMAIL_NOT_VERIFIED');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="page auth-container">
      <p className="eyebrow">{t('auth.eyebrow')}</p>
      <h1>{t('auth.login.title')}</h1>
      <p className="lede">{t('auth.login.description')}</p>

      <form className="panel panel-inner auth-form" onSubmit={onSubmit}>
        {error && !needsVerification ? (
          <FormAlert tone="error">{messageFor(error)}</FormAlert>
        ) : null}

        {needsVerification ? (
          <FormAlert tone="warning">
            <span>{t('auth.login.unverified')} </span>
            <Link
              to="/verify-email"
              state={{ email: identifier.includes('@') ? identifier.trim() : state?.email }}
            >
              {t('auth.login.resendVerification')}
            </Link>
          </FormAlert>
        ) : null}

        <TextField
          label={t('auth.fields.identifier')}
          hint={t('auth.fields.identifierHint')}
          name="identifier"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          required
          value={identifier}
          onChange={(event) => {
            setIdentifier(event.target.value);
          }}
        />

        <PasswordField
          label={t('auth.fields.password')}
          name="password"
          autoComplete="current-password"
          required
          value={password}
          onChange={(event) => {
            setPassword(event.target.value);
          }}
        />

        <button type="submit" className="button primary" disabled={submitting}>
          {submitting ? t('auth.login.submitting') : t('auth.login.submit')}
        </button>
      </form>

      <p className="auth-links">
        <Link to="/reset-password">{t('auth.login.forgotPassword')}</Link>
      </p>
      <p className="auth-links">
        {t('auth.login.noAccount')}{' '}
        <Link to="/register">{t('auth.login.createAccount')}</Link>
      </p>
    </section>
  );
}
