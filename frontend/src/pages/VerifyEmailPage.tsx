import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import { resendVerificationRequest, verifyEmailRequest } from '../api/auth';
import { isApiError } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { TextField } from '../components/TextField';
import { useErrorMessage } from '../i18n/useErrorMessage';

type VerifyState = 'idle' | 'verifying' | 'success' | 'error';

interface VerifyLocationState {
  email?: string;
}

/** Retry only when the failure is network, throttling or a server problem. */
function isTransient(error: unknown): boolean {
  if (!isApiError(error)) return true;
  return error.status === 0 || error.status === 429 || error.status >= 500;
}

function readToken(hash: string): string | null {
  const raw = hash.replace(/^#/, '');
  if (!raw) return null;
  return new URLSearchParams(raw).get('token');
}

export function VerifyEmailPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const location = useLocation();
  const navigate = useNavigate();
  const initialEmail = ((location.state ?? null) as VerifyLocationState | null)?.email ?? '';
  const token = readToken(location.hash);

  // Each token is consumed at most once per mount, including StrictMode's
  // double-invoked effects.
  const attemptedRef = useRef<Set<string>>(new Set());
  const [state, setState] = useState<VerifyState>(token ? 'verifying' : 'idle');
  const [activeToken, setActiveToken] = useState<string | null>(token);
  const [error, setError] = useState<unknown>(null);

  const verify = useCallback(
    async (value: string) => {
      setState('verifying');
      setError(null);
      try {
        await verifyEmailRequest(value);
        setState('success');
        // Single-use token: drop the fragment once it has been consumed.
        navigate({ pathname: '/verify-email', hash: '' }, { replace: true });
      } catch (failure) {
        setError(failure);
        setState('error');
      }
    },
    [navigate],
  );

  useEffect(() => {
    if (!token || attemptedRef.current.has(token)) return;
    attemptedRef.current.add(token);
    setActiveToken(token);
    void verify(token);
  }, [token, verify]);

  return (
    <section className="page auth-container">
      <p className="eyebrow">{t('auth.eyebrow')}</p>
      <h1>{t('auth.verifyEmail.title')}</h1>

      {state === 'verifying' ? (
        <div className="panel panel-inner auth-form" role="status" aria-live="polite">
          <p className="auth-status">
            <span className="skeleton auth-status-icon" aria-hidden="true" />
            {t('auth.verifyEmail.verifying')}
          </p>
        </div>
      ) : null}

      {state === 'success' ? (
        <div className="panel panel-inner auth-form">
          <h2 className="auth-subtitle">{t('auth.verifyEmail.successTitle')}</h2>
          <FormAlert tone="success">{t('auth.verifyEmail.successBody')}</FormAlert>
          <Link className="button primary" to="/login">
            {t('auth.verifyEmail.goToLogin')}
          </Link>
        </div>
      ) : null}

      {state === 'error' ? (
        <div className="panel panel-inner auth-form">
          <FormAlert tone="error">
            <strong>{t('auth.verifyEmail.invalidTitle')}</strong>
            {' — '}
            {messageFor(error)}{' '}
            {t('auth.verifyEmail.invalidBody')}
          </FormAlert>
          {activeToken && isTransient(error) ? (
            <button
              type="button"
              className="button"
              onClick={() => {
                if (activeToken) void verify(activeToken);
              }}
            >
              {t('common.retry')}
            </button>
          ) : null}
          <ResendVerificationForm initialEmail={initialEmail} />
          <Link className="auth-links" to="/login">
            {t('auth.verifyEmail.goToLogin')}
          </Link>
        </div>
      ) : null}

      {state === 'idle' ? (
        <>
          <p className="lede">{t('auth.verifyEmail.description')}</p>
          <div className="panel panel-inner auth-form">
            <ResendVerificationForm initialEmail={initialEmail} />
            <Link className="auth-links" to="/login">
              {t('auth.verifyEmail.goToLogin')}
            </Link>
          </div>
        </>
      ) : null}
    </section>
  );
}

function ResendVerificationForm({ initialEmail }: { initialEmail: string }) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [email, setEmail] = useState(initialEmail);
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
      await resendVerificationRequest(email.trim());
      setSent(true);
    } catch (failure) {
      setError(failure);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form className="auth-form" onSubmit={onSubmit}>
      <h2 className="auth-subtitle">{t('auth.verifyEmail.resendTitle')}</h2>
      <p className="lede">{t('auth.verifyEmail.resendBody')}</p>
      {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}
      {sent ? <FormAlert tone="success">{t('auth.verifyEmail.resendSent')}</FormAlert> : null}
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
        {submitting ? t('common.loading') : t('auth.verifyEmail.resendSubmit')}
      </button>
    </form>
  );
}
