import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { vi } from 'vitest';
import { json, toRequest } from './helpers';

export interface TestSession {
  status: 'loading' | 'anonymous' | 'authenticated';
  user: {
    id: number;
    username: string;
    name: string;
    email: string;
    role?: string;
  } | null;
}

export const FORMATS = [
  { id: 1, format_name: 'Standard', description: null, tracks_legality: true },
  { id: 2, format_name: 'Commander', description: null, requires_commander: true, tracks_legality: true },
  { id: 3, format_name: 'Modern', description: null, tracks_legality: true },
  { id: 6, format_name: 'Pauper', description: null, tracks_legality: true },
  { id: 7, format_name: 'Casual', description: null, tracks_legality: false },
];

export function card(overrides: Record<string, unknown> = {}) {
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

export function completeDeck(overrides: Record<string, unknown> = {}) {
  return {
    id: 10,
    version: 1,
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

export function installDialogPolyfills() {
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '');
  };
  HTMLDialogElement.prototype.close = function close() {
    this.removeAttribute('open');
  };
}

export async function renderDeckPage(
  _host: HTMLElement,
  root: Root,
  entry = '/decks/10',
) {
  const { DeckPage } = await import('../pages/DeckPage');
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[entry]}>
          <Routes>
            <Route path="/decks/:id" element={<DeckPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
  return queryClient;
}

export function createTestRoot() {
  const host = document.createElement('div');
  document.body.append(host);
  const root = createRoot(host);
  return { host, root };
}

type FetchHandler = (
  request: Request,
  url: URL,
) => Response | Promise<Response> | undefined | Promise<Response | undefined>;

/**
 * Stubs the deck page's common reference requests and delegates the rest to the
 * test handler. Unhandled `/decks/10` GETs fall back to `fallbackDeck`.
 */
export function stubDeckFetch(
  handler: FetchHandler,
  fallbackDeck: () => Response = () => json(completeDeck()),
) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    const url = new URL(request.url);
    const pathname = url.pathname;
    const custom = await handler(request, url);
    if (custom) return custom;
    if (pathname.endsWith('/formats')) return json(FORMATS);
    if (pathname.endsWith('/folders')) return json([]);
    if (pathname.endsWith('/decks/10') && request.method === 'GET') return fallbackDeck();
    return json({});
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

export function stubSimpleDeckFetch(deck: () => Response) {
  return stubDeckFetch(() => undefined, deck);
}
