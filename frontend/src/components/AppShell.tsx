import { Suspense } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router';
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
  const { status, user } = useSession();
  const { pathname } = useLocation();
  const onAuthRoute = [
    '/login',
    '/register',
    '/reset-password',
    '/verify-email',
    '/confirm-email',
  ].includes(pathname);
  const onLoginOrRegister = pathname === '/login' || pathname === '/register';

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
              <NavLink
                to="/account"
                className="profile-chip"
                title={t('session.signedInAs', { name: user.username })}
              >
                <span className="avatar" aria-hidden="true">
                  {user.username.slice(0, 2).toUpperCase()}
                </span>
                <span>{user.username}</span>
              </NavLink>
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
