import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  getByRole,
  json,
  queryByRole,
  toRequest,
  waitFor,
} from '../test/helpers';

const session = vi.hoisted(() => ({
  status: 'anonymous' as 'loading' | 'anonymous' | 'authenticated',
  user: null as
    | {
        id: number;
        username: string;
        name: string;
        email: string;
        role?: 'USER' | 'ADMIN';
      }
    | null,
}));

vi.mock('../session/SessionProvider', () => ({ useSession: () => session }));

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
      if (new URL(request.url).pathname.endsWith('/notifications')) return json([]);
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

async function renderShell(entry = '/explore') {
  const { AppShell } = await import('./AppShell');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[entry]}>
          <Routes>
            <Route element={<AppShell />}>
              <Route path="*" element={<p>Outlet content</p>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

function navLabels(): string[] {
  const nav = host.querySelector('nav[aria-label="Main navigation"]');
  return Array.from(nav?.querySelectorAll('a') ?? []).map(
    (link) => link.textContent?.replace(/\s+/g, ' ').trim() ?? '',
  );
}

describe('AppShell', () => {
  it('renders the skip link, navigation and outlet for anonymous visitors', async () => {
    await renderShell('/explore');
    await waitFor(() => {
      expect(host.textContent).toContain('Outlet content');
      expect(getByRole<HTMLAnchorElement>(host, 'link', 'Skip to content').getAttribute('href')).toBe(
        '#main-content',
      );
      expect(host.querySelector('main#main-content')?.getAttribute('tabindex')).toBe('-1');
    });
    const labels = navLabels();
    expect(labels).toContain('Explore');
    expect(labels).toContain('Decks');
    expect(labels).toContain('Collection');
    expect(labels).toContain('Account');
    expect(labels).not.toContain('Reviews');
    expect(labels).not.toContain('Card tags');
    expect(labels).not.toContain('Demo');
    const login = getByRole<HTMLAnchorElement>(host, 'link', 'Sign in');
    expect(login.getAttribute('href')).toBe('/login');
    const brand = getByRole<HTMLAnchorElement>(host, 'link', /MTG Deckbuilder/);
    expect(brand.getAttribute('href')).toBe('/');
    expect(host.textContent).toContain('MTG Deckbuilder');
  });

  it('shows the profile chip and hides the login link for authenticated users', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');
    await waitFor(() => {
      expect(host.textContent).toContain('demo');
    });
    const profile = getByRole<HTMLAnchorElement>(host, 'link', 'demo');
    expect(profile.getAttribute('href')).toBe('/account');
    expect(profile.getAttribute('title')).toBe('Signed in as demo');
    expect(queryByRole(host, 'link', 'Sign in')).toBeNull();
    expect(navLabels()).not.toContain('Reviews');
    expect(navLabels()).not.toContain('Card tags');
    expect(host.querySelector('details[data-notifications]')).not.toBeNull();
  });

  it('shows the review queue link only to admins', async () => {
    session.status = 'authenticated';
    session.user = {
      id: 2,
      username: 'reviewer',
      name: 'Reviewer',
      email: 'reviewer@example.com',
      role: 'ADMIN',
    };
    await renderShell('/reviews');
    await waitFor(() => {
      expect(host.textContent).toContain('reviewer');
    });
    expect(navLabels()).toContain('Reviews');
    expect(navLabels()).toContain('Card tags');
    expect(host.querySelector('a[href="/card-tags"]')).not.toBeNull();
  });

  it('shows the loading status while the session is resolving', async () => {
    session.status = 'loading';
    await renderShell('/explore');
    await waitFor(() => {
      expect(host.textContent).toContain('Checking session…');
    });
    expect(queryByRole(host, 'link', 'Sign in')).toBeNull();
    expect(queryByRole(host, 'link', 'demo')).toBeNull();
  });

  it('hides account and login links on authentication routes', async () => {
    await renderShell('/login');
    await waitFor(() => {
      expect(host.textContent).toContain('Outlet content');
    });
    expect(navLabels()).not.toContain('Account');
    expect(host.querySelector('a[href="/login"]')).toBeNull();

    act(() => root.unmount());
    host.remove();
    host = document.createElement('div');
    document.body.append(host);
    root = createRoot(host);
    await renderShell('/reset-password');
    await waitFor(() => {
      expect(host.textContent).toContain('Outlet content');
    });
    expect(navLabels()).not.toContain('Account');
    expect(host.querySelector('a[href="/login"]')).not.toBeNull();
  });

  it('renders the translation, theme and global search controls', async () => {
    await renderShell('/explore');
    await waitFor(() => {
      expect(host.textContent).toContain('Outlet content');
    });
    expect(host.querySelector('button[aria-label="Search cards"]')).not.toBeNull();
    expect(host.querySelector('button[aria-label="Español"]')).not.toBeNull();
    expect(host.querySelector('button[aria-label="Arcane slate"]')).not.toBeNull();
    expect(host.querySelector('button[aria-label="Notifications"]')).toBeNull();
  });
});
