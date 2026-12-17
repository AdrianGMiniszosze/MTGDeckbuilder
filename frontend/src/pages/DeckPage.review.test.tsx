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
  waitFor,
} from '../test/helpers';
import {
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

describe('DeckPage review and lifecycle', () => {
  it('lets a reader copy a published deck to their library', async () => {
    const requests: string[] = [];
    stubDeckFetch(
      async (request, url) => {
        const pathname = url.pathname;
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
        return undefined;
      },
      () => json(completeDeck({ user_id: 2, status: 'published' })),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Copy to my library')).toBeDefined();
    });
    await click(getButton(host, 'Copy to my library'));
    await waitFor(() => {
      expect(requests[0]).toContain('/decks/10/duplicate');
    });
  });

  it('makes a published deck read-only for its owner', async () => {
    stubSimpleDeckFetch(() => json(completeDeck({ status: 'published' })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
      expect(queryButton(host, 'Edit')).toBeUndefined();
      expect(queryButton(host, 'Submit for review')).toBeUndefined();
      expect(getButton(host, 'Duplicate')).toBeDefined();
      expect(queryButton(host, 'Copy to my library')).toBeUndefined();
      expect(host.textContent).not.toContain('Add cards');
    });
  });

  it('shows review actions but not edit to an admin who does not own the deck', async () => {
    session.user = {
      id: 2,
      username: 'reviewer',
      name: 'Reviewer',
      email: 'reviewer@example.com',
      role: 'ADMIN',
    };
    stubSimpleDeckFetch(() => json(completeDeck({ user_id: 1, status: 'pending_review' })));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Approve')).toBeDefined();
      expect(getButton(host, 'Reject')).toBeDefined();
      expect(queryButton(host, 'Edit')).toBeUndefined();
    });
  });

  it('submits a draft for review and shows the pending state', async () => {
    const deck = completeDeck();
    const submitted = {
      ...deck,
      status: 'pending_review',
      submitted_at: '2026-12-13T10:00:00',
      deck_contents: [],
    };
    stubDeckFetch(
      async (_request, url) => {
        if (url.pathname.endsWith('/decks/10/submit')) return json(submitted);
        return undefined;
      },
      () => json(deck),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Submit for review')).toBeDefined();
    });
    await click(getButton(host, 'Submit for review'));
    await waitFor(() => {
      expect(host.textContent).toContain('In review');
      expect(getButton(host, 'More actions')).toBeDefined();
    });
    await click(getButton(host, 'More actions'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Cancel submission')).toBeDefined();
    });
  });

  it('shows the review note on a rejected draft', async () => {
    stubSimpleDeckFetch(() =>
      json(
        completeDeck({
          status: 'draft',
          review_note: 'Fix the mana base',
        }),
      ),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.textContent).toContain('Review note');
      expect(host.textContent).toContain('Fix the mana base');
    });
  });

  it('asks for confirmation before deleting a deck from the menu', async () => {
    const requests: string[] = [];
    stubDeckFetch(async (request, url) => {
      if (request.method === 'DELETE' && url.pathname.endsWith('/decks/10')) {
        requests.push(`${request.method} ${url.pathname}`);
        return new Response(null, { status: 204 });
      }
      return undefined;
    }, () => json(completeDeck()));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'More actions')).toBeDefined();
    });

    await click(getButton(host, 'More actions'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Delete deck')).toBeDefined();
    });
    await click(getByRole(document.body, 'menuitem', 'Delete deck'));
    const dialog = getOpenDialog(host);
    expect(dialog.textContent).toContain('Mono Red');
    expect(requests).toEqual([]);

    await click(getButton(dialog, 'Cancel'));
    await waitFor(() => {
      expect(host.querySelector('dialog[open]')).toBeNull();
    });
    expect(requests).toEqual([]);

    await click(getButton(host, 'More actions'));
    await waitFor(() => {
      expect(getByRole(document.body, 'menuitem', 'Delete deck')).toBeDefined();
    });
    await click(getByRole(document.body, 'menuitem', 'Delete deck'));
    const confirmDialog = getOpenDialog(host);
    await click(getButton(confirmDialog, 'Delete'));
    await waitFor(() => {
      expect(requests).toEqual(['DELETE /api/decks/10']);
    });
  });
});
