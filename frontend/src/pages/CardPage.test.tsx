import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  deferred,
  getByRole,
  getButton,
  json,
  queryByTestId,
  toRequest,
  typeInto,
  waitFor,
} from '../test/helpers';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' } as
    | { id: number; username: string; name: string; email: string }
    | null,
}));

vi.mock('../session/SessionProvider', () => ({
  useSession: () => session,
}));

const CARD = {
  id: 1,
  oracle_id: 'oracle-bolt',
  card_name: 'Lightning Bolt',
  mana_cost: '{R}',
  cmc: 1,
  color_identity: 'R',
  type_line: 'Instant',
  card_type: 'Instant',
  rarity: 'rare',
  card_text: 'Lightning Bolt deals 3 damage to any target.',
  flavor_text: 'The sparkmage never misses.',
  image_url: 'https://img.test/bolt.jpg',
  layout: 'normal',
  language: 'en',
  set_name: 'Masters',
  set_code: 'MST',
  card_set: 5,
  collector_number: '117',
  released_at: '2022-07-08',
  foil: false,
  game_changer: false,
  promo: false,
  variation: false,
  card_faces: [],
};

const LEGALITIES = [
  { format_id: 1, format_name: 'Vintage', status: 'restricted' },
  { format_id: 2, format_name: 'Standard', status: 'legal' },
  { format_id: 3, format_name: 'Legacy', status: 'banned' },
  { format_id: 4, format_name: 'Modern', status: 'not_legal' },
];

const RULINGS = [
  {
    published_at: '2022-07-08',
    source: 'wotc',
    comment: 'Bolt can target any target, including a player.',
  },
  {
    published_at: '2020-01-01',
    source: 'scryfall',
    comment: 'If the target is illegal, the spell does not resolve.',
  },
];

const PRINTINGS = {
  items: [
    {
      id: 1,
      set_id: 5,
      set_name: 'Masters',
      set_code: 'MST',
      collector_number: '117',
      released_at: '2022-07-08',
      rarity: 'rare',
      image_url: 'https://img.test/bolt.jpg',
      is_current: true,
      layout: 'normal',
    },
    {
      id: 2,
      set_id: 6,
      set_name: 'New Set',
      set_code: 'NEW',
      collector_number: '2',
      released_at: '2024-01-01',
      rarity: 'uncommon',
      image_url: 'https://img.test/bolt-new.jpg',
      is_current: false,
      layout: 'normal',
    },
  ],
  total_count: 2,
  page_info: {
    current_page: 0,
    page_size: 24,
    total_pages: 1,
    has_next_page: false,
    has_previous_page: false,
  },
};

const DECK = {
  id: 10,
  user_id: 1,
  deck_name: 'Mono Red',
  format: 1,
  is_private: true,
  status: 'draft',
  description: '',
  commander_card_ids: [],
  main_board: [
    {
      card_id: 1,
      quantity: 2,
      section: 'main',
      finish: 'nonfoil',
      card_name: 'Lightning Bolt',
      mana_cost: '{R}',
      cmc: 1,
      type_line: 'Instant',
    },
  ],
  side_board: [],
  maybe_board: [],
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

function LocationProbe() {
  const location = useLocation();
  return (
    <output data-testid="location">
      {location.pathname}
      {location.search}
    </output>
  );
}

async function renderCard(path = '/cards/1') {
  const { CardPage } = await import('./CardPage');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[path]}>
          <LocationProbe />
          <Routes>
            <Route path="/cards/:id" element={<CardPage />} />
            <Route path="/" element={<p>Home marker</p>} />
            <Route path="/explore" element={<p>Explore marker</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

function installCardFetch(
  overrides: Partial<{
    card: (id: number) => Response | Promise<Response>;
    legalities: () => Response | Promise<Response>;
    rulings: () => Response | Promise<Response>;
    printings: (url: URL) => Response | Promise<Response>;
    tags: () => Response | Promise<Response>;
  }> = {},
) {
  const requests: Request[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    requests.push(request);
    const url = new URL(request.url);
    const pathname = url.pathname;
    if (/\/cards\/\d+\/legalities$/.test(pathname)) {
      return overrides.legalities ? overrides.legalities() : json(LEGALITIES);
    }
    if (/\/cards\/\d+\/tags$/.test(pathname)) {
      return overrides.tags ? overrides.tags() : json([]);
    }
    if (/\/cards\/\d+\/rulings$/.test(pathname)) {
      return overrides.rulings ? overrides.rulings() : json(RULINGS);
    }
    if (/\/cards\/\d+\/printings$/.test(pathname)) {
      if (overrides.printings) return overrides.printings(url);
      const id = Number(pathname.split('/').slice(-2)[0]);
      if (id === 2) {
        return json({
          ...PRINTINGS,
          items: [
            {
              ...PRINTINGS.items[1],
              is_current: true,
            },
          ],
        });
      }
      return json(PRINTINGS);
    }
    if (/\/cards\/\d+$/.test(pathname)) {
      const id = Number(pathname.split('/').pop());
      if (overrides.card) return overrides.card(id);
      if (id === 2) {
        return json({
          ...CARD,
          id: 2,
          set_name: 'New Set',
          set_code: 'NEW',
          collector_number: '2',
          released_at: '2024-01-01',
          rarity: 'uncommon',
          image_url: 'https://img.test/bolt-new.jpg',
        });
      }
      return json(CARD);
    }
    if (pathname.endsWith('/decks/summaries')) {
      return json({
        decks: [DECK],
        total_count: 1,
        page_info: {
          current_page: 0,
          page_size: 100,
          total_pages: 1,
          has_next_page: false,
          has_previous_page: false,
        },
      });
    }
    if (pathname.endsWith('/decks/10/cards') && request.method === 'POST') {
      return json({
        ...DECK,
        deck_contents: [
          ...DECK.main_board,
          {
            card_id: 1,
            quantity: 3,
            section: 'sideboard',
            finish: 'nonfoil',
            card_name: 'Lightning Bolt',
          },
        ],
      });
    }
    if (pathname.endsWith('/decks/10')) return json(DECK);
    return json({});
  });
  vi.stubGlobal('fetch', fetchMock);
  return { fetchMock, requests };
}

function sectionByHeading(text: string): HTMLElement {
  const heading = Array.from(host.querySelectorAll('h2')).find(
    (candidate) => candidate.textContent === text,
  );
  const section = heading?.closest('section');
  if (!section) throw new Error(`No section heading: ${text}`);
  return section;
}

describe('CardPage', () => {
  it('shows a loading skeleton while the card is in flight', async () => {
    const pending = deferred<Response>();
    installCardFetch({ card: () => pending.promise });

    await renderCard();
    await waitFor(() => {
      expect(host.textContent).toContain('Loading card…');
      expect(host.querySelector('[aria-busy="true"]')).not.toBeNull();
      expect(host.textContent).not.toContain('Lightning Bolt');
    });

    pending.resolve(json(CARD));
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
    });
  });

  it('renders the card, legalities, domain sections and rulings tabs', async () => {
    installCardFetch();

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.textContent).toContain('Lightning Bolt deals 3 damage to any target.');
      expect(host.textContent).toContain('Instant');
      expect(host.textContent).toContain('Rare');
      expect(host.textContent).toContain('Masters');
      expect(host.textContent).toContain('#117');
      expect(document.title).toBe('Lightning Bolt · MTG Deckbuilder');
    });

    const legalities = sectionByHeading('Legalities');
    await waitFor(() => {
      const items = Array.from(legalities.querySelectorAll('li')).map((li) => li.textContent);
      expect(items).toEqual([
        'Standard✓ Legal',
        'Vintage◆ Restricted',
        'Legacy! Banned',
        'Modern⊘ Not legal',
      ]);
    });

    const printings = sectionByHeading('Printings');
    expect(printings.textContent).toContain('2 printings');
    expect(printings.textContent).toContain('Current');

    const tabs = host.querySelectorAll<HTMLButtonElement>('[role="tab"]');
    expect(Array.from(tabs).map((tab) => tab.textContent)).toEqual(['Card', 'Rulings2']);
    await click(tabs[1]);
    await waitFor(() => {
      expect(host.textContent).toContain('Bolt can target any target, including a player.');
      expect(host.textContent).toContain('wotc');
    });

    await act(async () => {
      tabs[1]?.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true }));
    });
    await waitFor(() => {
      expect(tabs[0]?.getAttribute('aria-selected')).toBe('true');
    });
  });

  it('renders compact multicolor identity as named mana symbols', async () => {
    installCardFetch({
      card: () => json({ ...CARD, color_identity: 'BR' }),
    });

    await renderCard();
    await waitFor(() => {
      const identity = host.querySelector('[role="img"][aria-label="black, red"]');
      expect(identity).not.toBeNull();
      expect(identity?.querySelectorAll('img')).toHaveLength(2);
    });
  });

  it('filters printings on the server and swaps printing in place', async () => {
    const { requests } = installCardFetch();

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.textContent).toContain('View all 2 printings');
    });

    await click(getButton(host, 'View all 2 printings'));
    const picker = await waitForPicker(host);
    expect(picker).not.toBeNull();

    const search = getByRole<HTMLInputElement>(host, 'searchbox', 'Search printings');
    await typeInto(search, 'new');
    await waitFor(() => {
      const request = requests.find(
        (candidate) =>
          new URL(candidate.url).pathname.endsWith('/cards/1/printings') &&
          new URL(candidate.url).searchParams.get('q') === 'new',
      );
      expect(
        request,
        `requests: ${requests.map((item) => item.url).join(', ')} input=${search.value}`,
      ).toBeDefined();
    });

    await waitFor(() => {
      expect(picker.textContent).toContain('New Set');
    });
    const tile = getButton(picker, /NEW · #2/);
    await click(tile);

    await waitFor(() => {
      expect(queryByTestId(host, 'location')?.textContent).toBe('/cards/2');
      expect(host.textContent).toContain('Now showing New Set · NEW · #2');
      expect(host.textContent).toContain('New Set · NEW · #2');
    });
    expect(
      requests.some((request) => new URL(request.url).pathname.endsWith('/cards/2')),
    ).toBe(true);
  });

  it('adds a card to a draft deck with section, quantity and confirmation toast', async () => {
    const bodies: unknown[] = [];
    const { requests } = installCardFetch();
    const originalFetch = globalThis.fetch;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/decks/10/cards') && request.method === 'POST') {
          bodies.push(JSON.parse(await request.text()));
        }
        return originalFetch(input, init);
      }),
    );

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(getButton(host, 'Add to deck')).toBeDefined();
    });

    await click(getButton(host, 'Add to deck'));
    await waitFor(() => {
      expect(host.textContent).toContain('1 copy will be added to “Mono Red” · Main.');
      expect(host.textContent).toContain('You already have 2 copies of this printing in “Mono Red”.');
    });

    await click(getButton(host, 'Sideboard'));
    await click(getButton(document.body, 'Add one copy'));
    await click(getButton(document.body, 'Add one copy'));
    await waitFor(() => {
      expect(host.textContent).toContain('3 copies will be added to “Mono Red” · Sideboard.');
    });

    await click(getByRole<HTMLButtonElement>(host, 'button', 'Add to deck'));
    await waitFor(() => {
      expect(bodies[0]).toEqual({
        card_id: 1,
        quantity: 3,
        section: 'sideboard',
        finish: 'nonfoil',
      });
      expect(document.body.textContent).toContain(
        'Added 3 copies of Lightning Bolt to “Mono Red”.',
      );
    });
    expect(
      requests.some((request) => new URL(request.url).pathname.endsWith('/decks/10')),
    ).toBe(true);
  });

  it('asks anonymous visitors to sign in before adding to a deck', async () => {
    session.status = 'anonymous';
    session.user = null;
    installCardFetch();

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.textContent).toContain('Sign in to add this card to a deck.');
    });
    const link = getByRole<HTMLAnchorElement>(host, 'link', 'Sign in');
    expect(link.getAttribute('href')).toBe('/login');
  });

  it('shows a 404 state for a missing card and a retry state for other errors', async () => {
    installCardFetch({
      card: () => json({ error: 'CARD_NOT_FOUND', code: 'CARD_NOT_FOUND' }, 404),
    });
    await renderCard();
    await waitFor(() => {
      expect(host.textContent).toContain('Card not found');
      expect(host.querySelector('a[href="/explore"]')).not.toBeNull();
    });

    act(() => root.unmount());
    host.remove();
    host = document.createElement('div');
    document.body.append(host);
    root = createRoot(host);

    let attempts = 0;
    installCardFetch({
      card: (id) => {
        attempts += 1;
        if (attempts === 1) return json({ error: 'INTERNAL_SERVER_ERROR' }, 500);
        return json({ ...CARD, id });
      },
    });
    await renderCard();
    await waitFor(() => {
      expect(host.textContent).toContain('Could not load the card');
      expect(getByRole(host, 'alert')).toBeDefined();
    });
    await click(getButton(host, 'Retry'));
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
    });
  });

  it('recovers from a rulings load error and surfaces a printings load error', async () => {
    let rulingsAttempts = 0;
    installCardFetch({
      rulings: () => {
        rulingsAttempts += 1;
        return rulingsAttempts === 1 ? json({ error: 'BOOM' }, 500) : json(RULINGS);
      },
      printings: () => json({ error: 'BOOM' }, 500),
    });

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.textContent).toContain('Could not load rulings.');
      expect(host.querySelectorAll('[role="alert"]').length).toBeGreaterThanOrEqual(2);
    });
    const retry = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Retry',
    );
    expect(retry).toBeDefined();
    await click(retry);
    await waitFor(() => {
      expect(host.textContent).not.toContain('Could not load rulings.');
      expect(host.querySelectorAll('[role="tab"]')).toHaveLength(2);
    });
  });

  it('shows the top five public tags, expands the rest and hides internal fields', async () => {
    installCardFetch({
      tags: () =>
        json([
          { tag_id: 't-1', key: 'ramp', label: 'Ramp', intensity: 'weak' },
          {
            tag_id: 't-2',
            key: 'draw',
            label: 'Draw cards',
            intensity: 'strong',
            confidence: 'low',
            source: 'ai_text',
            evidence: 'secret-tagger-evidence',
            vocabulary_version: 9,
          },
          { tag_id: 't-3', key: 'removal', label: 'Removal', intensity: 'medium' },
          { tag_id: 't-4', key: 'mill', label: 'Mill', intensity: 'medium' },
          { tag_id: 't-5', key: 'burn', label: 'Burn', intensity: 'strong' },
          { tag_id: 't-6', key: 'counter', label: 'Counter', intensity: 'weak' },
          { tag_id: 't-7', key: 'token', label: 'Tokens', intensity: 'medium' },
        ]),
    });

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      const tags = host.querySelectorAll('[data-testid="card-tag-item"]');
      expect(tags).toHaveLength(5);
      expect(Array.from(tags).map((tag) => tag.getAttribute('data-tag-key'))).toEqual([
        'burn',
        'draw',
        'mill',
        'removal',
        'token',
      ]);
      expect(host.textContent).toContain('Draw cards');
      expect(host.textContent).toContain('Strong');
      expect(host.textContent).not.toContain('Counter');
      expect(host.textContent).not.toContain('Ramp');
      expect(host.textContent).not.toContain('secret-tagger-evidence');
      expect(host.textContent).not.toContain('ai_text');
      expect(host.textContent).not.toContain('Vocabulary version');
    });

    const toggle = getButton(host, 'View all');
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    await click(toggle);
    await waitFor(() => {
      expect(host.querySelectorAll('[data-testid="card-tag-item"]')).toHaveLength(7);
      expect(host.textContent).toContain('Counter');
      expect(host.textContent).toContain('Ramp');
      expect(getButton(host, 'Show fewer').getAttribute('aria-expanded')).toBe('true');
    });
    await click(getButton(host, 'Show fewer'));
    await waitFor(() => {
      expect(host.querySelectorAll('[data-testid="card-tag-item"]')).toHaveLength(5);
      expect(host.textContent).not.toContain('Counter');
    });
  });

  it('shows the canonical English tag label in every UI language', async () => {
    installCardFetch({
      tags: () =>
        json([
          { tag_id: 't-2', key: 'draw', label: 'Draw cards', intensity: 'strong' },
        ]),
    });
    await i18n.changeLanguage('es');

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.textContent).toContain('Draw cards');
      expect(host.textContent).toContain('Fuerte');
      expect(host.textContent).not.toContain('Robar cartas');
    });
    expect(host.querySelector('[data-tag-key="draw"]')).not.toBeNull();

    await act(async () => {
      await i18n.changeLanguage('en');
    });
    await waitFor(() => {
      expect(host.textContent).toContain('Draw cards');
      expect(host.textContent).toContain('Strong');
      expect(host.textContent).not.toContain('Robar cartas');
    });
    expect(host.querySelector('[data-tag-key="draw"]')).not.toBeNull();
  });

  it('renders a tag loading state and omits the block when there are no tags', async () => {
    const pending = deferred<Response>();
    const { requests } = installCardFetch({ tags: () => pending.promise });

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.querySelector('[data-testid="card-tags-loading"]')).not.toBeNull();
      expect(host.textContent).toContain('Loading card tags…');
    });
    pending.resolve(json([]));
    await waitFor(() => {
      expect(host.querySelector('[data-testid="card-tags-loading"]')).toBeNull();
      expect(host.querySelector('[data-testid="card-tags"]')).toBeNull();
      expect(host.querySelector('[data-testid="card-tags-error"]')).toBeNull();
    });
    expect(
      requests.some((request) => new URL(request.url).pathname.endsWith('/cards/1/tags')),
    ).toBe(true);
  });

  it('keeps the card usable when tags fail and retries independently', async () => {
    let fail = true;
    let attempts = 0;
    installCardFetch({
      tags: () => {
        attempts += 1;
        if (fail) return json({ error: 'INTERNAL_SERVER_ERROR' }, 500);
        return json([
          {
            tag_id: 't-2',
            key: 'draw',
            label: 'Draw cards',
            intensity: 'medium',
          },
        ]);
      },
    });

    await renderCard();
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
      expect(host.textContent).toContain('Lightning Bolt deals 3 damage to any target.');
      expect(host.querySelector('[data-testid="card-tags-error"]')?.textContent).toContain(
        'Could not load tags.',
      );
    });

    const attemptsBeforeRetry = attempts;
    fail = false;
    const errorSection = host.querySelector('[data-testid="card-tags-error"]');
    const retry = Array.from(errorSection?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Retry',
    );
    await click(retry);
    await waitFor(() => {
      expect(host.querySelector('[data-testid="card-tags-error"]')).toBeNull();
      expect(host.textContent).toContain('Draw cards');
      expect(attempts).toBeGreaterThan(attemptsBeforeRetry);
    });
  });

  it('shows not found for a non-numeric id and navigates back home on direct entry', async () => {
    installCardFetch();
    await renderCard('/cards/not-a-number');
    await waitFor(() => {
      expect(host.textContent).toContain('Card not found');
    });

    act(() => root.unmount());
    host.remove();
    host = document.createElement('div');
    document.body.append(host);
    root = createRoot(host);
    const { requests } = installCardFetch();
    await renderCard('/cards/1');
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Lightning Bolt');
    });
    expect(requests.length).toBeGreaterThan(0);
    await click(getButton(host, 'Back'));
    await waitFor(() => {
      expect(queryByTestId(host, 'location')?.textContent).toBe('/');
      expect(host.textContent).toContain('Home marker');
    });
  });
});

async function waitForPicker(container: HTMLElement): Promise<HTMLElement> {
  await waitFor(() => {
    expect(container.textContent).toContain('Search printings');
  });
  const label = Array.from(container.querySelectorAll('label')).find(
    (candidate) => candidate.textContent?.includes('Search printings'),
  );
  const picker = label?.closest<HTMLElement>('div[id]');
  if (!picker) throw new Error('Printings picker did not open');
  return picker;
}
