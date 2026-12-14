import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' },
}));

vi.mock('../session/SessionProvider', () => ({
  useSession: () => session,
}));

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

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
    updated_at: '2026-12-13T10:00:00',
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

async function settle() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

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
    await settle();

    expect(host.textContent).toContain('Lightning Bolt');
    expect(host.textContent).toContain('2X2 · #117');
    expect(host.textContent).toContain('1 entries · 4 cards');

    const increase = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Add one copy of Lightning Bolt"]',
    );
    expect(increase).not.toBeNull();
    await act(async () => increase?.click());
    await settle();
    expect(requests.find((r) => r.method === 'PUT')?.body).toEqual({ quantity: 5 });

    const remove = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Remove Lightning Bolt from the collection"]',
    );
    await act(async () => remove?.click());
    await settle();
    expect(requests.some((r) => r.method === 'DELETE')).toBe(true);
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
    await settle();

    const search = host.querySelector<HTMLInputElement>('input[type="search"]');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(search, 'bolt');
      search?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 320));
    });
    await settle();

    expect(urls.some((url) => url.includes('search=bolt'))).toBe(true);
  });
});
