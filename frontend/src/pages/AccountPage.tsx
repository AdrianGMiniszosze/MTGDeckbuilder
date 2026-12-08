import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import {
  changePasswordRequest,
  requestEmailChangeRequest,
  resendVerificationRequest,
  updateProfileRequest,
  type User,
} from '../api/auth';
import { isApiError, validationMessagesByField } from '../api/errors';
import { FormAlert } from '../components/FormAlert';
import { LanguageSwitcher } from '../components/LanguageSwitcher';
import { PasswordField } from '../components/PasswordField';
import { StatusBadge } from '../components/StatusBadge';
import { TextField } from '../components/TextField';
import { ThemeSwitcher } from '../components/ThemeSwitcher';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';

const PROFILE_FIELDS = ['name', 'username', 'country'] as const;
type ProfileField = (typeof PROFILE_FIELDS)[number];
type ProfileValues = Record<ProfileField, string>;
type ProfileErrors = Partial<Record<ProfileField, string>>;

const PASSWORD_FIELDS = ['current', 'next', 'confirm'] as const;
type PasswordFieldName = (typeof PASSWORD_FIELDS)[number];
type PasswordValues = Record<PasswordFieldName, string>;
type PasswordErrors = Partial<Record<PasswordFieldName, string>>;

const EMAIL_FIELDS = ['newEmail', 'password'] as const;
type EmailFieldName = (typeof EMAIL_FIELDS)[number];
type EmailValues = Record<EmailFieldName, string>;
type EmailErrors = Partial<Record<EmailFieldName, string>>;

const PASSWORD_FIELD_ALIASES: Record<string, PasswordFieldName> = {
  current_password: 'current',
  new_password: 'next',
};

const EMAIL_FIELD_ALIASES: Record<string, EmailFieldName> = {
  new_email: 'newEmail',
  current_password: 'password',
};

function utf8Length(value: string): number {
  return new TextEncoder().encode(value).length;
}

function isEmail(value: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function profileValuesFromUser(user: User): ProfileValues {
  return {
    name: user.name,
    username: user.username,
    country: user.country,
  };
}

/** Maps 400 validation errors onto the local field names. */
function mapServerFieldErrors<T extends string>(
  error: unknown,
  aliases: Record<string, T>,
  allowed: readonly T[],
  message: string,
): Partial<Record<T, string>> {
  if (!isApiError(error)) return {};
  const serverErrors = validationMessagesByField(error);
  const mapped: Partial<Record<T, string>> = {};
  for (const key of Object.keys(serverErrors)) {
    const field =
      aliases[key] ?? ((allowed as readonly string[]).includes(key) ? (key as T) : undefined);
    if (field) mapped[field] = message;
  }
  return mapped;
}

const EMPTY_PASSWORD: PasswordValues = { current: '', next: '', confirm: '' };
const EMPTY_EMAIL: EmailValues = { newEmail: '', password: '' };

export function AccountPage() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const navigate = useNavigate();
  const { status, user, setUser, signOut, endLocalSession } = useSession();

  const [values, setValues] = useState<ProfileValues>(() =>
    user ? profileValuesFromUser(user) : { name: '', username: '', country: '' },
  );
  const [fieldErrors, setFieldErrors] = useState<ProfileErrors>({});
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);
  const [saved, setSaved] = useState(false);

  const [passwordValues, setPasswordValues] = useState<PasswordValues>(EMPTY_PASSWORD);
  const [passwordErrors, setPasswordErrors] = useState<PasswordErrors>({});
  const [passwordError, setPasswordError] = useState<unknown>(null);
  const [passwordSubmitting, setPasswordSubmitting] = useState(false);
  const [passwordChanged, setPasswordChanged] = useState(false);

  const [emailValues, setEmailValues] = useState<EmailValues>(EMPTY_EMAIL);
  const [emailErrors, setEmailErrors] = useState<EmailErrors>({});
  const [emailError, setEmailError] = useState<unknown>(null);
  const [emailSubmitting, setEmailSubmitting] = useState(false);
  const [emailSentTo, setEmailSentTo] = useState<string | null>(null);
  const [openCredential, setOpenCredential] = useState<'password' | 'email' | null>(null);

  const [resent, setResent] = useState(false);
  const [resendError, setResendError] = useState<unknown>(null);
  const [resending, setResending] = useState(false);

  useEffect(() => {
    if (status === 'anonymous' && !passwordChanged) {
      navigate('/login', { replace: true, state: { from: '/account' } });
    }
  }, [status, navigate, passwordChanged]);

  useEffect(() => {
    if (user) setValues(profileValuesFromUser(user));
  }, [user]);

  useEffect(() => {
    if (!openCredential) return;
    const form = document.getElementById(
      openCredential === 'password' ? 'account-password-form' : 'account-email-form',
    );
    if (!form) return;
    const header = document.querySelector('header');
    const offset = (header?.getBoundingClientRect().height ?? 0) + 16;
    const target = form.closest('.account-credential') ?? form;
    const top = target.getBoundingClientRect().top + window.scrollY - offset;
    window.scrollTo({ top, behavior: 'auto' });
    const input = form.querySelector('input');
    (input as HTMLInputElement | null)?.focus({ preventScroll: true });
  }, [openCredential]);

  if (passwordChanged) {
    return (
      <section className="page auth-container">
        <p className="eyebrow">{t('auth.eyebrow')}</p>
        <h1>{t('auth.account.passwordChangedTitle')}</h1>
        <div className="panel panel-inner auth-form">
          <FormAlert tone="success">{t('auth.account.passwordChangedBody')}</FormAlert>
          <Link className="button primary" to="/login">
            {t('auth.verifyEmail.goToLogin')}
          </Link>
        </div>
      </section>
    );
  }

  if (status !== 'authenticated' || !user) {
    return (
      <section className="page auth-container">
        <p className="lede" role="status">
          {t('session.loading')}
        </p>
      </section>
    );
  }

  const setValue = (field: ProfileField) => (event: { target: { value: string } }) => {
    setSaved(false);
    setFieldErrors((current) => {
      const next = { ...current };
      delete next[field];
      return next;
    });
    setValues((current) => ({ ...current, [field]: event.target.value }));
  };

  const setPasswordValue =
    (field: PasswordFieldName) => (event: { target: { value: string } }) => {
      setPasswordChanged(false);
      setPasswordError(null);
      setPasswordErrors((current) => {
        const next = { ...current };
        delete next[field];
        return next;
      });
      setPasswordValues((current) => ({ ...current, [field]: event.target.value }));
    };

  const setEmailValue = (field: EmailFieldName) => (event: { target: { value: string } }) => {
    setEmailSentTo(null);
    setEmailError(null);
    setEmailErrors({});
    setEmailValues((current) => ({ ...current, [field]: event.target.value }));
  };

  const onProfileSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submitting) return;

    setError(null);
    setSaved(false);
    const nextErrors: ProfileErrors = {};
    for (const field of PROFILE_FIELDS) {
      if (!values[field].trim()) nextErrors[field] = t('auth.validation.required');
    }
    setFieldErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    if (user.id === undefined) {
      setError(new Error('MISSING_USER_ID'));
      return;
    }

    // The DTO requires the email, but it can only change through /auth/email.
    const body: User = {
      name: values.name.trim(),
      username: values.username.trim(),
      email: user.email,
      country: values.country.trim(),
    };

    setSubmitting(true);
    try {
      const updated = await updateProfileRequest(user.id, body);
      setUser(updated);
      setValues(profileValuesFromUser(updated));
      setSaved(true);
    } catch (failure) {
      setFieldErrors(
        mapServerFieldErrors(
          failure,
          {},
          PROFILE_FIELDS,
          t('auth.validation.invalid'),
        ) as ProfileErrors,
      );
      setError(failure);
    } finally {
      setSubmitting(false);
    }
  };

  const onPasswordSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (passwordSubmitting) return;

    setPasswordError(null);
    const nextErrors: PasswordErrors = {};
    if (!passwordValues.current) {
      nextErrors.current = t('auth.validation.required');
    }
    if (passwordValues.next.length < 8) {
      nextErrors.next = t('auth.fields.passwordTooShort');
    } else if (utf8Length(passwordValues.next) > 72) {
      nextErrors.next = t('auth.fields.passwordTooLong');
    }
    if (passwordValues.confirm !== passwordValues.next) {
      nextErrors.confirm = t('auth.fields.passwordMismatch');
    }
    setPasswordErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    setPasswordSubmitting(true);
    try {
      await changePasswordRequest(passwordValues.current, passwordValues.next);
      // The API revoked every refresh token and cleared the cookie.
      setPasswordValues(EMPTY_PASSWORD);
      setPasswordChanged(true);
      endLocalSession();
    } catch (failure) {
      if (isApiError(failure) && failure.code === 'INVALID_CURRENT_PASSWORD') {
        setPasswordErrors({ current: t('auth.account.currentPasswordInvalid') });
      } else {
        setPasswordErrors(
          mapServerFieldErrors(
            failure,
            PASSWORD_FIELD_ALIASES,
            PASSWORD_FIELDS,
            t('auth.validation.invalid'),
          ) as PasswordErrors,
        );
      }
      setPasswordError(failure);
    } finally {
      setPasswordSubmitting(false);
    }
  };

  const onEmailSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (emailSubmitting) return;

    setEmailError(null);
    const nextErrors: EmailErrors = {};
    const newEmail = emailValues.newEmail.trim();
    if (!newEmail) {
      nextErrors.newEmail = t('auth.validation.required');
    } else if (!isEmail(newEmail)) {
      nextErrors.newEmail = t('auth.validation.email');
    } else if (newEmail.toLowerCase() === user.email.toLowerCase()) {
      nextErrors.newEmail = t('auth.account.emailSameAsCurrent');
    }
    if (!emailValues.password) {
      nextErrors.password = t('auth.validation.required');
    }
    setEmailErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    setEmailSubmitting(true);
    try {
      await requestEmailChangeRequest(emailValues.password, newEmail);
      // 202 only starts the double opt-in: user.email stays the current address.
      setEmailValues(EMPTY_EMAIL);
      setEmailErrors({});
      setEmailSentTo(newEmail);
    } catch (failure) {
      if (isApiError(failure) && failure.code === 'INVALID_CURRENT_PASSWORD') {
        setEmailErrors({ password: t('auth.account.currentPasswordInvalid') });
      } else {
        setEmailErrors(
          mapServerFieldErrors(
            failure,
            EMAIL_FIELD_ALIASES,
            EMAIL_FIELDS,
            t('auth.validation.invalid'),
          ) as EmailErrors,
        );
      }
      setEmailError(failure);
    } finally {
      setEmailSubmitting(false);
    }
  };

  const onResend = async () => {
    if (resending || !user.email) return;
    setResending(true);
    setResendError(null);
    setResent(false);
    try {
      await resendVerificationRequest(user.email);
      setResent(true);
    } catch (failure) {
      setResendError(failure);
    } finally {
      setResending(false);
    }
  };

  const onSignOut = async () => {
    await signOut();
    navigate('/', { replace: true });
  };

  const focusEmailForm = () => {
    setOpenCredential('email');
  };

  return (
    <section className="page account-page">
      <p className="eyebrow">{t('auth.eyebrow')}</p>
      <h1>{t('auth.account.title')}</h1>
      <p className="lede">{t('auth.account.description')}</p>

      <div className="account-identity">
        <span className="avatar" aria-hidden="true">
          {user.username.slice(0, 2).toUpperCase()}
        </span>
        <div>
          <p className="account-name">{user.name}</p>
          <p className="account-handle">@{user.username}</p>
        </div>
        {user.email_verified ? (
          <StatusBadge tone="legal">{t('auth.account.verified')}</StatusBadge>
        ) : (
          <StatusBadge tone="warning">{t('auth.account.unverified')}</StatusBadge>
        )}
      </div>

      {!user.email_verified ? (
        <div className="panel panel-inner account-block">
          <FormAlert tone="warning">
            {t('auth.account.unverifiedHelp')}
            {resent ? ` ${t('auth.account.resendSent')}` : ''}
          </FormAlert>
          {resendError ? <FormAlert tone="error">{messageFor(resendError)}</FormAlert> : null}
          <button type="button" className="button" onClick={() => void onResend()} disabled={resending}>
            {resending ? t('common.loading') : t('auth.account.resend')}
          </button>
        </div>
      ) : null}

      <form className="panel panel-inner auth-form account-block" onSubmit={onProfileSubmit}>
        <h2 className="auth-subtitle">{t('auth.account.profileTitle')}</h2>
        <p className="lede">{t('auth.account.profileHelp')}</p>

        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}
        {saved ? <FormAlert tone="success">{t('auth.account.saved')}</FormAlert> : null}

        <div className="account-grid">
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
            label={t('auth.fields.country')}
            name="country"
            autoComplete="country-name"
            required
            value={values.country}
            error={fieldErrors.country}
            onChange={setValue('country')}
          />
          <div className="form-field">
            <span className="account-email-label">{t('auth.fields.email')}</span>
            <div className="account-email-box">
              <span className="account-email-value">{user.email}</span>
              <button
                className="account-email-change"
                type="button"
                aria-controls="account-email-form"
                onClick={focusEmailForm}
              >
                {t('auth.account.changeEmail')}
              </button>
            </div>
          </div>
        </div>

        <div className="account-actions">
          <button type="submit" className="button primary" disabled={submitting}>
            {submitting ? t('auth.account.saving') : t('auth.account.save')}
          </button>
        </div>
      </form>

      <div className="panel panel-inner account-block">
        <h2 className="auth-subtitle">{t('auth.account.securityTitle')}</h2>
        <p className="lede">{t('auth.account.securityHelp')}</p>

        <div className="account-credential">
          <div className="account-credential-head">
            <div>
              <h3 className="auth-subtitle">{t('auth.account.passwordTitle')}</h3>
              <p className="account-credential-copy">{t('auth.account.passwordHelp')}</p>
            </div>
            <button
              className="button"
              type="button"
              aria-expanded={openCredential === 'password'}
              aria-controls="account-password-form"
              onClick={() =>
                setOpenCredential(openCredential === 'password' ? null : 'password')
              }
            >
              {openCredential === 'password'
                ? t('common.cancel')
                : t('auth.account.passwordChangeSubmit')}
            </button>
          </div>

          <form
            id="account-password-form"
            className="auth-form"
            hidden={openCredential !== 'password'}
            onSubmit={onPasswordSubmit}
          >
            {passwordError && Object.keys(passwordErrors).length === 0 ? (
              <FormAlert tone="error">{messageFor(passwordError)}</FormAlert>
            ) : null}

            <div className="account-grid">
              <PasswordField
                label={t('auth.fields.currentPassword')}
                name="current-password"
                autoComplete="current-password"
                required
                value={passwordValues.current}
                error={passwordErrors.current}
                onChange={setPasswordValue('current')}
              />
              <PasswordField
                label={t('auth.fields.newPassword')}
                name="new-password"
                autoComplete="new-password"
                hint={t('auth.fields.passwordHint')}
                required
                value={passwordValues.next}
                error={passwordErrors.next}
                onChange={setPasswordValue('next')}
              />
              <PasswordField
                label={t('auth.fields.confirmPassword')}
                name="confirm-password"
                autoComplete="new-password"
                required
                value={passwordValues.confirm}
                error={passwordErrors.confirm}
                onChange={setPasswordValue('confirm')}
              />
            </div>

            <div className="account-actions">
              <button type="submit" className="button" disabled={passwordSubmitting}>
                {passwordSubmitting
                  ? t('auth.account.passwordChanging')
                  : t('auth.account.passwordChangeSubmit')}
              </button>
            </div>
          </form>
        </div>

        <div className="account-credential">
          <div className="account-credential-head">
            <div>
              <h3 className="auth-subtitle">{t('auth.account.emailTitle')}</h3>
              <p className="account-credential-copy">
                {t('auth.account.emailCurrent', { email: user.email })}
              </p>
            </div>
            <button
              className="button"
              type="button"
              aria-expanded={openCredential === 'email'}
              aria-controls="account-email-form"
              onClick={() => setOpenCredential(openCredential === 'email' ? null : 'email')}
            >
              {openCredential === 'email' ? t('common.cancel') : t('auth.account.changeEmail')}
            </button>
          </div>

          <form
            id="account-email-form"
            className="auth-form"
            hidden={openCredential !== 'email'}
            onSubmit={onEmailSubmit}
          >
            <p className="account-credential-copy">{t('auth.account.emailHelp')}</p>

            {emailSentTo ? (
              <FormAlert tone="success">
                <strong>{t('auth.account.emailSentTitle')}</strong>
                {' — '}
                {t('auth.account.emailSentBody', { email: emailSentTo, current: user.email })}
              </FormAlert>
            ) : null}
            {emailError && Object.keys(emailErrors).length === 0 ? (
              <FormAlert tone="error">{messageFor(emailError)}</FormAlert>
            ) : null}

            <div className="account-grid">
              <TextField
                label={t('auth.account.newEmail')}
                name="new-email"
                id="account-new-email"
                type="email"
                autoComplete="email"
                autoCapitalize="none"
                spellCheck={false}
                required
                value={emailValues.newEmail}
                error={emailErrors.newEmail}
                onChange={setEmailValue('newEmail')}
              />
              <PasswordField
                label={t('auth.fields.currentPassword')}
                name="email-current-password"
                autoComplete="current-password"
                hint={t('auth.account.emailPasswordHint')}
                required
                value={emailValues.password}
                error={emailErrors.password}
                onChange={setEmailValue('password')}
              />
            </div>

            <div className="account-actions">
              <button type="submit" className="button" disabled={emailSubmitting}>
                {emailSubmitting
                  ? t('auth.account.emailChangeSending')
                  : t('auth.account.emailChangeSubmit')}
              </button>
            </div>
          </form>
        </div>
      </div>

      <div className="account-pair">
        <div className="panel panel-inner account-block">
          <h2 className="auth-subtitle">{t('auth.account.languageTitle')}</h2>
          <p className="lede">{t('auth.account.languageHelp')}</p>
          <div className="account-controls">
            <LanguageSwitcher />
            <ThemeSwitcher />
          </div>
        </div>

        <div className="panel panel-inner account-block">
          <h2 className="auth-subtitle">{t('auth.account.sessionTitle')}</h2>
          <p className="lede">{t('auth.account.signOutHelp')}</p>
          <div className="account-actions account-actions-start">
            <button type="button" className="button danger" onClick={() => void onSignOut()}>
              {t('auth.account.signOut')}
            </button>
          </div>
        </div>
      </div>
    </section>
  );
}
