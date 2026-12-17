import { act } from 'react';
import type { Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  getButton,
  getByRole,
  getField,
  getOpenDialog,
  json,
  queryByRole,
  queryByTestId,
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

const EMPTY_COMMANDER_DECK = {
  format: 2,
  commander_card_ids: [],
  main_board: [],
  side_board: [],
  maybe_board: [],
};

function inputEvent(input: HTMLInputElement, value: string) {
  return typeInto(input, value);
}

describe('DeckPage commander flow', () => {
  it('asks for a commander before showing the editor on a new Commander deck', async () => {
    stubSimpleDeckFetch(() => json(completeDeck(EMPTY_COMMANDER_DECK)));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('First step: choose your commander');
      expect(getButton(host, 'Choose commander')).toBeDefined();
      expect(host.textContent).not.toContain('Add cards');
      expect(host.textContent).not.toContain('Submit for review');
    });
  });

  it('adds the chosen commander and saves it', async () => {
    const empty = completeDeck(EMPTY_COMMANDER_DECK);
    const captured: Array<{ commander_card_ids?: number[] }> = [];
    const searchUrls: string[] = [];
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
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
        return undefined;
      },
      () => json(empty),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Choose commander')).toBeDefined();
    });
    await click(getButton(host, 'Choose commander'));
    await waitFor(() => {
      expect(getOpenDialog(host)).toBeDefined();
    });

    const dialog = getOpenDialog(host);
    await inputEvent(getField(dialog, 'Search card'), 'krenko');
    await waitFor(() => {
      expect(getButton(dialog, /Krenko, Mob Boss/)).toBeDefined();
    });

    const result = getButton(dialog, /Krenko, Mob Boss/);
    vi.stubGlobal('matchMedia', () => ({ matches: true }));
    await act(async () => {
      result.dispatchEvent(
        new MouseEvent('mouseover', { bubbles: true, clientX: 120, clientY: 120 }),
      );
    });
    await waitFor(() => {
      expect(queryByTestId(document.body, 'card-hover-preview')).not.toBeNull();
    });

    await click(result);
    await waitFor(() => {
      expect(getButton(dialog, 'Save commander')).toBeDefined();
    });
    await click(getButton(dialog, 'Save commander'));
    await waitFor(() => {
      expect(captured[0]?.commander_card_ids).toEqual([99]);
      expect(searchUrls.some((url) => url.includes('commander_only=true'))).toBe(true);
    });
  });

  it('replaces the commander when the next card cannot partner', async () => {
    const empty = completeDeck(EMPTY_COMMANDER_DECK);
    const captured: Array<{ commander_card_ids?: number[] }> = [];
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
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
        return undefined;
      },
      () => json(empty),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Choose commander')).toBeDefined();
    });
    await click(getButton(host, 'Choose commander'));
    const dialog = getOpenDialog(host);
    await inputEvent(getField(dialog, 'Search card'), 'krenko');
    await waitFor(() => {
      expect(getButton(dialog, /Krenko, Mob Boss/)).toBeDefined();
      expect(getButton(dialog, /Krenko, Tin Street Kingpin/)).toBeDefined();
    });

    await click(getButton(dialog, /Krenko, Mob Boss/));
    await waitFor(() => {
      expect(dialog.querySelectorAll('[data-testid="commander-chip"]')).toHaveLength(1);
    });
    await click(getButton(dialog, /Krenko, Tin Street Kingpin/));
    await waitFor(() => {
      const chips = dialog.querySelectorAll('[data-testid="commander-chip"]');
      expect(chips).toHaveLength(1);
      expect(chips[0]?.textContent).toContain('Krenko, Tin Street Kingpin');
    });
    await click(getButton(dialog, 'Save commander'));
    await waitFor(() => {
      expect(captured[0]?.commander_card_ids).toEqual([100]);
    });
  });

  it('pairs two partner commanders', async () => {
    const empty = completeDeck(EMPTY_COMMANDER_DECK);
    const captured: Array<{ commander_card_ids?: number[] }> = [];
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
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
        return undefined;
      },
      () => json(empty),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Choose commander')).toBeDefined();
    });
    await click(getButton(host, 'Choose commander'));
    const dialog = getOpenDialog(host);
    await inputEvent(getField(dialog, 'Search card'), 'partner');
    await waitFor(() => {
      expect(getButton(dialog, /Krenko, Mob Boss/)).toBeDefined();
    });
    await click(getButton(dialog, /Krenko, Mob Boss/));
    await waitFor(() => {
      expect(getButton(dialog, 'Add partner')).toBeDefined();
    });
    await click(getButton(dialog, 'Add partner'));
    await waitFor(() => {
      expect(getButton(dialog, /Sakashima/)).toBeDefined();
    });
    await click(getButton(dialog, /Sakashima/));
    await waitFor(() => {
      expect(dialog.querySelectorAll('[data-testid="commander-chip"]')).toHaveLength(2);
    });
    await click(getButton(dialog, 'Save commander'));
    await waitFor(() => {
      expect(captured[0]?.commander_card_ids).toEqual([99, 100]);
    });
  });

  it('keeps commanders in main and hides the sideboard in Commander', async () => {
    stubSimpleDeckFetch(() => json(completeDeck({ format: 2, commander_card_ids: [1] })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    const commanderActions = getByRole<HTMLButtonElement>(
      host,
      'button',
      'Actions for Goblin Guide',
    );
    await click(commanderActions);
    await waitFor(() => {
      expect(document.body.textContent).toContain('The commander must stay in Main.');
      expect(document.body.textContent).not.toContain('Move to');
    });
    await click(commanderActions);
    await waitFor(() => {
      expect(queryByRole(document.body, 'menuitem', 'Change printing')).toBeNull();
    });

    await click(getByRole(host, 'button', 'Actions for Lightning Bolt'));
    await waitFor(() => {
      const items = Array.from(
        document.querySelectorAll<HTMLButtonElement>('[role="menuitem"]'),
      ).map((button) => button.textContent);
      expect(items).toContain('Maybe');
      expect(items).not.toContain('Sideboard');
    });
  });

  it('puts the commander in its own first section', async () => {
    stubSimpleDeckFetch(() =>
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

    await renderDeckPage(host, root);
    await waitFor(() => {
      const titles = Array.from(
        host.querySelectorAll<HTMLElement>('section[aria-labelledby^="board-"]'),
      ).map((section) =>
        (section.querySelector('h2')?.textContent ?? '').replace(/\s+/g, ' ').trim(),
      );
      expect(titles[0]).toContain('Commander');
      expect(titles).toContain('Main (24)');
    });
  });

  it('shows a commander sideboard only when it has cards, with a warning', async () => {
    stubSimpleDeckFetch(() =>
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

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('Sideboard');
      expect(host.textContent).toContain('Commander has no sideboard');
    });
  });
});
