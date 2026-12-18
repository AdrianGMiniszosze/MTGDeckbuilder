import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import { click, getButton, json, waitFor } from '../test/helpers';
import { FORMATS } from '../test/deckPageTestUtils';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' } as {
    id: number;
    username: string;
    name: string;
    email: string;
  } | null,
}));

vi.mock('../session/SessionProvider', () => ({ useSession: () => session }));

const SHARED = {
  deck_name: 'Shared Burn',
  description: 'A shared list.',
  tournament: 'Friday Night',
  format: 1,
  format_name: 'Standard',
  owner_username: 'collector',
  cover_card_id: 1,
  cover_art_crop_url: 'https://img.test/bolt-art.jpg',
  commander_card_ids: [],
  companion_card_id: null,
  main_board: [
    {
      card_id: 1,
      quantity: 4,
      finish: 'foil',
      card_name: 'Lightning Bolt',
      mana_cost: '{R}',
      cmc: 1,
      type_line: 'Instant',
      rarity: 'rare',
      image_url: 'https://img.test/bolt.jpg',
    },
  ],
  side_board: [],
  maybe_board: [],
  validation_status: 'legal',
  issue_count: { errors: 0, warnings: 0 },
  issues: [],
};

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'authenticated';
  session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' };
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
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

async function render(entry = '/shared/decks/token-123') {
  const { SharedDeckPage } = await import('./SharedDeckPage');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[entry]}>
          <Routes>
            <Route path="/shared/decks/:token" element={<SharedDeckPage />} />
            <Route path="/decks/:id" element={<div>Copied deck page</div>} />
            <Route path="/login" element={<div>Login page</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

describe('SharedDeckPage', () => {
  it('shows a sanitized shared deck read-only and imports a copy when signed in', async () => {
    const requests: Array<{ method: string; path: string }> = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        const url = new URL(request.url);
        const path = url.pathname;
        requests.push({ method: request.method, path });
        if (path.endsWith('/shared/decks/token-123') && request.method === 'GET') {
          return json(SHARED);
        }
        if (path.endsWith('/shared/decks/token-123/copy') && request.method === 'POST') {
          return json({ id: 55, version: 1, deck_name: 'Shared Burn' }, 201);
        }
        if (path.endsWith('/formats')) return json(FORMATS);
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Shared Burn');
      expect(host.textContent).toContain('Shared by collector');
      expect(host.textContent).toContain('Lightning Bolt');
      expect(host.textContent).toContain('Friday Night');
    });
    expect(host.textContent).not.toContain('Add cards');
    expect(host.querySelector('button[aria-label*="Actions for"]')).toBeNull();

    await click(getButton(host, 'Import copy'));
    await waitFor(() => {
      expect(
        requests.some(
          (request) =>
            request.method === 'POST' &&
            request.path.endsWith('/shared/decks/token-123/copy'),
        ),
      ).toBe(true);
      expect(host.textContent).toContain('Copied deck page');
    });
  });

  it('shows a generic unavailable message for an invalid or revoked link', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        json(
          {
            success: false,
            error: 'SHARE_LINK_NOT_FOUND',
            message: 'Share link not found',
            status: 404,
            path: '/shared/decks/bad',
            timestamp: '2026-12-18T00:00:00Z',
          },
          404,
        ),
      ),
    );

    await render('/shared/decks/bad');
    await waitFor(() => {
      expect(host.textContent).toContain('This link is unavailable');
      expect(host.textContent).toContain('It may have expired or been revoked.');
    });
    expect(host.textContent).not.toContain('Share link not found');
  });

  it('asks anonymous visitors to sign in before copying', async () => {
    session.status = 'anonymous';
    session.user = null;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input instanceof Request ? input : new Request(input);
        if (new URL(request.url).pathname.endsWith('/shared/decks/token-123')) {
          return json(SHARED);
        }
        return json(FORMATS);
      }),
    );

    await render();
    await waitFor(() => {
      expect(getButton(host, 'Sign in to import copy')).toBeDefined();
    });
    await click(getButton(host, 'Sign in to import copy'));
    await waitFor(() => {
      expect(host.textContent).toContain('Login page');
    });
  });
});
