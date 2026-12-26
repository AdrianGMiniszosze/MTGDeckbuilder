import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  getButton,
  getLink,
  getByRole,
  json,
  queryByRole,
  toRequest,
  waitFor,
} from '../test/helpers';

const session = vi.hoisted(() => ({
  status: 'anonymous' as 'loading' | 'anonymous' | 'authenticated',
  logoutStatus: 'idle' as 'idle' | 'pending' | 'failed',
  signOut: vi.fn(),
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

function LocationOutlet() {
  const { pathname } = useLocation();
  return <p>Outlet content <span data-testid="route">{pathname}</span></p>;
}

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'anonymous';
  session.logoutStatus = 'idle';
  session.signOut.mockReset().mockResolvedValue(true);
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
              <Route path="*" element={<LocationOutlet />} />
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
    expect(queryByRole(host, 'button', /demo/i)).toBeNull();
  });

  it('shows the account button and hides the login link for authenticated users', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');
    await waitFor(() => {
      expect(host.textContent).toContain('demo');
    });
    const accountButton = getByRole<HTMLButtonElement>(host, 'button', /demo/i);
    expect(accountButton.getAttribute('aria-expanded')).toBe('false');
    expect(accountButton.getAttribute('title')).toBe('Signed in as demo');
    expect(getLink(host, 'Profile').closest('[hidden]')).not.toBeNull();
    expect(getButton(host, 'Sign out').closest('[hidden]')).not.toBeNull();
    expect(queryByRole(host, 'link', 'Sign in')).toBeNull();
    expect(navLabels()).not.toContain('Reviews');
    expect(navLabels()).not.toContain('Card tags');
    expect(host.querySelector('details[data-notifications]')).not.toBeNull();
  });

  it('opens the account dropdown with Profile and Sign out actions', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');

    const accountButton = getByRole<HTMLButtonElement>(host, 'button', /demo/i);
    await click(accountButton);

    expect(accountButton.getAttribute('aria-expanded')).toBe('true');
    const profileLink = getLink(host, 'Profile');
    expect(profileLink.getAttribute('href')).toBe('/account');
    expect(getButton(host, 'Sign out')).not.toBeNull();
    await click(profileLink);
    await waitFor(() => {
      expect(host.querySelector('[data-testid="route"]')?.textContent).toBe('/account');
    });
    expect(accountButton.getAttribute('aria-expanded')).toBe('false');
  });

  it('closes the account dropdown on Escape and restores focus to its trigger', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');

    const accountButton = getByRole<HTMLButtonElement>(host, 'button', /demo/i);
    await click(accountButton);
    const profileLink = getLink(host, 'Profile');
    profileLink.focus();
    await act(async () => {
      profileLink.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    });

    expect(accountButton.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(accountButton);
  });

  it('closes the account dropdown when the user clicks outside it', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');

    const accountButton = getByRole<HTMLButtonElement>(host, 'button', /demo/i);
    await click(accountButton);
    const main = host.querySelector('main');
    expect(main).not.toBeNull();
    await act(async () => {
      main?.dispatchEvent(new Event('pointerdown', { bubbles: true }));
    });

    expect(accountButton.getAttribute('aria-expanded')).toBe('false');
  });

  it('closes the account dropdown when keyboard focus moves outside it', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');

    const accountButton = getByRole<HTMLButtonElement>(host, 'button', /demo/i);
    await click(accountButton);
    const main = host.querySelector('main');
    expect(main).not.toBeNull();
    await act(async () => {
      main?.focus();
    });

    expect(accountButton.getAttribute('aria-expanded')).toBe('false');
  });

  it('signs out and returns to the home route from the account dropdown', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    session.signOut.mockResolvedValue(true);
    await renderShell('/account');

    await click(getByRole(host, 'button', /demo/i));
    await click(getButton(host, 'Sign out'));

    expect(session.signOut).toHaveBeenCalledTimes(1);
    await waitFor(() => {
      expect(host.querySelector('[data-testid="route"]')?.textContent).toBe('/');
    });
  });

  it('stays on the current route when server logout fails', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    session.signOut.mockResolvedValue(false);
    await renderShell('/account');

    await click(getByRole(host, 'button', /demo/i));
    await click(getButton(host, 'Sign out'));

    expect(session.signOut).toHaveBeenCalledTimes(1);
    await waitFor(() => {
      expect(host.querySelector('[data-testid="route"]')?.textContent).toBe('/account');
    });
  });

  it('warns when server logout fails and offers a retry while still signed in', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    session.logoutStatus = 'failed';
    session.signOut.mockResolvedValue(true);
    await renderShell('/');

    expect(getByRole(host, 'alert').textContent).toContain(
      'Could not sign out on the server',
    );
    expect(getByRole(host, 'button', /demo/i)).not.toBeNull();
    await click(getButton(host, 'Retry sign out'));
    expect(session.signOut).toHaveBeenCalledTimes(1);
  });

  it('localizes account dropdown labels in Spanish', async () => {
    session.status = 'authenticated';
    session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' };
    await renderShell('/explore');
    await act(async () => {
      await i18n.changeLanguage('es');
    });

    const accountButton = getByRole<HTMLButtonElement>(host, 'button', /demo/i);
    expect(accountButton.getAttribute('aria-label')).toBe('Opciones de cuenta de demo');
    await click(accountButton);
    expect(getLink(host, 'Perfil').getAttribute('href')).toBe('/account');
    expect(getButton(host, 'Cerrar sesión')).not.toBeNull();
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
    expect(queryByRole(host, 'button', /demo/i)).toBeNull();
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
