import { Component, type ErrorInfo, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

function ErrorFallback() {
  const { t } = useTranslation();

  return (
    <main className="page" id="main-content">
      <p className="eyebrow">{t('common.appName')}</p>
      <h1>{t('errors.appTitle')}</h1>
      <p className="lede">{t('errors.appText')}</p>
      <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', marginBlockStart: '1rem' }}>
        <button
          className="button primary"
          type="button"
          onClick={() => window.location.reload()}
        >
          {t('errors.reload')}
        </button>
        <a className="button" href="/">
          {t('common.backHome')}
        </a>
      </div>
    </main>
  );
}

interface AppErrorBoundaryProps {
  children: ReactNode;
}

interface AppErrorBoundaryState {
  failed: boolean;
}

/** Catches render errors that would otherwise leave the app blank. */
export class AppErrorBoundary extends Component<AppErrorBoundaryProps, AppErrorBoundaryState> {
  state: AppErrorBoundaryState = { failed: false };

  static getDerivedStateFromError(): AppErrorBoundaryState {
    return { failed: true };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Unhandled render error', error, info);
  }

  render() {
    return this.state.failed ? <ErrorFallback /> : this.props.children;
  }
}
