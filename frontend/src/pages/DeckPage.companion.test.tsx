import { act } from 'react';
import type { Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  getButton,
  getByRole,
  getOpenDialog,
  json,
  queryButton,
  queryByRole,
  waitFor,
} from '../test/helpers';
import {
  card,
  completeDeck,
  createTestRoot,
  installDialogPolyfills,
  renderDeckPage,
  stubDeckFetch,
  stubSimpleDeckFetch,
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

const LURRUS = {
  id: 99,
  card_name: 'Lurrus of the Dream-Den',
  type_line: 'Legendary Creature — Cat Nightmare',
  mana_cost: '{1}{W}{B}',
  card_text: 'Companion — Each permanent card in your starting deck has mana value 2 or less.',
  image_url: 'https://img.test/lurrus.jpg',
  layout: 'normal',
};

const COMMANDER_DECK = {
  format: 2,
  commander_card_ids: [1],
  main_board: [
    card({
      card_id: 1,
      quantity: 1,
      card_name: 'Krenko, Mob Boss',
      type_line: 'Legendary Creature — Goblin Warrior',
      mana_cost: '{2}{R}{R}',
      image_url: 'https://img.test/krenko.jpg',
    }),
  ],
  side_board: [],
  maybe_board: [],
};

async function openMoreMenuItem(label: string) {
  await click(getButton(host, 'More actions'));
  await waitFor(() => {
    expect(getByRole(document.body, 'menuitem', label)).toBeDefined();
  });
  await click(getByRole(document.body, 'menuitem', label));
}

describe('DeckPage companion flow', () => {
  it('shows the companion outside the deck and surfaces its rule issue', async () => {
    stubDeckFetch(
      async (_request, url) => {
        if (url.pathname.endsWith('/cards/99')) return json(LURRUS);
        return undefined;
      },
      () =>
        json(
          completeDeck({
            ...COMMANDER_DECK,
            companion_card_id: 99,
            issues: [
              {
                severity: 'error',
                code: 'COMPANION_RULE_VIOLATION',
                message: 'The companion breaks its rule.',
                card_id: 99,
              },
            ],
          }),
        ),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getByRole(host, 'heading', 'Companion')).toBeDefined();
      expect(host.querySelector('a[href="/cards/99"]')?.textContent).toContain(
        'Lurrus of the Dream-Den',
      );
      expect(getByRole(host, 'img', 'The companion breaks its rule.')).toBeDefined();
    });
  });

  it('chooses a legal companion from the filtered picker', async () => {
    let current: Record<string, unknown> = completeDeck({
      ...COMMANDER_DECK,
      companion_card_id: null,
      issues: [],
    });
    const searchUrls: string[] = [];
    const saves: Array<{ card_id?: number | null }> = [];
    stubDeckFetch(async (request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/cards/search')) {
        searchUrls.push(request.url);
        return json({
          cards: [LURRUS],
          page_info: { has_next_page: false, current_page: 0, total_pages: 1, total_count: 1 },
        });
      }
      if (pathname.endsWith('/cards/99')) return json(LURRUS);
      if (pathname.endsWith('/decks/10/companion') && request.method === 'PUT') {
        const body = JSON.parse(await request.text());
        saves.push(body);
        current = { ...current, companion_card_id: body.card_id };
        return json({ id: 10, deck_name: 'Mono Red', format: 2, ...body, companion_card_id: body.card_id, deck_contents: [] });
      }
      if (pathname.endsWith('/decks/10') && request.method === 'GET') return json(current);
      return undefined;
    }, () => json(current));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'More actions')).toBeDefined();
    });

    await openMoreMenuItem('Choose companion');
    const dialog = getOpenDialog(host);
    await waitFor(() => {
      expect(getButton(dialog, /Lurrus of the Dream-Den/)).toBeDefined();
    });
    expect(searchUrls[0]).toContain('keywords=companion');
    expect(searchUrls[0]).toContain('format_id=2');
    expect(searchUrls[0]).toContain('unique=true');

    await click(getButton(dialog, /Lurrus of the Dream-Den/));
    await waitFor(() => {
      expect((getButton(dialog, 'Save companion') as HTMLButtonElement).disabled).toBe(false);
    });
    await click(getButton(dialog, 'Save companion'));
    await waitFor(() => {
      expect(saves).toEqual([{ card_id: 99 }]);
      expect(host.querySelector('a[href="/cards/99"]')?.textContent).toContain(
        'Lurrus of the Dream-Den',
      );
    });
  });

  it('removes the companion from the header menu', async () => {
    let current: Record<string, unknown> = completeDeck({
      ...COMMANDER_DECK,
      companion_card_id: 99,
      issues: [],
    });
    const saves: Array<{ card_id?: number | null }> = [];
    stubDeckFetch(async (request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/cards/99')) return json(LURRUS);
      if (pathname.endsWith('/decks/10/companion') && request.method === 'PUT') {
        const body = JSON.parse(await request.text());
        saves.push(body);
        current = { ...current, companion_card_id: null };
        return json({ id: 10, deck_name: 'Mono Red', format: 2, ...body, companion_card_id: null, deck_contents: [] });
      }
      if (pathname.endsWith('/decks/10') && request.method === 'GET') return json(current);
      return undefined;
    }, () => json(current));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getByRole(host, 'heading', 'Companion')).toBeDefined();
    });

    await openMoreMenuItem('Remove companion');
    await waitFor(() => {
      expect(saves).toEqual([{ card_id: null }]);
      expect(queryByRole(host, 'heading', 'Companion')).toBeNull();
    });
    await click(getButton(host, 'More actions'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Choose companion')).toBeDefined();
      expect(queryByRole(document.body, 'menuitem', 'Remove companion')).toBeNull();
    });
  });

  it('shows a read-only companion on a published deck', async () => {
    stubDeckFetch(
      async (_request, url) => {
        if (url.pathname.endsWith('/cards/99')) return json(LURRUS);
        return undefined;
      },
      () => json(completeDeck({ ...COMMANDER_DECK, status: 'published', companion_card_id: 99 })),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getByRole(host, 'heading', 'Companion')).toBeDefined();
      expect(host.querySelector('a[href="/cards/99"]')?.textContent).toContain(
        'Lurrus of the Dream-Den',
      );
      expect(queryButton(host, 'More actions')).toBeUndefined();
    });
  });

  it('hides Lutri in Commander and companions already in the deck', async () => {
    const lurrusInDeck = { ...LURRUS, oracle_id: 'lurrus-oracle' };
    const lutri = {
      id: 50,
      oracle_id: 'lutri-oracle',
      card_name: 'Lutri, the Spellchaser',
      type_line: 'Legendary Creature — Otter Wizard',
      card_text: 'Companion — Each nonland card in your starting deck has a different name.',
      image_url: 'https://img.test/lutri.jpg',
      layout: 'normal',
    };
    const jegantha = {
      id: 60,
      oracle_id: 'jegantha-oracle',
      card_name: 'Jegantha, the Wellspring',
      type_line: 'Legendary Creature — Elemental Elk',
      card_text: 'Companion — No card in your starting deck has more than one of the same mana symbol.',
      image_url: 'https://img.test/jegantha.jpg',
      layout: 'normal',
    };
    const current = completeDeck({
      ...COMMANDER_DECK,
      companion_card_id: null,
      main_board: [
        ...COMMANDER_DECK.main_board,
        card({
          card_id: 99,
          quantity: 1,
          card_name: 'Lurrus of the Dream-Den',
          oracle_id: 'lurrus-oracle',
        }),
      ],
    });
    stubDeckFetch(async (_request, url) => {
      if (url.pathname.endsWith('/cards/search')) {
        return json({
          cards: [lutri, lurrusInDeck, jegantha],
          page_info: { has_next_page: false, current_page: 0, total_pages: 1, total_count: 3 },
        });
      }
      return undefined;
    }, () => json(current));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'More actions')).toBeDefined();
    });
    await openMoreMenuItem('Choose companion');
    const dialog = getOpenDialog(host);
    await waitFor(() => {
      expect(getButton(dialog, /Jegantha, the Wellspring/)).toBeDefined();
      expect(queryButton(dialog, /Lutri, the Spellchaser/)).toBeUndefined();
      expect(queryButton(dialog, /Lurrus of the Dream-Den/)).toBeUndefined();
      expect(dialog.textContent).toContain('Showing 1 of 1 matches.');
    });
  });

  it('hides companion controls outside Commander', async () => {
    stubSimpleDeckFetch(() => json(completeDeck()));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'More actions')).toBeDefined();
    });
    await click(getButton(host, 'More actions'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Import list')).toBeDefined();
      expect(queryByRole(document.body, 'menuitem', 'Choose companion')).toBeNull();
      expect(queryByRole(document.body, 'menuitem', 'Remove companion')).toBeNull();
    });
  });
});
