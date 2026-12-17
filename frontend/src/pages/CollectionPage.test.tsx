import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import { formatDate } from '../i18n/format';
import {
  getButton,
  getField,
  json,
  queryAllByRole,
  toRequest,
  typeInto,
  waitFor,
} from '../test/helpers';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' },
}));

vi.mock('../session/SessionProvider', () => ({
  useSession: () => session,
}));

function entry(overrides: Record<string, unknown> = {}) {
  return {
    id: 1,
    card_id: 1,
    card_name: 'Lightning Bolt',
    set_id: 1,
    set_name: 'Double Masters 2022',
    set_code: '2X2',
    collector_number: '117',
    rarity: 'rare',
    image_url: 'https://img.test/bolt.jpg',
    mana_cost: '{R}',
    cmc: 1,
    type_line: 'Instant',
    finish: 'foil',
    condition: 'near_mint',
    language: 'en',
    quantity: 4,
    updated_at: '2026-12-13T10:00:00Z',
    ...overrides,
  };
}

const PAGE_INFO = {
  current_page: 0,
  page_size: 20,
  total_pages: 1,
  has_next_page: false,
  has_previous_page: false,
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

async function render() {
  const { CollectionPage } = await import('./CollectionPage');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/collection']}>
          <CollectionPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

describe('CollectionPage', () => {
  it('lists the collection and updates or removes a quantity', async () => {
    const requests: Array<{ path: string; method: string; body?: unknown; url: string }> = [];
    let quantity = 4;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        const pathname = url.pathname;
        if (pathname.endsWith('/collection') && request.method === 'GET') {
          requests.push({ path: pathname, method: 'GET', url: request.url });
          return json({
            collection: [entry({ quantity })],
            page_info: PAGE_INFO,
            total_entries: 1,
            total_cards: quantity,
          });
        }
        if (pathname.endsWith('/collection/1') && request.method === 'PUT') {
          const body = JSON.parse(await request.text());
          quantity = body.quantity;
          requests.push({ path: pathname, method: 'PUT', body, url: request.url });
          return json(entry({ quantity }));
        }
        if (pathname.endsWith('/collection/1') && request.method === 'DELETE') {
          requests.push({ path: pathname, method: 'DELETE', url: request.url });
          quantity = 0;
          return new Response(null, { status: 204 });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Lightning Bolt');
      expect(host.textContent).toContain('2X2 · #117');
      expect(host.textContent).toContain('1 entries · 4 cards');
    });

    const updated = host.querySelector('time');
    expect(updated?.getAttribute('datetime')).toBe('2026-12-13T10:00:00Z');
    expect(updated?.textContent).toBe(
      `Updated ${formatDate('2026-12-13T10:00:00Z', {
        dateStyle: 'medium',
        timeStyle: 'short',
      })}`,
    );

    const increase = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Add one copy of Lightning Bolt"]',
    );
    expect(increase).not.toBeNull();
    await act(async () => increase?.click());
    await waitFor(() => {
      expect(requests.find((r) => r.method === 'PUT')?.body).toEqual({ quantity: 5 });
    });

    const remove = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Remove Lightning Bolt from the collection"]',
    );
    await act(async () => remove?.click());
    await waitFor(() => {
      expect(requests.some((r) => r.method === 'DELETE')).toBe(true);
    });
  });

  it('sends the search filter to the API', async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        urls.push(request.url);
        return json({ collection: [], page_info: PAGE_INFO, total_entries: 0, total_cards: 0 });
      }),
    );

    await render();
    await waitFor(() => {
      expect(urls.length).toBeGreaterThan(0);
    });

    const search = host.querySelector<HTMLInputElement>('input[type="search"]');
    await typeInto(search, 'bolt');
    await waitFor(() => {
      expect(urls.some((url) => url.includes('search=bolt'))).toBe(true);
    });
  });

  it('sends wildcard search characters literally', async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        urls.push(request.url);
        return json({ collection: [], page_info: PAGE_INFO, total_entries: 0, total_cards: 0 });
      }),
    );

    await render();
    await waitFor(() => {
      expect(urls.length).toBeGreaterThan(0);
    });

    const search = host.querySelector<HTMLInputElement>('input[type="search"]');
    await typeInto(search, '50%_\\');
    await waitFor(() => {
      const request = urls
        .map((url) => new URL(url))
        .find((url) => url.searchParams.get('search') === '50%_\\');
      expect(request).toBeDefined();
    });
  });

  it('shows invalid collection filter errors instead of an empty state', async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        urls.push(request.url);
        if (url.searchParams.get('set') === 'NOPE') {
          return json(
            {
              success: false,
              error: 'INVALID_COLLECTION_DATA',
              message: 'Invalid collection filter',
              status: 400,
              path: '/collection',
              timestamp: '2026-12-17T22:00:00Z',
            },
            400,
          );
        }
        return json({ collection: [], page_info: PAGE_INFO, total_entries: 0, total_cards: 0 });
      }),
    );

    await render();
    await waitFor(() => {
      expect(urls.length).toBeGreaterThan(0);
    });

    await typeInto(getField<HTMLInputElement>(host, 'Set'), 'NOPE');
    await waitFor(() => {
      expect(urls.some((url) => new URL(url).searchParams.get('set') === 'NOPE')).toBe(true);
      expect(host.textContent).toContain('The collection data is not valid.');
    });
    expect(host.textContent).not.toContain('No cards match');
    expect(host.textContent).not.toContain('Something unexpected happened');

    const clearButtons = queryAllByRole<HTMLButtonElement>(host, 'button', 'Clear filters');
    expect(clearButtons).toHaveLength(1);
    await act(async () => clearButtons[0]?.click());
    await waitFor(() => {
      expect(host.textContent).not.toContain('The collection data is not valid.');
      expect(host.textContent).toContain('Your collection is empty');
    });
  });

  it('shows collection mutation errors with their translated code', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/collection') && request.method === 'GET') {
          return json({
            collection: [entry()],
            page_info: PAGE_INFO,
            total_entries: 1,
            total_cards: 4,
          });
        }
        if (pathname.endsWith('/collection/1') && request.method === 'PUT') {
          return json(
            {
              success: false,
              error: 'COLLECTION_QUANTITY_LIMIT',
              message: 'Quantity limit',
              status: 400,
              path: '/collection/1',
              timestamp: '2026-12-17T22:00:00Z',
            },
            400,
          );
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Lightning Bolt');
    });

    await act(async () => getButton(host, 'Add one copy of Lightning Bolt').click());
    await waitFor(() => {
      expect(host.textContent).toContain('You cannot hold more than 9999 copies of an entry.');
    });
  });
});
