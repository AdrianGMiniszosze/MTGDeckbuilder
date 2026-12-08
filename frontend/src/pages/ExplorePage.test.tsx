import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

const PAGE_INFO = {
  current_page: 0,
  page_size: 20,
  total_pages: 1,
  has_next_page: false,
  has_previous_page: false,
};

function cardPayload() {
  return {
    id: 1,
    card_name: 'Lightning Bolt',
    mana_cost: '{R}',
    cmc: 1,
    color_identity: 'R',
    type_line: 'Instant',
    card_type: 'Instant',
    rarity: 'common',
    card_text: 'Deals 3 damage.',
    image_url: null,
    set_code: 'CST',
    set_name: 'Catalog Set',
    layout: null,
  };
}

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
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

async function render(entry = '/explore?name=bolt') {
  const { ExplorePage } = await import('./ExplorePage');
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[entry]}>
          <ExplorePage />
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

async function settle() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

describe('ExplorePage', () => {
  it('shows the filtered results and links to the card detail', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      if (new URL(request.url).pathname.endsWith('/cards/search')) {
        return json({ cards: [cardPayload()], total_count: 1, page_info: PAGE_INFO });
      }
      return json({});
    });
    vi.stubGlobal('fetch', fetchMock);

    await render();
    await settle();

    expect(host.textContent).toContain('Lightning Bolt');
    expect(host.querySelector('a[href="/cards/1"]')).not.toBeNull();
    const search = new URL(toRequest(fetchMock.mock.calls[0][0]).url);
    expect(search.searchParams.get('name')).toBe('bolt');
    expect(search.searchParams.get('unique')).toBe('true');
    expect(search.searchParams.get('pagesize')).toBe('20');
  });

  it('shows a clear empty state when nothing matches', async () => {
    const fetchMock = vi.fn(async () =>
      json({ cards: [], total_count: 0, page_info: { ...PAGE_INFO, total_pages: 0 } }));
    vi.stubGlobal('fetch', fetchMock);

    await render('/explore?name=zzzz');
    await settle();

    expect(host.textContent).toContain('No cards match');
    expect(host.textContent).toContain('Clear filters');
  });

  it('shows the error state with a retry action', async () => {
    const fetchMock = vi.fn(async () => json({ error: 'BOOM' }, 500));
    vi.stubGlobal('fetch', fetchMock);

    await render();
    await settle();

    expect(host.querySelector('[role="alert"]')).not.toBeNull();
    expect(host.textContent).toContain('Retry');
  });

  it('shows a loading status while the search is in flight', async () => {
    let release: (response: Response) => void = () => undefined;
    const pending = new Promise<Response>((resolve) => {
      release = resolve;
    });
    vi.stubGlobal('fetch', vi.fn(() => pending));

    await render();
    await settle();

    expect(host.textContent).toContain('Loading the catalogue');

    release(json({ cards: [], total_count: 0, page_info: PAGE_INFO }));
    await settle();
  });
});
