import { Suspense, useEffect, useId, useRef, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router';
import { useTranslation } from 'react-i18next';
import { useSession } from '../session/SessionProvider';
import { GlobalSearch } from './GlobalSearch';
import { LanguageSwitcher } from './LanguageSwitcher';
import { NotificationBell } from './NotificationBell';
import { ThemeSwitcher } from './ThemeSwitcher';

const NAV_ITEMS = [
  { to: '/explore', label: 'nav.explore' },
  { to: '/decks', label: 'nav.decks' },
  { to: '/collection', label: 'nav.collection' },
  { to: '/reviews', label: 'nav.reviews', admin: true },
  { to: '/card-tags', label: 'nav.cardTags', admin: true },
  { to: '/account', label: 'nav.account' },
] as const;

export function AppShell() {
  const { t } = useTranslation();
  const { status, user, signOut, logoutStatus } = useSession();
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const [accountMenuOpen, setAccountMenuOpen] = useState(false);
  const accountMenuRef = useRef<HTMLDivElement>(null);
  const accountButtonRef = useRef<HTMLButtonElement>(null);
  const accountMenuId = useId();
  const onAuthRoute = [
    '/login',
    '/register',
    '/reset-password',
    '/verify-email',
    '/confirm-email',
  ].includes(pathname);
  const onLoginOrRegister = pathname === '/login' || pathname === '/register';

  useEffect(() => {
    if (!accountMenuOpen) return;

    const handlePointerDown = (event: PointerEvent) => {
      if (!accountMenuRef.current?.contains(event.target as Node)) {
        setAccountMenuOpen(false);
      }
    };
    const handleFocusIn = (event: FocusEvent) => {
      if (!accountMenuRef.current?.contains(event.target as Node)) {
        setAccountMenuOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setAccountMenuOpen(false);
        accountButtonRef.current?.focus();
      }
    };

    document.addEventListener('pointerdown', handlePointerDown);
    document.addEventListener('focusin', handleFocusIn);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown);
      document.removeEventListener('focusin', handleFocusIn);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [accountMenuOpen]);

  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">
        {t('common.skipToContent')}
      </a>

      <header className="site-header">
        <div className="header-inner">
          <NavLink to="/" className="brand">
            <span className="brand-mark">MTG</span>
            <span>{t('common.appName')}</span>
          </NavLink>

          <nav className="site-nav" aria-label={t('nav.label')}>
            <GlobalSearch />
            <ul className="site-menu">
              {NAV_ITEMS.filter(
                (item) =>
                  !(onAuthRoute && item.to === '/account') &&
                  !('admin' in item && item.admin && user?.role !== 'ADMIN'),
              ).map((item) => (
                <li key={item.to}>
                  <NavLink to={item.to}>{t(item.label)}</NavLink>
                </li>
              ))}
              {import.meta.env.DEV ? (
                <li>
                  <NavLink to="/_design">{t('nav.design')}</NavLink>
                </li>
              ) : null}
            </ul>

            <ThemeSwitcher />
            <LanguageSwitcher />
            <NotificationBell />

            {status === 'authenticated' && user ? (
              <div className="account-menu-wrap" ref={accountMenuRef}>
                <button
                  ref={accountButtonRef}
                  type="button"
                  className="profile-chip"
                  title={t('session.signedInAs', { name: user.username })}
                  aria-label={t('session.accountMenu', { name: user.username })}
                  aria-expanded={accountMenuOpen}
                  aria-controls={accountMenuId}
                  onClick={() => setAccountMenuOpen((open) => !open)}
                >
                  <span className="avatar" aria-hidden="true">
                    {user.username.slice(0, 2).toUpperCase()}
                  </span>
                  <span>{user.username}</span>
                  <span className="account-menu-caret" aria-hidden="true">
                    ▾
                  </span>
                </button>
                <div id={accountMenuId} className="account-dropdown" hidden={!accountMenuOpen}>
                  <NavLink to="/account" onClick={() => setAccountMenuOpen(false)}>
                    {t('session.profile')}
                  </NavLink>
                  <button
                    type="button"
                    onClick={async () => {
                      setAccountMenuOpen(false);
                      await signOut();
                      navigate('/', { replace: true });
                    }}
                  >
                    {t('session.signOut')}
                  </button>
                </div>
              </div>
            ) : status === 'anonymous' ? (
              onLoginOrRegister ? null : (
                <NavLink to="/login" className={onAuthRoute ? 'button ghost' : 'button primary'}>
                  {t('nav.login')}
                </NavLink>
              )
            ) : (
              <span className="sr-only" role="status">
                {t('session.loading')}
              </span>
            )}
          </nav>
        </div>
      </header>

      {logoutStatus !== 'idle' ? (
        <div className="alert-box warning" role={logoutStatus === 'failed' ? 'alert' : 'status'}>
          <span>{logoutStatus === 'failed' ? t('session.logoutFailed') : t('session.retryingLogout')}</span>
          <button type="button" onClick={() => void signOut()} disabled={logoutStatus === 'pending'}>
            {logoutStatus === 'pending' ? t('session.retryingLogout') : t('session.retryLogout')}
          </button>
        </div>
      ) : null}

      <main id="main-content" tabIndex={-1}>
        <Suspense
          fallback={
            <div className="page">
              <p className="lede" role="status">
                {t('common.loading')}
              </p>
            </div>
          }
        >
          <Outlet />
        </Suspense>
      </main>
    </div>
  );
}
