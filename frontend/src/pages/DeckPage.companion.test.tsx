import { act } from 'react';
import type { Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  getButton,
  getByRole,
  json,
  queryButton,
  queryByRole,
  queryByTestId,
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

function searchResponse(cards: unknown[], total = cards.length) {
  return json({
    cards,
    page_info: { has_next_page: false, current_page: 0, total_pages: 1, total_count: total },
  });
}

function companionTrigger() {
  return getByRole<HTMLButtonElement>(host, 'button', /^Companion/);
}

describe('DeckPage companion flow', () => {
  it('shows the selected companion with thumbnail and mana cost, and surfaces its rule issue', async () => {
    stubDeckFetch(
      async (_request, url) => {
        if (url.pathname.endsWith('/cards/search')) return searchResponse([LURRUS]);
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
      const trigger = companionTrigger();
      expect(trigger.textContent).toContain('Lurrus of the Dream-Den');
      expect(trigger.querySelector('img')).not.toBeNull();
      expect(trigger.querySelector('[role="img"]')).not.toBeNull();
      expect(getByRole(host, 'img', 'The companion breaks its rule.')).toBeDefined();
    });
    vi.stubGlobal('matchMedia', () => ({ matches: true }));
    await act(async () => {
      companionTrigger().dispatchEvent(
        new MouseEvent('mouseover', { bubbles: true, clientX: 120, clientY: 120 }),
      );
    });
    await waitFor(() => {
      expect(queryByTestId(document.body, 'card-hover-preview')).not.toBeNull();
    });
  });

  it('chooses a companion from the styled dropdown in Add cards', async () => {
    let current: Record<string, unknown> = completeDeck({
      ...COMMANDER_DECK,
      companion_card_id: null,
      issues: [],
    });
    const searchUrls: string[] = [];
    const saves: Array<{ card_id?: number | null }> = [];
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
        if (pathname.endsWith('/cards/search')) {
          searchUrls.push(request.url);
          return searchResponse([LURRUS]);
        }
        if (pathname.endsWith('/cards/99')) return json(LURRUS);
        if (pathname.endsWith('/decks/10/companion') && request.method === 'PUT') {
          const body = JSON.parse(await request.text());
          saves.push(body);
          current = { ...current, companion_card_id: body.card_id };
          return json({
            id: 10,
            deck_name: 'Mono Red',
            format: 2,
            ...body,
            companion_card_id: body.card_id,
            deck_contents: [],
          });
        }
        if (pathname.endsWith('/decks/10') && request.method === 'GET') return json(current);
        return undefined;
      },
      () => json(current),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      const trigger = companionTrigger();
      expect(trigger.disabled).toBe(false);
      expect(trigger.closest('section')?.querySelector('h2')?.textContent).toBe('Add cards');
    });
    await click(companionTrigger());
    await waitFor(() => {
      const option = getByRole<HTMLButtonElement>(host, 'option', /Lurrus of the Dream-Den/);
      expect(option.querySelector('img')).not.toBeNull();
      expect(option.querySelector('[role="img"]')).not.toBeNull();
      expect(getByRole(host, 'option', 'No companion')).toBeDefined();
    });
    vi.stubGlobal('matchMedia', () => ({ matches: true }));
    const option = getByRole<HTMLButtonElement>(host, 'option', /Lurrus of the Dream-Den/);
    await act(async () => {
      option.dispatchEvent(
        new MouseEvent('mouseover', { bubbles: true, clientX: 120, clientY: 120 }),
      );
    });
    await waitFor(() => {
      expect(queryByTestId(document.body, 'card-hover-preview')).not.toBeNull();
    });

    await click(option);
    await waitFor(() => {
      expect(saves).toEqual([{ card_id: 99 }]);
      expect(companionTrigger().textContent).toContain('Lurrus of the Dream-Den');
      expect(queryByRole(host, 'listbox')).toBeNull();
    });
    expect(searchUrls[0]).toContain('keywords=companion');
    expect(searchUrls[0]).toContain('format_id=2');
    expect(searchUrls[0]).toContain('unique=true');
  });

  it('clears the companion from the dropdown', async () => {
    let current: Record<string, unknown> = completeDeck({
      ...COMMANDER_DECK,
      companion_card_id: 99,
      issues: [],
    });
    const saves: Array<{ card_id?: number | null }> = [];
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
        if (pathname.endsWith('/cards/search')) return searchResponse([LURRUS]);
        if (pathname.endsWith('/cards/99')) return json(LURRUS);
        if (pathname.endsWith('/decks/10/companion') && request.method === 'PUT') {
          const body = JSON.parse(await request.text());
          saves.push(body);
          current = { ...current, companion_card_id: null };
          return json({
            id: 10,
            deck_name: 'Mono Red',
            format: 2,
            ...body,
            companion_card_id: null,
            deck_contents: [],
          });
        }
        if (pathname.endsWith('/decks/10') && request.method === 'GET') return json(current);
        return undefined;
      },
      () => json(current),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(companionTrigger().textContent).toContain('Lurrus of the Dream-Den');
      expect(companionTrigger().disabled).toBe(false);
    });
    await click(companionTrigger());
    await waitFor(() => {
      const option = getByRole<HTMLButtonElement>(host, 'option', 'No companion');
      expect(option.getAttribute('aria-selected')).toBe('false');
    });
    await click(getByRole(host, 'option', 'No companion'));
    await waitFor(() => {
      expect(saves).toEqual([{ card_id: null }]);
      expect(companionTrigger().getAttribute('aria-label')).toBe('Companion');
      expect(companionTrigger().textContent).toContain('No companion');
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
      expect(host.querySelector('a[href="/cards/99"]')?.textContent).toContain(
        'Lurrus of the Dream-Den',
      );
      expect(queryByRole(host, 'button', /^Companion/)).toBeNull();
      expect(queryButton(host, 'More actions')).toBeUndefined();
      expect(queryButton(host, 'Remove companion')).toBeUndefined();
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
      if (url.pathname.endsWith('/cards/search')) return searchResponse([lutri, lurrusInDeck, jegantha]);
      return undefined;
    }, () => json(current));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(companionTrigger().disabled).toBe(false);
    });
    await click(companionTrigger());
    await waitFor(() => {
      expect(getByRole(host, 'option', /Jegantha, the Wellspring/)).toBeDefined();
      expect(queryByRole(host, 'option', /Lutri, the Spellchaser/)).toBeNull();
      expect(queryByRole(host, 'option', /Lurrus of the Dream-Den/)).toBeNull();
    });
  });

  it('shows the dropdown in Modern and not in the three-dot menu', async () => {
    const searchUrls: string[] = [];
    stubDeckFetch(async (_request, url) => {
      if (url.pathname.endsWith('/cards/search')) {
        searchUrls.push(url.search);
        return searchResponse([LURRUS]);
      }
      return undefined;
    }, () => json(completeDeck({ format: 3 })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(companionTrigger().disabled).toBe(false);
    });
    await click(companionTrigger());
    await waitFor(() => {
      expect(getByRole(host, 'option', /Lurrus of the Dream-Den/)).toBeDefined();
    });
    expect(searchUrls[0]).toContain('format_id=3');
    await click(companionTrigger());
    await waitFor(() => {
      expect(queryByRole(host, 'listbox')).toBeNull();
    });
    await click(getButton(host, 'More actions'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Import list')).toBeDefined();
      expect(queryByRole(document.body, 'menuitem', 'Choose companion')).toBeNull();
      expect(queryByRole(document.body, 'menuitem', 'Remove companion')).toBeNull();
    });
  });

  it('searches all companion cards in Casual without a legality filter', async () => {
    const searchUrls: string[] = [];
    stubDeckFetch(async (_request, url) => {
      if (url.pathname.endsWith('/cards/search')) {
        searchUrls.push(url.search);
        return searchResponse([LURRUS]);
      }
      return undefined;
    }, () => json(completeDeck({ format: 7 })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(companionTrigger().disabled).toBe(false);
    });
    await click(companionTrigger());
    await waitFor(() => {
      expect(getByRole(host, 'option', /Lurrus of the Dream-Den/)).toBeDefined();
    });
    expect(searchUrls[0]).not.toContain('format_id=');
  });

  it('lets the owner remove a stored companion in a format without Companion', async () => {
    let current: Record<string, unknown> = completeDeck({ format: 1, companion_card_id: 99 });
    const saves: Array<{ card_id?: number | null }> = [];
    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/cards/99')) return json(LURRUS);
        if (url.pathname.endsWith('/decks/10/companion') && request.method === 'PUT') {
          const body = JSON.parse(await request.text());
          saves.push(body);
          current = { ...current, companion_card_id: null };
          return json({
            id: 10,
            deck_name: 'Mono Red',
            format: 1,
            companion_card_id: null,
            deck_contents: [],
          });
        }
        if (url.pathname.endsWith('/decks/10') && request.method === 'GET') return json(current);
        return undefined;
      },
      () => json(current),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('Standard');
      expect(host.textContent).toContain('Lurrus of the Dream-Den');
      expect(queryByRole(host, 'button', /^Companion/)).toBeNull();
      expect(getButton(host, 'Remove companion')).toBeDefined();
    });
    await click(getButton(host, 'Remove companion'));
    await waitFor(() => {
      expect(saves).toEqual([{ card_id: null }]);
      expect(host.textContent).not.toContain('Lurrus of the Dream-Den');
      expect(queryButton(host, 'Remove companion')).toBeUndefined();
    });
  });

  it.each([
    ['Standard', 1],
    ['Pauper', 6],
  ])('hides companion controls in %s', async (formatName, formatId) => {
    stubDeckFetch(async () => undefined, () => json(completeDeck({ format: formatId })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain(formatName);
      expect(host.textContent).not.toContain('Companion');
      expect(queryByRole(host, 'button', /^Companion/)).toBeNull();
      expect(queryButton(host, 'Remove companion')).toBeUndefined();
    });
  });
});
