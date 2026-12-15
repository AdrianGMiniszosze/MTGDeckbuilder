import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' } as
    | { id: number; username: string; name: string; email: string; role?: string }
    | null,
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

const FORMATS = [
  { id: 1, format_name: 'Standard', description: null },
  { id: 2, format_name: 'Commander', description: null, requires_commander: true },
];

function card(overrides: Record<string, unknown>) {
  return {
    card_id: 1,
    quantity: 1,
    section: 'main',
    card_name: 'Card',
    type_line: 'Instant',
    mana_cost: '{1}{U}',
    cmc: 2,
    set_code: 'TST',
    ...overrides,
  };
}

function completeDeck(overrides: Record<string, unknown> = {}) {
  return {
    id: 10,
    user_id: 1,
    deck_name: 'Mono Red',
    format: 1,
    is_private: true,
    status: 'draft',
    description: 'A fast deck.',
    last_modification: '2026-12-09T10:00:00',
    commander_card_ids: [],
    main_board: [
      card({
        card_id: 1,
        quantity: 4,
        card_name: 'Goblin Guide',
        type_line: 'Creature — Goblin Scout',
        mana_cost: '{R}',
        cmc: 1,
        image_url: 'https://img.test/goblin.jpg',
      }),
      card({
        card_id: 2,
        quantity: 4,
        card_name: 'Lightning Bolt',
        type_line: 'Instant',
        mana_cost: '{R}',
        cmc: 1,
        image_url: 'https://img.test/bolt.jpg',
      }),
      card({
        card_id: 3,
        quantity: 20,
        card_name: 'Mountain',
        type_line: 'Basic Land — Mountain',
        mana_cost: null,
        cmc: 0,
        image_url: 'https://img.test/mountain.jpg',
      }),
    ],
    side_board: [
      card({
        card_id: 4,
        quantity: 2,
        section: 'sideboard',
        card_name: 'Red Elemental Blast',
        type_line: 'Instant',
        mana_cost: '{R}',
        cmc: 1,
      }),
    ],
    maybe_board: [],
    ...overrides,
  };
}

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'authenticated';
  session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' };
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '');
  };
  HTMLDialogElement.prototype.close = function close() {
    this.removeAttribute('open');
  };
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

function stubFetch(deck: () => Response) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const request = toRequest(input);
    const pathname = new URL(request.url).pathname;
    if (pathname.endsWith('/formats')) return json(FORMATS);
    if (pathname.endsWith('/folders')) return json([]);
    if (pathname.endsWith('/decks/10')) return deck();
    return json({});
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

async function render() {
  const { DeckPage } = await import('./DeckPage');
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/decks/10']}>
          <Routes>
            <Route path="/decks/:id" element={<DeckPage />} />
          </Routes>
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

describe('DeckPage', () => {
  it('renders the deck header, stats and grouped list', async () => {
    stubFetch(() => json(completeDeck()));

    await render();
    await settle();

    expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    expect(host.textContent).toContain('Standard');
    expect(host.textContent).toContain('28 cards');
    expect(host.textContent).toContain('Average mana cost 1.00');
    expect(host.textContent).toContain('Average converted mana cost');

    const statsButton = host.querySelector<HTMLButtonElement>(
      'button[aria-controls="deck-stats-panel"]',
    );
    expect(statsButton?.getAttribute('aria-expanded')).toBe('false');
    await act(async () => {
      statsButton?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    });
    const panel = host.querySelector('#deck-stats-panel');
    expect(panel?.textContent).toContain('Creatures');
    expect(panel?.textContent).toContain('Instants');
    expect(panel?.textContent).toContain('Lands');
    expect(panel?.textContent).toContain('Mana curve');
    expect(host.textContent).toContain('Creatures');
    expect(host.textContent).toContain('Goblin Guide');
    expect(host.textContent).toContain('Lightning Bolt');
    expect(host.textContent).toContain('Sideboard');
    expect(host.textContent).toContain('Red Elemental Blast');
    expect(host.textContent).toContain('Description');
    expect(host.querySelector('a[href="/cards/2"]')).not.toBeNull();
  });

  it('keeps the sideboard column when it is empty', async () => {
    stubFetch(() => json(completeDeck({ side_board: [], maybe_board: [] })));

    await render();
    await settle();

    expect(host.textContent).toContain('Sideboard (0)');
    expect(host.textContent).toContain('No cards.');
  });

  it('marks the header and the offending row when the deck has issues', async () => {
    stubFetch(() =>
      json(
        completeDeck({
          validation_status: 'illegal',
          issue_count: { errors: 1, warnings: 0 },
          issues: [
            {
              severity: 'error',
              code: 'MAX_COPIES_EXCEEDED',
              message: 'Too many copies.',
              card_id: 1,
              section: 'main',
            },
          ],
        }),
      ),
    );

    await render();
    await settle();

    expect(host.querySelector('[class*="issueBadge"]')).not.toBeNull();
    expect(host.querySelector('[class*="rowWarning"]')).not.toBeNull();
    expect(host.textContent).toContain('Legality issues (1)');
  });

  it('asks for a commander before showing the editor on a new Commander deck', async () => {
    stubFetch(() =>
      json(
        completeDeck({
          format: 2,
          commander_card_ids: [],
          main_board: [],
          side_board: [],
          maybe_board: [],
        }),
      ),
    );

    await render();
    await settle();

    expect(host.textContent).toContain('First step: choose your commander');
    const chooseButtons = Array.from(host.querySelectorAll('button')).filter(
      (button) => button.textContent === 'Choose commander',
    );
    expect(chooseButtons).toHaveLength(1);
    expect(host.textContent).not.toContain('Add cards');
    expect(host.textContent).not.toContain('Submit for review');
  });

  it('adds the chosen commander and saves it', async () => {
    const empty = completeDeck({
      format: 2,
      commander_card_ids: [],
      main_board: [],
      side_board: [],
      maybe_board: [],
    });
    const captured: Array<{ commander_card_ids?: number[] }> = [];
    const searchUrls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/cards/search')) {
          searchUrls.push(request.url);
          return json({
            cards: [
              {
                id: 99,
                card_name: 'Krenko, Mob Boss',
                type_line: 'Legendary Creature — Goblin',
                mana_cost: '{2}{R}{R}',
                image_url: 'https://img.test/krenko.jpg',
                layout: 'normal',
              },
            ],
          });
        }
        if (pathname.endsWith('/decks/10/cards')) return json(empty);
        if (pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json({ ...empty, commander_card_ids: [99] });
        }
        if (pathname.endsWith('/decks/10')) return json(empty);
        return json({});
      }),
    );

    await render();
    await settle();

    const choose = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Choose commander',
    );
    await act(async () => choose?.click());
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const input = dialog?.querySelector<HTMLInputElement>('input[type="search"]');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(input, 'krenko');
      input?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 400));
    });
    await settle();

    const result = Array.from(dialog?.querySelectorAll('button') ?? []).find((button) =>
      button.textContent?.includes('Krenko, Mob Boss'),
    );
    vi.stubGlobal('matchMedia', () => ({ matches: true }));
    await act(async () => {
      result?.dispatchEvent(
        new MouseEvent('mouseover', { bubbles: true, clientX: 120, clientY: 120 }),
      );
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 320));
    });
    expect(dialog?.querySelector('[class*="preview"]')).not.toBeNull();

    await act(async () => result?.click());
    const save = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Save commander',
    );
    await act(async () => save?.click());
    await settle();

    expect(captured[0]?.commander_card_ids).toEqual([99]);
    expect(searchUrls[0]).toContain('commander_only=true');
  });

  it('replaces the commander when the next card cannot partner', async () => {
    const empty = completeDeck({
      format: 2,
      commander_card_ids: [],
      main_board: [],
      side_board: [],
      maybe_board: [],
    });
    const captured: Array<{ commander_card_ids?: number[] }> = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/cards/search')) {
          return json({
            cards: [
              {
                id: 99,
                card_name: 'Krenko, Mob Boss',
                type_line: 'Legendary Creature — Goblin Warrior',
                card_text: 'Other Goblins get +1/+1.',
                image_url: 'https://img.test/krenko.jpg',
                layout: 'normal',
              },
              {
                id: 100,
                card_name: 'Krenko, Tin Street Kingpin',
                type_line: 'Legendary Creature — Goblin',
                card_text: 'Whenever Krenko attacks, create a Goblin.',
                image_url: 'https://img.test/kingpin.jpg',
                layout: 'normal',
              },
            ],
          });
        }
        if (pathname.endsWith('/decks/10/cards')) return json(empty);
        if (pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json({ ...empty, commander_card_ids: [100], deck_contents: [] });
        }
        if (pathname.endsWith('/decks/10')) return json(empty);
        return json({});
      }),
    );

    await render();
    await settle();
    await act(async () =>
      Array.from(host.querySelectorAll('button'))
        .find((button) => button.textContent === 'Choose commander')
        ?.click(),
    );
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const input = dialog?.querySelector<HTMLInputElement>('input[type="search"]');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(input, 'krenko');
      input?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 400));
    });
    await settle();

    const results = Array.from(dialog?.querySelectorAll('button') ?? []);
    await act(async () =>
      results.find((button) => button.textContent?.includes('Krenko, Mob Boss'))?.click(),
    );
    await settle();
    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent?.includes('Krenko, Tin Street Kingpin'))
        ?.click(),
    );
    await settle();

    const chips = dialog?.querySelectorAll('button[class*="chip"]');
    expect(chips).toHaveLength(1);
    expect(chips?.[0]?.textContent).toContain('Krenko, Tin Street Kingpin');

    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent === 'Save commander')
        ?.click(),
    );
    await settle();

    expect(captured[0]?.commander_card_ids).toEqual([100]);
  });

  it('pairs two partner commanders', async () => {
    const empty = completeDeck({
      format: 2,
      commander_card_ids: [],
      main_board: [],
      side_board: [],
      maybe_board: [],
    });
    const captured: Array<{ commander_card_ids?: number[] }> = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/cards/search')) {
          return json({
            cards: [
              {
                id: 99,
                card_name: 'Krenko, Mob Boss',
                type_line: 'Legendary Creature — Goblin Warrior',
                card_text: 'Partner (You can have two commanders if both have partner.)',
                image_url: 'https://img.test/krenko.jpg',
                layout: 'normal',
              },
              {
                id: 100,
                card_name: 'Sakashima of a Thousand Faces',
                type_line: 'Legendary Creature — Human Rogue',
                card_text: 'Partner (You can have two commanders if both have partner.)',
                image_url: 'https://img.test/sakashima.jpg',
                layout: 'normal',
              },
            ],
          });
        }
        if (pathname.endsWith('/decks/10/cards')) return json(empty);
        if (pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json({ ...empty, commander_card_ids: [99, 100], deck_contents: [] });
        }
        if (pathname.endsWith('/decks/10')) return json(empty);
        return json({});
      }),
    );

    await render();
    await settle();
    await act(async () =>
      Array.from(host.querySelectorAll('button'))
        .find((button) => button.textContent === 'Choose commander')
        ?.click(),
    );
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const input = dialog?.querySelector<HTMLInputElement>('input[type="search"]');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(input, 'partner');
      input?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 400));
    });
    await settle();

    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent?.includes('Krenko, Mob Boss'))
        ?.click(),
    );
    await settle();
    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent === 'Add partner')
        ?.click(),
    );
    await settle();
    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent?.includes('Sakashima'))
        ?.click(),
    );
    await settle();

    expect(dialog?.querySelectorAll('button[class*="chip"]')).toHaveLength(2);

    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent === 'Save commander')
        ?.click(),
    );
    await settle();

    expect(captured[0]?.commander_card_ids).toEqual([99, 100]);
  });

  it('changes the printing of a deck row and keeps quantity and section', async () => {
    const deck = completeDeck({
      main_board: [
        card({
          card_id: 1,
          quantity: 3,
          card_name: 'Goblin Guide',
          type_line: 'Creature — Goblin Scout',
          mana_cost: '{R}',
          cmc: 1,
          image_url: 'https://img.test/goblin.jpg',
        }),
      ],
      side_board: [],
      maybe_board: [],
    });
    const detail = {
      id: 1,
      oracle_id: '11111111-1111-1111-1111-111111111111',
      card_name: 'Goblin Guide',
      type_line: 'Creature — Goblin Scout',
      card_type: 'Creature',
      card_text: 'Haste.',
      mana_cost: '{R}',
      cmc: 1,
      rarity: 'rare',
      image_url: 'https://img.test/goblin.jpg',
      language: 'en',
      layout: 'normal',
      set_name: 'Old Set',
      set_code: 'OLD',
      collector_number: '1',
      card_faces: [],
    };
    const captured: Array<{ deck_contents?: unknown[] }> = [];

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/cards/1/printings')) {
          return json({
            items: [
              {
                id: 2,
                set_name: 'New Set',
                set_code: 'NEW',
                collector_number: '2',
                rarity: 'rare',
                image_url: 'https://img.test/goblin-new.jpg',
                layout: 'normal',
              },
            ],
            total_count: 2,
            page_info: {},
          });
        }
        if (pathname.endsWith('/cards/1')) return json(detail);
        if (pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json({
            ...deck,
            deck_contents: [
              {
                card_id: 2,
                quantity: 3,
                section: 'main',
                finish: 'nonfoil',
                card_name: 'Goblin Guide',
              },
            ],
          });
        }
        if (pathname.endsWith('/decks/10')) return json(deck);
        return json({});
      }),
    );

    await render();
    await settle();

    const actions = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Actions for Goblin Guide"]',
    );
    expect(actions).not.toBeNull();
    await act(async () => actions?.click());
    await settle();

    const change = Array.from(document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]')).find(
      (button) => button.textContent === 'Change printing',
    );
    expect(change).toBeDefined();
    await act(async () => change?.click());
    await settle();

    const dialog = host.querySelector('dialog[open]');
    expect(dialog?.textContent).toContain('Change printing of Goblin Guide');
    const tile = Array.from(dialog?.querySelectorAll('button') ?? []).find((button) =>
      button.title.includes('New Set'),
    );
    expect(tile).toBeDefined();
    await act(async () => tile?.click());
    await settle();

    expect(captured[0]?.deck_contents).toEqual([
      { card_id: 2, quantity: 3, section: 'main', finish: 'nonfoil' },
    ]);
  });

  it('moves a card to another board from the row menu', async () => {
    const deck = completeDeck();
    const captured: Array<{
      deck_contents?: Array<{
        card_id: number;
        quantity: number;
        section: string;
        finish: string;
      }>;
    }> = [];

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json(completeDeck());
        }
        if (pathname.endsWith('/decks/10')) return json(deck);
        return json({});
      }),
    );

    await render();
    await settle();

    const actions = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Actions for Goblin Guide"]',
    );
    expect(actions).not.toBeNull();
    await act(async () => actions?.click());
    await settle();

    const sideboard = Array.from(
      document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]'),
    ).find((button) => button.textContent === 'Sideboard');
    expect(sideboard).toBeDefined();
    await act(async () => sideboard?.click());
    await settle();

    const contents = captured[0]?.deck_contents ?? [];
    expect(contents).toContainEqual({
      card_id: 1,
      quantity: 4,
      section: 'sideboard',
      finish: 'nonfoil',
    });
    expect(contents.filter((row) => row.card_id === 1 && row.section === 'main')).toHaveLength(0);
  });

  it('keeps commanders in main and hides the sideboard in Commander', async () => {
    stubFetch(() => json(completeDeck({ format: 2, commander_card_ids: [1] })));

    await render();
    await settle();

    const commanderActions = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Actions for Goblin Guide"]',
    );
    await act(async () => commanderActions?.click());
    await settle();
    expect(document.body.textContent).toContain('The commander must stay in Main.');
    expect(document.body.textContent).not.toContain('Move to');
    await act(async () => commanderActions?.click());
    await settle();

    const otherActions = host.querySelector<HTMLButtonElement>(
      'button[aria-label="Actions for Lightning Bolt"]',
    );
    await act(async () => otherActions?.click());
    await settle();
    const items = Array.from(
      document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]'),
    ).map((button) => button.textContent);
    expect(items).toContain('Maybe');
    expect(items).not.toContain('Sideboard');
  });

  it('exports the deck list from the header dialog', async () => {
    stubFetch(() => json(completeDeck()));

    await render();
    await settle();

    const more = host.querySelector<HTMLButtonElement>(
      'button[aria-label="More actions"]',
    );
    expect(more).not.toBeNull();
    await act(async () => more?.click());
    await settle();

    const exportButton = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Export list',
    );
    expect(exportButton).not.toBeUndefined();
    await act(async () => exportButton?.click());
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const output = dialog?.querySelector('textarea');
    expect(output?.value).toContain('Maindeck');
    expect(output?.value).toContain('4 Goblin Guide');
    expect(output?.value).toContain('Sideboard');
    expect(output?.value).toContain('2 Red Elemental Blast');
  });

  it('previews and applies a list import into the current deck', async () => {
    const requests: Array<{ body: { text?: string; mode?: string; dry_run?: boolean } }> = [];
    const updated = completeDeck({
      main_board: [
        card({
          card_id: 2,
          quantity: 4,
          card_name: 'Lightning Bolt',
          type_line: 'Instant',
          mana_cost: '{R}',
          cmc: 1,
        }),
      ],
      side_board: [],
      maybe_board: [],
    });

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/10/import') && request.method === 'POST') {
          const body = JSON.parse(await request.text());
          requests.push({ body });
          return json({
            dry_run: body.dry_run,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [],
            ...(body.dry_run ? {} : { deck: updated }),
          });
        }
        if (pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await render();
    await settle();

    const more = host.querySelector<HTMLButtonElement>(
      'button[aria-label="More actions"]',
    );
    await act(async () => more?.click());
    await settle();
    const importItem = Array.from(document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]')).find(
      (button) => button.textContent === 'Import list',
    );
    expect(importItem).toBeDefined();
    await act(async () => importItem?.click());
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const textarea = dialog?.querySelector('textarea');
    const setter = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(textarea, '4 Lightning Bolt');
      textarea?.dispatchEvent(new Event('input', { bubbles: true }));
    });

    const preview = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Preview',
    );
    await act(async () => preview?.click());
    await settle();
    expect(dialog?.textContent).toContain('1 of 1 lines resolved');

    const apply = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Import',
    );
    expect(apply).not.toBeUndefined();
    await act(async () => apply?.click());
    await settle();

    expect(requests.map((request) => request.body)).toEqual([
      { text: '4 Lightning Bolt', mode: 'merge', dry_run: true },
      { text: '4 Lightning Bolt', mode: 'merge', dry_run: false },
    ]);
  });

  it('imports directly without preview when every line resolves', async () => {
    const requests: Array<{ dry_run?: boolean }> = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/10/import') && request.method === 'POST') {
          const body = JSON.parse(await request.text());
          requests.push(body);
          return json({
            dry_run: body.dry_run,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [],
            ...(body.dry_run ? {} : { deck: completeDeck() }),
          });
        }
        if (pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await render();
    await settle();
    const more = host.querySelector<HTMLButtonElement>('button[aria-label="More actions"]');
    await act(async () => more?.click());
    await settle();
    await act(async () =>
      Array.from(document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]'))
        .find((button) => button.textContent === 'Import list')
        ?.click(),
    );
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const textarea = dialog?.querySelector('textarea');
    const setter = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(textarea, '4 Lightning Bolt');
      textarea?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    const importButton = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Import',
    );
    expect(importButton).not.toBeUndefined();
    await act(async () => importButton?.click());
    await settle();

    expect(requests.map((request) => request.dry_run)).toEqual([true, false]);
  });

  it('blocks replacing when the preview has blocking issues', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/10/import')) {
          return json({
            dry_run: true,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [
              {
                line: 1,
                text: 'Commander',
                code: 'COMMANDERS_NOT_ALLOWED',
                message: 'Commanders are not allowed in this format.',
              },
            ],
            deck: null,
          });
        }
        if (pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await render();
    await settle();
    const more = host.querySelector<HTMLButtonElement>(
      'button[aria-label="More actions"]',
    );
    await act(async () => more?.click());
    await settle();
    await act(async () =>
      Array.from(document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]'))
        .find((button) => button.textContent === 'Import list')
        ?.click(),
    );
    await settle();

    const dialog = host.querySelector('dialog[open]');
    const replace = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Replace cards',
    );
    await act(async () => replace?.click());
    const textarea = dialog?.querySelector('textarea');
    const setter = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(textarea, '4 Missing Card');
      textarea?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () =>
      Array.from(dialog?.querySelectorAll('button') ?? [])
        .find((button) => button.textContent === 'Preview')
        ?.click(),
    );
    await settle();

    expect(dialog?.textContent).toContain('Fix the blocking issues before replacing.');
    expect(dialog?.textContent).toContain('This format does not allow commanders');
    const apply = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Import',
    ) as HTMLButtonElement | undefined;
    expect(apply?.disabled).toBe(true);
  });

  it('lets a reader copy a published deck to their library', async () => {
    const requests: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/10/duplicate') && request.method === 'POST') {
          requests.push(pathname);
          return json(
            { id: 77, user_id: 1, deck_name: 'Copy of Published', format: 1, status: 'draft' },
            201,
          );
        }
        if (pathname.endsWith('/decks/77')) {
          return json(completeDeck({ id: 77, user_id: 1, status: 'draft' }));
        }
        if (pathname.endsWith('/decks/10')) {
          return json(completeDeck({ user_id: 2, status: 'published' }));
        }
        return json({});
      }),
    );

    await render();
    await settle();

    const copy = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Copy to my library',
    );
    expect(copy).not.toBeUndefined();
    await act(async () => copy?.click());
    await settle();

    expect(requests[0]).toContain('/decks/10/duplicate');
  });

  it('puts the commander in its own first section', async () => {
    stubFetch(() =>
      json(
        completeDeck({
          format: 2,
          commander_card_ids: [1],
          main_board: [
            card({
              card_id: 1,
              quantity: 1,
              card_name: 'Goblin Guide',
              type_line: 'Creature — Goblin Scout',
              mana_cost: '{R}',
              cmc: 1,
              image_url: 'https://img.test/goblin.jpg',
            }),
            card({
              card_id: 2,
              quantity: 4,
              card_name: 'Lightning Bolt',
              type_line: 'Instant',
              mana_cost: '{R}',
              cmc: 1,
              image_url: 'https://img.test/bolt.jpg',
            }),
            card({
              card_id: 3,
              quantity: 20,
              card_name: 'Mountain',
              type_line: 'Basic Land — Mountain',
              mana_cost: null,
              cmc: 0,
              image_url: 'https://img.test/mountain.jpg',
            }),
          ],
        }),
      ),
    );

    await render();
    await settle();

    const headers = Array.from(host.querySelectorAll('section[class*="board"]')).map(
      (section) => section.querySelector('h2')?.textContent ?? '',
    );
    expect(headers[0]).toContain('Commander');
    expect(headers).toContain('Main (24)');
  });

  it('edits the description and format and clears commanders when leaving Commander', async () => {
    const deck = completeDeck({
      format: 2,
      commander_card_ids: [1],
      description: 'A fast deck.',
    });
    const captured: Array<{
      format?: number;
      description?: string;
      commander_card_ids?: number[];
    }> = [];

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json(
            completeDeck({
              format: 1,
              commander_card_ids: [],
              description: 'Updated description',
            }),
          );
        }
        if (pathname.endsWith('/decks/10')) return json(deck);
        return json({});
      }),
    );

    await render();
    await settle();

    const edit = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Edit',
    );
    expect(edit).not.toBeUndefined();
    await act(async () => edit?.click());
    await settle();

    const dialog = host.querySelector('dialog[open]');
    expect(dialog).not.toBeNull();

    const textarea = dialog?.querySelector('textarea');
    const textSetter = Object.getOwnPropertyDescriptor(
      HTMLTextAreaElement.prototype,
      'value',
    )?.set;
    await act(async () => {
      textSetter?.call(textarea, 'Updated description');
      textarea?.dispatchEvent(new Event('input', { bubbles: true }));
    });

    const formatSelect = dialog?.querySelector('select');
    await act(async () => {
      if (formatSelect) {
        formatSelect.value = '1';
        formatSelect.dispatchEvent(new Event('change', { bubbles: true }));
      }
    });

    const save = Array.from(dialog?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Save',
    );
    await act(async () => save?.click());
    await settle();

    expect(captured[0]?.description).toBe('Updated description');
    expect(captured[0]?.format).toBe(1);
    expect(captured[0]?.commander_card_ids).toEqual([]);
  });

  it('copies a share link for a published deck', async () => {
    stubFetch(() => json(completeDeck({ status: 'published' })));
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', {
      ...window.navigator,
      clipboard: { writeText },
      share: undefined,
    });

    await render();
    await settle();

    const share = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Share',
    );
    expect(share).not.toBeUndefined();
    await act(async () => share?.click());
    await settle();

    expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/decks/10`);
    expect(share?.textContent).toBe('Link copied');
  });

  it('makes a published deck read-only for its owner', async () => {
    stubFetch(() => json(completeDeck({ status: 'published' })));

    await render();
    await settle();

    const buttons = Array.from(host.querySelectorAll('button')).map((button) => button.textContent);
    expect(buttons).not.toContain('Edit');
    expect(buttons).not.toContain('Submit for review');
    expect(host.textContent).not.toContain('Add cards');
  });

  it('shows review actions but not edit to an admin who does not own the deck', async () => {
    session.user = {
      id: 2,
      username: 'reviewer',
      name: 'Reviewer',
      email: 'reviewer@example.com',
      role: 'ADMIN',
    };
    stubFetch(() => json(completeDeck({ user_id: 1, status: 'pending_review' })));

    await render();
    await settle();

    const buttons = Array.from(host.querySelectorAll('button')).map((button) => button.textContent);
    expect(buttons).toContain('Approve');
    expect(buttons).toContain('Reject');
    expect(buttons).not.toContain('Edit');
  });

  it('submits a draft for review and shows the pending state', async () => {
    const deck = completeDeck();
    const submitted = {
      ...deck,
      status: 'pending_review',
      submitted_at: '2026-12-13T10:00:00',
      deck_contents: [],
    };
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      const pathname = new URL(request.url).pathname;
      if (pathname.endsWith('/formats')) return json(FORMATS);
      if (pathname.endsWith('/folders')) return json([]);
      if (pathname.endsWith('/decks/10/submit')) return json(submitted);
      if (pathname.endsWith('/decks/10')) return json(deck);
      return json({});
    });
    vi.stubGlobal('fetch', fetchMock);

    await render();
    await settle();

    const submit = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Submit for review',
    );
    expect(submit).not.toBeUndefined();
    await act(async () => submit?.click());
    await settle();

    expect(host.textContent).toContain('In review');
    const more = host.querySelector<HTMLButtonElement>(
      'button[aria-label="More actions"]',
    );
    await act(async () => more?.click());
    await settle();
    expect(host.textContent).toContain('Cancel submission');
  });

  it('shows the review note on a rejected draft', async () => {
    stubFetch(() =>
      json(
        completeDeck({
          status: 'draft',
          review_note: 'Fix the mana base',
        }),
      ),
    );

    await render();
    await settle();

    expect(host.textContent).toContain('Review note');
    expect(host.textContent).toContain('Fix the mana base');
  });

  it('shows a commander sideboard only when it has cards, with a warning', async () => {
    stubFetch(() =>
      json(
        completeDeck({
          format: 2,
          commander_card_ids: [1],
          side_board: [
            card({
              card_id: 9,
              section: 'sideboard',
              card_name: 'Old Sideboard Card',
              type_line: 'Instant',
            }),
          ],
        }),
      ),
    );

    await render();
    await settle();

    expect(host.textContent).toContain('Sideboard');
    expect(host.textContent).toContain('Commander has no sideboard');
  });

  it('adds a searched card and shows its stepper', async () => {
    const searchCard = {
      id: 99,
      card_name: 'Sol Ring',
      oracle_id: 'oracle-sol-ring',
      type_line: 'Artifact',
      mana_cost: '{1}',
      cmc: 1,
      card_text: '{T}: Add {C}{C}.',
      set_name: 'Test Set',
      set_code: 'TST',
      collector_number: '1',
      image_url: 'https://img.test/sol.jpg',
      layout: 'normal',
      card_faces: [],
    };
    const deckWithSolRing = {
      ...completeDeck(),
      deck_contents: [
        ...completeDeck().main_board,
        {
          card_id: 99,
          quantity: 1,
          section: 'main',
          card_name: 'Sol Ring',
          type_line: 'Artifact',
          mana_cost: '{1}',
          cmc: 1,
          set_code: 'TST',
        },
      ],
    };

    if (typeof HTMLDialogElement !== 'undefined') {
      HTMLDialogElement.prototype.showModal = vi.fn();
      HTMLDialogElement.prototype.close = vi.fn();
    }

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/cards/search')) {
          return json({ cards: [searchCard], total_count: 1, page_info: {} });
        }
        if (pathname.endsWith('/cards/99/printings')) {
          return json({
            items: [
              {
                id: 99,
                set_name: 'Test Set',
                set_code: 'TST',
                collector_number: '1',
                rarity: 'common',
                image_url: 'https://img.test/sol.jpg',
                layout: 'normal',
                is_current: true,
              },
            ],
            total_count: 1,
            page_info: {},
          });
        }
        if (pathname.endsWith('/cards/99')) return json(searchCard);
        if (pathname.endsWith('/decks/10/cards') && request.method === 'POST') {
          return json(deckWithSolRing);
        }
        if (pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await render();
    await settle();

    const input = host.querySelector<HTMLInputElement>('input[placeholder="Card name…"]');
    expect(input).not.toBeNull();
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(input, 'sol');
      input?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 320));
    });
    await settle();

    const result = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent?.includes('Sol Ring'),
    );
    expect(result).not.toBeUndefined();
    await act(async () => result?.click());
    await settle();
    await settle();

    const add = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Add 1 copy',
    );
    expect(add).not.toBeUndefined();
    await act(async () => add?.click());
    await settle();

    expect(host.textContent).toContain('Sol Ring');
    expect(
      host.querySelector('button[aria-label="Add one copy of Sol Ring"]'),
    ).not.toBeNull();
  });

  it('loads more search matches instead of stopping at the first page', async () => {
    const firstPage = {
      id: 99,
      card_name: 'Sol Ring',
      type_line: 'Artifact',
      mana_cost: '{1}',
      cmc: 1,
      image_url: 'https://img.test/sol.jpg',
      layout: 'normal',
    };
    const secondPage = {
      id: 100,
      card_name: 'Mana Crypt',
      type_line: 'Artifact',
      mana_cost: '{0}',
      cmc: 0,
      image_url: 'https://img.test/crypt.jpg',
      layout: 'normal',
    };

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        const pathname = url.pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/cards/search')) {
          const page = Number(url.searchParams.get('pagenumber') ?? '0');
          return json({
            cards: page === 0 ? [firstPage] : [secondPage],
            total_count: 2,
            page_info: {
              current_page: page,
              page_size: 20,
              total_pages: 2,
              has_next_page: page === 0,
              has_previous_page: page > 0,
            },
          });
        }
        if (pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await render();
    await settle();

    const input = host.querySelector<HTMLInputElement>('input[placeholder="Card name…"]');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(input, 'sol');
      input?.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 320));
    });
    await settle();

    expect(host.textContent).toContain('Showing 1 of 2 matches.');
    const loadMore = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Load more',
    );
    expect(loadMore).not.toBeUndefined();
    await act(async () => loadMore?.click());
    await settle();

    expect(host.textContent).toContain('Mana Crypt');
    expect(host.textContent).toContain('Showing 2 of 2 matches.');

    await act(async () => {
      document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }));
    });
    await settle();
    expect(host.textContent).not.toContain('Mana Crypt');
  });

  it('does not offer editing controls on another user deck', async () => {
    stubFetch(() => json(completeDeck({ user_id: 2 })));

    await render();
    await settle();

    expect(host.textContent).toContain('Mono Red');
    expect(host.textContent).not.toContain('Add cards');
    expect(host.querySelector('button[aria-label="Add one copy of Goblin Guide"]')).toBeNull();
  });

  it('switches to the stacked visual view', async () => {
    stubFetch(() => json(completeDeck()));

    await render();
    await settle();

    const visual = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Visual',
    );
    await act(async () => visual?.click());
    await settle();

    expect(visual?.getAttribute('aria-pressed')).toBe('true');
    expect(host.querySelector('img[src="https://img.test/bolt.jpg"]')).not.toBeNull();
    expect(host.querySelector('img[src="https://img.test/goblin.jpg"]')).not.toBeNull();
    expect(host.querySelector('img[src="https://img.test/mountain.jpg"]')).not.toBeNull();
    expect(host.querySelector('a[aria-label="4 copies of Lightning Bolt"]')).not.toBeNull();
  });

  it('shows a not-found state for a missing deck', async () => {
    stubFetch(() => json({ error: 'DECK_NOT_FOUND', code: 'DECK_NOT_FOUND' }, 404));

    await render();
    await settle();

    expect(host.textContent).toContain('Deck not found');
    expect(host.querySelector('a[href="/decks"]')).not.toBeNull();
  });
});
