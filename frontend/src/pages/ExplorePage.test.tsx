import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  choose,
  click,
  getByTestId,
  getField,
  json,
  queryByTestId,
  toRequest,
  typeInto,
  waitFor,
} from '../test/helpers';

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

interface FetchOptions {
  cards?: unknown[];
  total?: number;
  sets?: { id?: number; name: string; code?: string }[];
  formats?: { id?: number; format_name: string }[];
}

function installFetch(options: FetchOptions = {}) {
  const cards = options.cards ?? [cardPayload()];
  const requests: Request[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    requests.push(request);
    const url = new URL(request.url);
    const path = url.pathname;

    if (path.endsWith('/cards/search')) {
      return json({
        cards,
        total_count: options.total ?? cards.length,
        page_info: { ...PAGE_INFO, page_size: Number(url.searchParams.get('pagesize') ?? 20) },
      });
    }
    if (path.endsWith('/formats')) {
      return json(options.formats ?? []);
    }
    if (/\/sets\/\d+$/.test(path)) {
      const id = Number(path.split('/').pop());
      const found = options.sets?.find((set) => set.id === id);
      return json(found ?? { id, name: `Set ${id}`, code: `S${id}` });
    }
    if (path.endsWith('/sets')) {
      const sets = options.sets ?? [];
      return json({
        sets,
        total_count: sets.length,
        page_info: { ...PAGE_INFO, page_size: 20 },
      });
    }
    return json({});
  });
  vi.stubGlobal('fetch', fetchMock);
  return { requests, fetchMock };
}

function cardRequests(requests: Request[]): Request[] {
  return requests.filter((request) => new URL(request.url).pathname.endsWith('/cards/search'));
}

function lastCardRequest(requests: Request[]): URL {
  const cardRequest = cardRequests(requests).at(-1);
  if (!cardRequest) throw new Error('no card search request');
  return new URL(cardRequest.url);
}

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  window.sessionStorage.clear();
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
  vi.restoreAllMocks();
  window.sessionStorage.clear();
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

function findButton(label: string): HTMLButtonElement {
  const button = Array.from(host.querySelectorAll('button')).find((candidate) =>
    candidate.textContent?.includes(label),
  );
  if (!button) throw new Error(`button not found: ${label}`);
  return button;
}

describe('ExplorePage', () => {
  it('hydrates the URL and sends the exact API parameters', async () => {
    const { requests } = installFetch();

    await render(
      '/explore?name=bolt&type=Instant&rarity=rare&colors=WU&cmc_min=1&cmc_max=5' +
        '&set_id=3&format_id=2&text_contains=draw&keywords=flying' +
        '&sort_by=cmc&sort_order=desc&pagesize=40&pagenumber=2&view=list&filters=open',
    );
    await waitFor(() => {
      expect(cardRequests(requests)).toHaveLength(1);
      const url = lastCardRequest(requests);
      expect(url.searchParams.get('name')).toBe('bolt');
      expect(url.searchParams.get('type')).toBe('Instant');
      expect(url.searchParams.get('rarity')).toBe('rare');
      expect(url.searchParams.get('colors')).toBe('WU');
      expect(url.searchParams.get('colors_match')).toBe('within');
      expect(url.searchParams.get('cmc_min')).toBe('1');
      expect(url.searchParams.get('cmc_max')).toBe('5');
      expect(url.searchParams.get('set_id')).toBe('3');
      expect(url.searchParams.get('format_id')).toBe('2');
      expect(url.searchParams.get('text_contains')).toBe('draw');
      expect(url.searchParams.get('keywords')).toBe('flying');
      expect(url.searchParams.get('sort_by')).toBe('cmc');
      expect(url.searchParams.get('sort_order')).toBe('desc');
      expect(url.searchParams.get('pagesize')).toBe('40');
      expect(url.searchParams.get('pagenumber')).toBe('2');
      expect(url.searchParams.get('unique')).toBe('true');

      expect(queryByTestId(host, 'explore-list')).not.toBeNull();
      expect(host.querySelector('#explore-filters-panel')).not.toBeNull();
      expect(host.textContent).toContain('Lightning Bolt');
    });
  });

  it('keeps comma-separated text terms intact', async () => {
    const { requests } = installFetch();

    await render('/explore?text_contains=target%20player%2C%20draw%2C%20discard');
    await waitFor(() => {
      expect(lastCardRequest(requests).searchParams.get('text_contains')).toBe(
        'target player, draw, discard',
      );
    });
  });

  it('sends colors_match only when colours are selected', async () => {
    const { requests } = installFetch();

    await render('/explore');
    await waitFor(() => {
      const plain = lastCardRequest(requests);
      expect(plain.searchParams.get('colors')).toBeNull();
      expect(plain.searchParams.get('colors_match')).toBeNull();
    });

    await act(() => root.unmount());
    const second = installFetch();
    root = createRoot(host);
    await render('/explore?colors=WU');
    await waitFor(() => {
      const coloured = lastCardRequest(second.requests);
      expect(coloured.searchParams.get('colors')).toBe('WU');
      expect(coloured.searchParams.get('colors_match')).toBe('within');
    });
  });

  it('applies the draft filters and returns to page zero', async () => {
    const { requests } = installFetch();
    await render('/explore?name=bolt&pagenumber=2&filters=open');
    await waitFor(() => {
      expect(cardRequests(requests)).toHaveLength(1);
      expect(host.querySelector('#explore-filters-panel')).not.toBeNull();
    });

    const type = host.querySelector<HTMLInputElement>('#explore-type');
    expect(type).not.toBeNull();
    await typeInto(type, 'Instant');

    const submit = host.querySelector<HTMLButtonElement>(
      '#explore-filters-panel button[type="submit"]',
    );
    expect(submit).not.toBeNull();
    await click(submit);
    await waitFor(() => {
      const url = lastCardRequest(requests);
      expect(url.searchParams.get('name')).toBe('bolt');
      expect(url.searchParams.get('type')).toBe('Instant');
      expect(url.searchParams.get('pagenumber')).toBe('0');
      expect(host.querySelector('#explore-filters-panel')).toBeNull();
    });
  });

  it('clears every filter but keeps the view and page size', async () => {
    const { requests } = installFetch();
    await render('/explore?name=bolt&colors=WU&pagesize=40&view=list');
    await waitFor(() => {
      expect(getByTestId(host, 'explore-list')).toBeDefined();
    });

    await click(findButton('Clear all'));
    await waitFor(() => {
      const url = lastCardRequest(requests);
      expect(url.searchParams.get('name')).toBeNull();
      expect(url.searchParams.get('colors')).toBeNull();
      expect(url.searchParams.get('colors_match')).toBeNull();
      expect(url.searchParams.get('pagesize')).toBe('40');
      expect(url.searchParams.get('pagenumber')).toBe('0');
      expect(getByTestId(host, 'explore-list')).toBeDefined();
    });
  });

  it('switches view without refetching', async () => {
    const { requests } = installFetch();
    await render('/explore');
    await waitFor(() => {
      expect(cardRequests(requests)).toHaveLength(1);
      expect(host.querySelector('a[href="/cards/1"]')).not.toBeNull();
    });

    const before = cardRequests(requests).length;
    const listButton = host.querySelector<HTMLButtonElement>('button[aria-label="List view"]');
    expect(listButton).not.toBeNull();
    await click(listButton);

    await waitFor(() => {
      expect(cardRequests(requests)).toHaveLength(before);
      expect(getByTestId(host, 'explore-list')).toBeDefined();
    });
  });

  it('changes the page size from the header and resets the page', async () => {
    const { requests } = installFetch();
    await render('/explore?pagenumber=2');
    await waitFor(() => {
      expect(cardRequests(requests)).toHaveLength(1);
    });

    const size = host.querySelector<HTMLSelectElement>('#explore-page-size');
    expect(size).not.toBeNull();
    await choose(size, '40');
    await waitFor(() => {
      const url = lastCardRequest(requests);
      expect(url.searchParams.get('pagesize')).toBe('40');
      expect(url.searchParams.get('pagenumber')).toBe('0');
    });
  });

  it('opens the filter panel with the keyboard and closes it with Escape', async () => {
    installFetch();
    await render('/explore');
    await waitFor(() => {
      expect(host.querySelector('button[aria-controls="explore-filters-panel"]')).not.toBeNull();
    });

    const trigger = host.querySelector<HTMLButtonElement>(
      'button[aria-controls="explore-filters-panel"]',
    );
    expect(trigger?.getAttribute('aria-expanded')).toBe('false');

    await click(trigger);
    await waitFor(() => {
      expect(trigger?.getAttribute('aria-expanded')).toBe('true');
      expect(host.querySelector<HTMLFormElement>('#explore-filters-panel')).not.toBeNull();
    });

    const panel = host.querySelector<HTMLFormElement>('#explore-filters-panel');
    await act(async () => {
      panel?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    });
    await waitFor(() => {
      expect(host.querySelector('#explore-filters-panel')).toBeNull();
      expect(trigger?.getAttribute('aria-expanded')).toBe('false');
      expect(document.activeElement).toBe(trigger);
    });
  });

  it('searches sets on the server with a debounced query', async () => {
    const { requests } = installFetch({
      sets: [{ id: 12, name: 'Modern Horizons 3', code: 'MH3' }],
    });
    await render('/explore?filters=open');
    await waitFor(() => {
      expect(getField(host, 'Set')).toBeDefined();
    });

    const input = getField<HTMLInputElement>(host, 'Set');
    await act(async () => {
      input.focus();
    });
    await typeInto(input, 'modern');
    await waitFor(() => {
      const setRequest = requests
        .map((request) => new URL(request.url))
        .find(
          (url) =>
            url.pathname.endsWith('/sets') && url.searchParams.get('q') === 'modern',
        );
      expect(setRequest).toBeDefined();
      expect(setRequest?.searchParams.get('pageSize')).toBe('20');
    });
  });

  it('restores the scroll offset when the URL matches', async () => {
    installFetch();
    const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    window.sessionStorage.setItem(
      'mtg.explore.scroll',
      JSON.stringify({ url: '/explore?name=bolt', y: 240 }),
    );

    await render('/explore?name=bolt');
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 240);
      expect(window.sessionStorage.getItem('mtg.explore.scroll')).toBeNull();
    });
  });

  it('shows a clear empty state when nothing matches', async () => {
    installFetch({ cards: [], total: 0 });
    await render('/explore?name=zzzz');
    await waitFor(() => {
      expect(host.textContent).toContain('No cards match');
      expect(host.textContent).toContain('Clear filters');
    });
  });

  it('shows the error state with a retry action', async () => {
    const fetchMock = vi.fn(async () => json({ error: 'BOOM' }, 500));
    vi.stubGlobal('fetch', fetchMock);

    await render('/explore');
    await waitFor(() => {
      expect(host.querySelector('[role="alert"]')).not.toBeNull();
      expect(host.textContent).toContain('Retry');
    });
  });

  it('shows card-shaped loading skeletons while the search is in flight', async () => {
    let release: () => void = () => undefined;
    const pending = new Promise<void>((resolve) => {
      release = resolve;
    });
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => {
        await pending;
        return json({ cards: [], total_count: 0, page_info: PAGE_INFO });
      }),
    );

    await render('/explore');
    await waitFor(() => {
      expect(host.textContent).toContain('Loading the catalogue');
      expect(getByTestId(host, 'results-skeleton')).toBeDefined();
    });

    release();
    await waitFor(() => {
      expect(host.textContent).toContain('No cards match');
      expect(queryByTestId(host, 'results-skeleton')).toBeNull();
    });
  });
});
