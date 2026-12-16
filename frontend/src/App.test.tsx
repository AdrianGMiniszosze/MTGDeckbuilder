import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from './i18n';
import { json, toRequest, waitFor } from './test/helpers';

const session = vi.hoisted(() => ({
  status: 'anonymous' as 'loading' | 'anonymous' | 'authenticated',
  user: null as null,
}));

vi.mock('./session/SessionProvider', () => ({ useSession: () => session }));

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'anonymous';
  session.user = null;
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      const pathname = new URL(request.url).pathname;
      if (pathname.endsWith('/notifications')) return json([]);
      if (pathname.endsWith('/sets')) return json({ sets: [], total_count: 0, page_info: {} });
      if (pathname.endsWith('/cards/random')) return json([]);
      return json({});
    }),
  );
  host = document.createElement('div');
  document.body.append(host);
  root = createRoot(host);
  (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
});

afterEach(() => {
  act(() => root.unmount());
  host.remove();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
});

async function renderApp(entry: string) {
  const { default: App } = await import('./App');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[entry]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

describe('App lazy routes', () => {
  it('shows the Suspense fallback until a lazy route resolves', async () => {
    const { default: App } = await import('./App');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });

    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <MemoryRouter initialEntries={['/login']}>
            <App />
          </MemoryRouter>
        </QueryClientProvider>,
      );
    });

    expect(host.textContent).toContain('Loading…');
    expect(host.querySelector('main#main-content')?.textContent).toContain('Loading…');

    await waitFor(() => {
      expect(host.textContent).toContain('Sign in');
      expect(host.querySelector('form')).not.toBeNull();
      expect(host.textContent).not.toContain('Loading…');
    });
  });

  it('loads the lazy not-found route for unknown paths', async () => {
    await renderApp('/does-not-exist');
    await waitFor(() => {
      expect(host.textContent).toContain('This page does not exist');
      expect(host.querySelector('a[href="/"]')).not.toBeNull();
    });
  });

  it('renders the eager landing page without a lazy fallback', async () => {
    await renderApp('/');
    expect(host.textContent).not.toContain('Loading…');
    await waitFor(() => {
      expect(host.textContent).toContain('Search every Magic card');
    });
  });
});
