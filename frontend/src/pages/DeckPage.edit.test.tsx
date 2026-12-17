import { act } from 'react';
import type { Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  choose,
  click,
  getButton,
  getByRole,
  getField,
  getOpenDialog,
  json,
  typeInto,
  waitFor,
} from '../test/helpers';
import {
  card,
  completeDeck,
  createTestRoot,
  installDialogPolyfills,
  renderDeckPage,
  stubDeckFetch,
  type TestSession,
} from '../test/deckPageTestUtils';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: {
    id: 1,
    username: 'demo',
    name: 'Demo',
    email: 'demo@example.com',
  } as TestSession['user'],
}));

vi.mock('../session/SessionProvider', () => ({
  useSession: () => session,
}));

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'authenticated';
  session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' };
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  installDialogPolyfills();
  ({ host, root } = createTestRoot());
  (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
});

afterEach(() => {
  act(() => root.unmount());
  host.remove();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
});

describe('DeckPage editing', () => {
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
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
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
        return undefined;
      },
      () => json(deck),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    const actions = getByRole<HTMLButtonElement>(host, 'button', 'Actions for Goblin Guide');
    await click(actions);
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Change printing')).toBeDefined();
    });
    await click(getByRole(document.body, 'menuitem', 'Change printing'));
    await waitFor(() => {
      const dialog = getOpenDialog(host);
      expect(dialog.textContent).toContain('Change printing of Goblin Guide');
    });

    const dialog = getOpenDialog(host);
    let tile: HTMLButtonElement | undefined;
    await waitFor(() => {
      tile = Array.from(dialog.querySelectorAll<HTMLButtonElement>('button')).find((button) =>
        button.title.includes('New Set'),
      );
      expect(tile).toBeDefined();
    });
    await click(tile);
    await waitFor(() => {
      expect(captured[0]?.deck_contents).toEqual([
        { card_id: 2, quantity: 3, section: 'main', finish: 'nonfoil' },
      ]);
    });
  });

  it('moves a card to another board from the row menu', async () => {
    const deck = completeDeck();
    const captured: Array<{ body: unknown; ifMatch: string | null }> = [];
    const sortBoard = (section: string) =>
      completeDeck({ version: 2 }).main_board.filter((row) => row.card_id !== 1).map((row) => ({ ...row, section }));
    const movedResponse = {
      ...completeDeck({ version: 2 }),
      deck_contents: [
        ...sortBoard('main'),
        ...(completeDeck().side_board ?? []),
        { ...completeDeck().main_board[0], section: 'sideboard' },
      ],
    };
    const otherWrites: string[] = [];

    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/cards/move') && request.method === 'POST') {
          captured.push({
            body: await request.json(),
            ifMatch: request.headers.get('If-Match'),
          });
          return json(movedResponse);
        }
        if (url.pathname.endsWith('/decks/10') && request.method === 'PUT') {
          otherWrites.push('PUT deck');
        }
        return undefined;
      },
      () => json(deck),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    await click(getByRole(host, 'button', 'Actions for Goblin Guide'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Sideboard')).toBeDefined();
    });
    await click(getByRole(document.body, 'menuitem', 'Sideboard'));
    await waitFor(() => {
      expect(captured[0]?.body).toEqual({
        card_id: 1,
        from_section: 'main',
        from_finish: 'nonfoil',
        to_section: 'sideboard',
        to_finish: 'nonfoil',
      });
      expect(captured[0]?.ifMatch).toBe('1');
    });
    expect(otherWrites).toEqual([]);
  });

  it('sets absolute quantities with If-Match and chains the new version', async () => {
    const requests: Array<{ quantity: number; ifMatch: string | null; finish: string | null; section: string | null }> = [];
    const deckWithQuantity = (quantity: number, version: number) => ({
      ...completeDeck({ version }),
      deck_contents: completeDeck().main_board.map((row) =>
        row.card_id === 1 ? { ...row, quantity } : row,
      ),
    });

    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/cards/1') && request.method === 'PUT') {
          const body = JSON.parse(await request.text());
          requests.push({
            quantity: body.quantity,
            ifMatch: request.headers.get('If-Match'),
            finish: url.searchParams.get('finish'),
            section: url.searchParams.get('section'),
          });
          return json(deckWithQuantity(body.quantity, requests.length + 1));
        }
        return undefined;
      },
      () => json(deckWithQuantity(4, 1)),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    const add = getByRole<HTMLButtonElement>(host, 'button', 'Add one copy of Goblin Guide');
    await click(add);
    await waitFor(() => {
      expect(requests[0]).toEqual({
        quantity: 5,
        ifMatch: '1',
        finish: 'nonfoil',
        section: 'main',
      });
      expect(add.closest('li')?.querySelector('[aria-live="polite"]')?.textContent).toBe('5');
    });

    const remove = getByRole<HTMLButtonElement>(host, 'button', 'Remove one copy of Goblin Guide');
    await click(remove);
    await waitFor(() => {
      expect(requests[1]).toEqual({
        quantity: 4,
        ifMatch: '2',
        finish: 'nonfoil',
        section: 'main',
      });
      expect(host.textContent).toContain('You removed Goblin Guide.');
    });
  });

  it('dismisses a copy-limit error from the floating notice', async () => {
    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/cards/1') && request.method === 'PUT') {
          return json(
            {
              success: false,
              error: 'DUPLICATE_CARD_LIMIT_EXCEEDED',
              message: 'Copy limit exceeded',
              status: 400,
              path: '/decks/10/cards/1',
              timestamp: '2026-12-18T00:00:00Z',
            },
            400,
          );
        }
        return undefined;
      },
      () => json(completeDeck()),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    await click(getByRole(host, 'button', 'Add one copy of Goblin Guide'));
    await waitFor(() => {
      expect(host.textContent).toContain('You exceeded the copy limit for that card.');
    });

    await click(getByRole(host, 'button', 'Close'));
    await waitFor(() => {
      expect(host.textContent).not.toContain('You exceeded the copy limit for that card.');
    });
  });

  it('warns on a stale version and reloads the latest deck before writing again', async () => {
    const requests: Array<{ ifMatch: string | null; quantity: number }> = [];
    let currentDeck = completeDeck({ version: 1 });

    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/cards/1') && request.method === 'PUT') {
          const body = JSON.parse(await request.text());
          requests.push({ ifMatch: request.headers.get('If-Match'), quantity: body.quantity });
          if (requests.length === 1) {
            return json(
              {
                success: false,
                error: 'STALE_DECK_VERSION',
                message: 'stale version',
                status: 409,
                path: '/decks/10/cards/1',
                timestamp: '2026-12-18T00:00:00Z',
              },
              409,
            );
          }
          return json({
            ...currentDeck,
            version: 4,
            deck_contents: currentDeck.main_board.map((row) =>
              row.card_id === 1 ? { ...row, quantity: body.quantity } : row,
            ),
          });
        }
        return undefined;
      },
      () => json(currentDeck),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    await click(getByRole(host, 'button', 'Add one copy of Goblin Guide'));
    await waitFor(() => {
      expect(host.textContent).toContain(
        'Another tab or change updated this deck. Reload to see the latest version before editing again.',
      );
      expect(getButton(host, 'Reload deck')).toBeDefined();
    });
    expect(requests).toEqual([{ ifMatch: '1', quantity: 5 }]);

    currentDeck = completeDeck({ version: 3, deck_name: 'Updated Red' });
    await click(getButton(host, 'Reload deck'));
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Updated Red');
      expect(host.textContent).not.toContain('Another tab or change updated this deck.');
    });

    await click(getByRole(host, 'button', 'Add one copy of Goblin Guide'));
    await waitFor(() => {
      expect(requests[1]).toEqual({ ifMatch: '3', quantity: 5 });
    });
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

    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10') && request.method === 'PUT') {
          captured.push(JSON.parse(await request.text()));
          return json(
            completeDeck({
              format: 1,
              commander_card_ids: [],
              description: 'Updated description',
            }),
          );
        }
        return undefined;
      },
      () => json(deck),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    await click(getButton(host, 'Edit'));
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Edit deck');
    });

    const dialog = getOpenDialog(host);
    await waitFor(() => {
      expect(getField<HTMLTextAreaElement>(dialog, 'Description')).toBeDefined();
    });
    await typeInto(getField(dialog, 'Description'), 'Updated description');
    await choose(getField<HTMLSelectElement>(dialog, 'Format'), '1');
    await click(getButton(dialog, 'Save'));

    await waitFor(() => {
      expect(captured[0]?.description).toBe('Updated description');
      expect(captured[0]?.format).toBe(1);
      expect(captured[0]?.commander_card_ids).toEqual([]);
    });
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

    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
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
        return undefined;
      },
      () => json(completeDeck()),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getField(host, 'Search card')).toBeDefined();
    });

    await typeInto(getField(host, 'Search card'), 'sol');
    let result: HTMLButtonElement | undefined;
    await waitFor(() => {
      result = Array.from(host.querySelectorAll<HTMLButtonElement>('button')).find((button) =>
        button.textContent?.includes('Sol Ring'),
      );
      expect(result).toBeDefined();
    });
    await click(result);
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Add Sol Ring');
      expect(getButton(getOpenDialog(host), 'Add 1 copy')).toBeDefined();
    });
    await click(getButton(getOpenDialog(host), 'Add 1 copy'));

    await waitFor(() => {
      expect(host.textContent).toContain('Sol Ring');
      expect(getByRole(host, 'button', 'Add one copy of Sol Ring')).toBeDefined();
    });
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

    stubDeckFetch(
      async (_request, url) => {
        if (url.pathname.endsWith('/cards/search')) {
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
        return undefined;
      },
      () => json(completeDeck()),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getField(host, 'Search card')).toBeDefined();
    });

    await typeInto(getField(host, 'Search card'), 'sol');
    await waitFor(() => {
      expect(host.textContent).toContain('Showing 1 of 2 matches.');
      expect(getButton(host, 'Load more')).toBeDefined();
    });
    await click(getButton(host, 'Load more'));
    await waitFor(() => {
      expect(host.textContent).toContain('Mana Crypt');
      expect(host.textContent).toContain('Showing 2 of 2 matches.');
    });

    await act(async () => {
      document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }));
    });
    await waitFor(() => {
      expect(host.textContent).not.toContain('Mana Crypt');
    });
  });
});
