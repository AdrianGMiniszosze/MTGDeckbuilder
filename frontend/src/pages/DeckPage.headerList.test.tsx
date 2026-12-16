import { act } from 'react';
import type { Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  getByRole,
  getButton,
  json,
  queryAllByRole,
  queryByRole,
  waitFor,
} from '../test/helpers';
import {
  completeDeck,
  createTestRoot,
  installDialogPolyfills,
  renderDeckPage,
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

describe('DeckPage header and list', () => {
  it('renders the deck header, stats and grouped list', async () => {
    stubSimpleDeckFetch(() => json(completeDeck()));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
      expect(host.textContent).toContain('Standard');
      expect(host.textContent).toContain('28 cards');
      expect(host.textContent).toContain('Average mana cost 1.00');
      expect(host.textContent).toContain('Goblin Guide');
      expect(host.textContent).toContain('Lightning Bolt');
      expect(host.textContent).toContain('Sideboard');
      expect(host.textContent).toContain('Red Elemental Blast');
      expect(host.textContent).toContain('Description');
      expect(host.querySelector('a[href="/cards/2"]')).not.toBeNull();
    });

    const statsButton = getByRole<HTMLButtonElement>(host, 'button', /Statistics/);
    expect(statsButton.getAttribute('aria-expanded')).toBe('false');
    await click(statsButton);
    await waitFor(() => {
      const panel = host.querySelector('#deck-stats-panel');
      expect(panel?.textContent).toContain('Creatures');
      expect(panel?.textContent).toContain('Instants');
      expect(panel?.textContent).toContain('Lands');
      expect(panel?.textContent).toContain('Mana curve');
    });
  });

  it('keeps the sideboard column when it is empty', async () => {
    stubSimpleDeckFetch(() => json(completeDeck({ side_board: [], maybe_board: [] })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('Sideboard (0)');
      expect(host.textContent).toContain('No cards.');
    });
  });

  it('marks the header and the offending row when the deck has issues', async () => {
    stubSimpleDeckFetch(() =>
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

    await renderDeckPage(host, root);
    await waitFor(() => {
      const labels = queryAllByRole(host, 'img').map(
        (image) => image.getAttribute('aria-label') ?? '',
      );
      expect(
        labels.some((label) =>
          label.startsWith('Legality issues (1). You exceed the maximum number of copies allowed.'),
        ),
      ).toBe(true);
      expect(labels).toContain('You exceed the maximum number of copies allowed.');
      expect(host.textContent).toContain('Legality issues (1)');
    });
  });

  it('switches to the stacked visual view', async () => {
    stubSimpleDeckFetch(() => json(completeDeck()));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    const visual = getButton(host, 'Visual');
    await click(visual);
    await waitFor(() => {
      expect(visual.getAttribute('aria-pressed')).toBe('true');
      expect(host.querySelector('img[src="https://img.test/bolt.jpg"]')).not.toBeNull();
      expect(host.querySelector('img[src="https://img.test/goblin.jpg"]')).not.toBeNull();
      expect(host.querySelector('img[src="https://img.test/mountain.jpg"]')).not.toBeNull();
      expect(
        getByRole<HTMLAnchorElement>(host, 'link', '4 copies of Lightning Bolt'),
      ).toBeDefined();
    });
  });

  it('does not offer editing controls on another user deck', async () => {
    stubSimpleDeckFetch(() => json(completeDeck({ user_id: 2 })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('Mono Red');
      expect(host.textContent).not.toContain('Add cards');
      expect(queryByRole(host, 'button', 'Add one copy of Goblin Guide')).toBeNull();
      expect(host.textContent).toContain('Export');
    });
  });

  it('shows a not-found state for a missing deck', async () => {
    stubSimpleDeckFetch(() => json({ error: 'DECK_NOT_FOUND', code: 'DECK_NOT_FOUND' }, 404));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('Deck not found');
      expect(host.querySelector('a[href="/decks"]')).not.toBeNull();
    });
  });
});
