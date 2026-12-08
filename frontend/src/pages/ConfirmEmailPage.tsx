import { useCallback, useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import { confirmEmailChangeRequest } from '../api/auth';
import { isApiError } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';

type ConfirmState = 'idle' | 'confirming' | 'success' | 'error';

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

/**
 * Public landing for the double opt-in email change. The token is single-use and
 * the backend revokes every refresh session, so the local session ends here too.
 */
export function ConfirmEmailPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const location = useLocation();
  const navigate = useNavigate();
  const { endLocalSession } = useSession();
  const token = readToken(location.hash);

  // Each token is consumed at most once per mount, including StrictMode's
  // double-invoked effects.
  const attemptedRef = useRef<Set<string>>(new Set());
  const [state, setState] = useState<ConfirmState>(token ? 'confirming' : 'idle');
  const [activeToken, setActiveToken] = useState<string | null>(token);
  const [error, setError] = useState<unknown>(null);

  const confirm = useCallback(
    async (value: string) => {
      setState('confirming');
      setError(null);
      try {
        await confirmEmailChangeRequest(value);
        setState('success');
        // Single-use token: drop the fragment once it has been consumed.
        navigate({ pathname: '/confirm-email', hash: '' }, { replace: true });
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
    void confirm(token);
  }, [token, confirm]);

  useEffect(() => {
    if (state === 'success') endLocalSession();
  }, [state, endLocalSession]);

  return (
    <section className="page auth-container">
      <p className="eyebrow">{t('auth.eyebrow')}</p>
      <h1>{t('auth.confirmEmail.title')}</h1>

      {state === 'confirming' ? (
        <div className="panel panel-inner auth-form" role="status" aria-live="polite">
          <p className="auth-status">
            <span className="skeleton auth-status-icon" aria-hidden="true" />
            {t('auth.confirmEmail.confirming')}
          </p>
        </div>
      ) : null}

      {state === 'success' ? (
        <div className="panel panel-inner auth-form">
          <h2 className="auth-subtitle">{t('auth.confirmEmail.successTitle')}</h2>
          <FormAlert tone="success">{t('auth.confirmEmail.successBody')}</FormAlert>
          <Link className="button primary" to="/login">
            {t('auth.confirmEmail.goToLogin')}
          </Link>
        </div>
      ) : null}

      {state === 'error' ? (
        <div className="panel panel-inner auth-form">
          <FormAlert tone="error">
            <strong>{t('auth.confirmEmail.invalidTitle')}</strong>
            {' — '}
            {messageFor(error)}{' '}
            {t('auth.confirmEmail.invalidBody')}
          </FormAlert>
          {activeToken && isTransient(error) ? (
            <button
              type="button"
              className="button"
              onClick={() => {
                if (activeToken) void confirm(activeToken);
              }}
            >
              {t('common.retry')}
            </button>
          ) : null}
          <Link className="button" to="/account">
            {t('auth.confirmEmail.goToAccount')}
          </Link>
        </div>
      ) : null}

      {state === 'idle' ? (
        <>
          <p className="lede">{t('auth.confirmEmail.description')}</p>
          <div className="panel panel-inner auth-form">
            <FormAlert tone="warning">{t('auth.confirmEmail.missingToken')}</FormAlert>
            <Link className="button primary" to="/login">
              {t('auth.confirmEmail.goToLogin')}
            </Link>
          </div>
        </>
      ) : null}
    </section>
  );
}
