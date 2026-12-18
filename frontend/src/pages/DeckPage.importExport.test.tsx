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

async function openMoreMenuItem(label: string) {
  await click(getButton(host, 'More actions'));
  await waitFor(() => {
    expect(getByRole(document.body, 'menuitem', label)).toBeDefined();
  });
  await click(getByRole(document.body, 'menuitem', label));
}

describe('DeckPage import and export', () => {
  it('exports the deck list from the header dialog', async () => {
    stubSimpleDeckFetch(() => json(completeDeck()));

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    await openMoreMenuItem('Export list');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Export list');
    });

    const dialog = getOpenDialog(host);
    await waitFor(() => {
      const output = getByRole<HTMLTextAreaElement>(dialog, 'textbox', 'List preview');
      expect(output.value).toContain('Maindeck');
      expect(output.value).toContain('4 Goblin Guide');
      expect(output.value).toContain('Sideboard');
      expect(output.value).toContain('2 Red Elemental Blast');
    });
  });

  it('previews and applies a list import into the current deck', async () => {
    const requests: Array<{
      body: { text?: string; mode?: string; dry_run?: boolean };
      ifMatch: string | null;
    }> = [];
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

    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/import') && request.method === 'POST') {
          const body = JSON.parse(await request.text());
          requests.push({ body, ifMatch: request.headers.get('If-Match') });
          return json({
            dry_run: body.dry_run,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [],
            ...(body.dry_run ? {} : { deck: updated }),
          });
        }
        return undefined;
      },
      () => json(completeDeck()),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });

    await openMoreMenuItem('Import list');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Import list');
    });
    const dialog = getOpenDialog(host);
    await typeInto(getField(dialog, 'Card list'), '4 Lightning Bolt');
    await click(getButton(dialog, 'Preview'));
    await waitFor(() => {
      expect(dialog.textContent).toContain('1 of 1 lines resolved');
    });

    await click(getButton(dialog, 'Import'));
    await waitFor(() => {
      expect(requests.map((request) => request.body)).toEqual([
        { text: '4 Lightning Bolt', mode: 'merge', dry_run: true },
        { text: '4 Lightning Bolt', mode: 'merge', dry_run: false },
      ]);
      expect(requests.map((request) => request.ifMatch)).toEqual([null, '1']);
    });
  });

  it('imports directly without preview when every line resolves', async () => {
    const requests: Array<{ dry_run?: boolean }> = [];
    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/import') && request.method === 'POST') {
          const body = JSON.parse(await request.text());
          requests.push(body);
          return json({
            dry_run: body.dry_run,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [],
            ...(body.dry_run ? {} : { deck: completeDeck() }),
          });
        }
        return undefined;
      },
      () => json(completeDeck()),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });
    await openMoreMenuItem('Import list');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Import list');
    });
    const dialog = getOpenDialog(host);
    await typeInto(getField(dialog, 'Card list'), '4 Lightning Bolt');
    await click(getButton(dialog, 'Import'));
    await waitFor(() => {
      expect(requests.map((request) => request.dry_run)).toEqual([true, false]);
    });
  });

  it('blocks replacing when the preview has blocking issues', async () => {
    stubDeckFetch(
      async (request, url) => {
        if (url.pathname.endsWith('/decks/10/import')) {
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
        if (url.pathname.endsWith('/decks/10/import') && request.method === 'POST') {
          return json({});
        }
        return undefined;
      },
      () => json(completeDeck()),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });
    await openMoreMenuItem('Import list');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Import list');
    });
    const dialog = getOpenDialog(host);
    await click(getButton(dialog, 'Replace cards'));
    await typeInto(getField(dialog, 'Card list'), '4 Missing Card');
    await waitFor(() => {
      expect(getButton(dialog, 'Preview').disabled).toBe(false);
    });
    await click(getButton(dialog, 'Preview'));
    await waitFor(() => {
      expect(dialog.textContent).toContain('Fix the blocking issues before replacing.');
      expect(dialog.textContent).toContain('This format does not allow commanders');
      expect(getButton(dialog, 'Import').disabled).toBe(true);
    });
  });

  it('previews and imports from an Archidekt URL with If-Match', async () => {
    const requests: Array<{
      body: { url?: string; mode?: string; dry_run?: boolean };
      ifMatch: string | null;
    }> = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/decks/10/import-url') && request.method === 'POST') {
          const body = JSON.parse(await request.text());
          requests.push({ body, ifMatch: request.headers.get('If-Match') });
          return json({
            dry_run: body.dry_run,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [],
            ...(body.dry_run ? {} : { deck: completeDeck({ version: 2 }) }),
          });
        }
        if (url.pathname.endsWith('/formats')) return json([]);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/10') && request.method === 'GET') {
          return json(completeDeck());
        }
        return json({});
      }),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });
    await openMoreMenuItem('Import list');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Import list');
    });
    const dialog = getOpenDialog(host);
    await click(getButton(dialog, 'Archidekt link'));
    const urlInput = dialog.querySelector<HTMLInputElement>('input[type="url"]');
    await typeInto(urlInput, 'https://archidekt.com/decks/42');
    await click(getButton(dialog, 'Preview'));
    await waitFor(() => {
      expect(dialog.textContent).toContain('1 of 1 lines resolved');
    });
    await click(getButton(dialog, 'Import'));
    await waitFor(() => {
      expect(requests.map((request) => request.body.dry_run)).toEqual([true, false]);
      expect(requests.map((request) => request.ifMatch)).toEqual([null, '1']);
    });
  });

  it('offers the text fallback when an external URL is unsupported', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/decks/10/import-url')) {
          return json(
            {
              success: false,
              error: 'IMPORT_URL_UNSUPPORTED',
              message: 'Unsupported URL',
              status: 400,
              path: '/decks/10/import-url',
              timestamp: '2026-12-18T00:00:00Z',
            },
            400,
          );
        }
        if (url.pathname.endsWith('/formats')) return json([]);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });
    await openMoreMenuItem('Import list');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Import list');
    });
    const dialog = getOpenDialog(host);
    await click(getButton(dialog, 'Archidekt link'));
    await typeInto(
      dialog.querySelector<HTMLInputElement>('input[type="url"]'),
      'https://moxfield.com/decks/abc',
    );
    await click(getButton(dialog, 'Preview'));
    await waitFor(() => {
      expect(dialog.textContent).toContain(
        'This link is not supported. Paste the deck list in the text importer.',
      );
      expect(getButton(dialog, 'Use text list')).toBeDefined();
    });
    await click(getButton(dialog, 'Use text list'));
    await waitFor(() => {
      expect(dialog.querySelector('textarea')).not.toBeNull();
    });
  });

  it('opens the private share dialog from the deck menu', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/decks/10/share-links')) {
          return json({ links: [] });
        }
        if (url.pathname.endsWith('/formats')) return json([]);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/10')) return json(completeDeck());
        return json({});
      }),
    );

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(host.querySelector('h1')?.textContent).toBe('Mono Red');
    });
    await openMoreMenuItem('Private link');
    await waitFor(() => {
      expect(getOpenDialog(host).textContent).toContain('Private share link');
      expect(getOpenDialog(host).textContent).toContain('No private links yet.');
    });
  });

  it('copies a share link for a published deck', async () => {
    stubSimpleDeckFetch(() => json(completeDeck({ status: 'published' })));
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', {
      ...window.navigator,
      clipboard: { writeText },
      share: undefined,
    });

    await renderDeckPage(host, root);
    await waitFor(() => {
      expect(getButton(host, 'Share')).toBeDefined();
    });
    await click(getButton(host, 'Share'));
    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/decks/10`);
      expect(getButton(host, 'Link copied')).toBeDefined();
    });
  });
});
