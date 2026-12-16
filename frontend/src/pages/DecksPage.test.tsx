import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import {
  click,
  getButton,
  getByRole,
  getField,
  getOpenDialog,
  json,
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

const PAGE_INFO = {
  current_page: 0,
  page_size: 100,
  total_pages: 1,
  has_next_page: false,
  has_previous_page: false,
};

const FORMATS = [
  { id: 1, format_name: 'Standard', description: null },
  { id: 2, format_name: 'Commander', description: null, requires_commander: true },
];

function summary(overrides: Record<string, unknown> = {}) {
  return {
    id: 10,
    user_id: 1,
    deck_name: 'Mono Red',
    format: 1,
    status: 'draft',
    is_private: true,
    main_count: 4,
    sideboard_count: 2,
    maybeboard_count: 0,
    cover_art_crop_url: null,
    last_modification: '2026-12-08T10:00:00',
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

async function render() {
  const { DecksPage } = await import('./DecksPage');
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/decks']}>
          <DecksPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

function stubFetch(
  summaries: () => Response,
  folders: () => Response = () => json([]),
) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const request = toRequest(input);
    const pathname = new URL(request.url).pathname;
    if (pathname.endsWith('/formats')) return json(FORMATS);
    if (pathname.endsWith('/folders')) return folders();
    if (pathname.endsWith('/decks/summaries')) return summaries();
    return json({});
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

describe('DecksPage', () => {
  it('lists the authenticated user decks with status and counts', async () => {
    stubFetch(() => json({ decks: [summary()], total_count: 1, page_info: PAGE_INFO }));

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Mono Red');
      expect(host.textContent).toContain('Draft');
      expect(host.textContent).toContain('Main: 4');
      expect(host.querySelector('a[href="/decks/10"]')).not.toBeNull();
    });
  });

  it('prefills the duplicate name and blocks an empty copy', async () => {
    stubFetch(() => json({ decks: [summary()], total_count: 1, page_info: PAGE_INFO }));

    await render();
    await waitFor(() => {
      expect(getButton(host, 'Duplicate')).toBeDefined();
    });

    await click(getButton(host, 'Duplicate'));
    await waitFor(() => {
      expect(getOpenDialog(host)).toBeDefined();
    });
    const dialog = getOpenDialog(host);
    const input = dialog.querySelector<HTMLInputElement>('input[placeholder="Copy name"]');
    expect(input?.value).toBe('Mono Red (duplicate)');

    const submitButton = Array.from(dialog.querySelectorAll<HTMLButtonElement>('button')).find(
      (button) => button.textContent === 'Duplicate' && button.type === 'submit',
    );
    expect(submitButton?.disabled).toBe(false);

    await typeInto(input, '   ');
    expect(input?.value).toBe('   ');
    await waitFor(() => {
      const disabled = Array.from(dialog.querySelectorAll<HTMLButtonElement>('button')).find(
        (button) => button.textContent === 'Duplicate' && button.type === 'submit',
      )?.disabled;
      expect(disabled).toBe(true);
    });
  });

  it('hides the sideboard count for commander decks', async () => {
    stubFetch(() =>
      json({
        decks: [
          summary({ id: 12, deck_name: 'Krenko', format: 2, main_count: 100, sideboard_count: 0 }),
        ],
        total_count: 1,
        page_info: PAGE_INFO,
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Main: 100');
      expect(host.textContent).not.toContain('Sideboard: 0');
    });
  });

  it('shows big folder cards and opens their decks', async () => {
    stubFetch(
      () =>
        json({
          decks: [summary({ id: 11, deck_name: 'Dragones', folder_id: 2 })],
          total_count: 1,
          page_info: PAGE_INFO,
        }),
      () =>
        json([
          {
            id: 2,
            user_id: 1,
            name: 'Torneo',
            parent_id: null,
            creation_date: '2026-12-09T10:00:00',
            last_modification: '2026-12-09T10:00:00',
          },
          {
            id: 3,
            user_id: 1,
            name: 'Commander',
            parent_id: 2,
            creation_date: '2026-12-09T10:00:00',
            last_modification: '2026-12-09T10:00:00',
          },
        ]),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Torneo');
      expect(host.textContent).toContain('1 deck');
      expect(host.textContent).not.toContain('Dragones');
    });

    const folderItem = Array.from(host.querySelectorAll('li')).find(
      (item) => item.querySelector('h2')?.textContent === 'Torneo',
    );
    expect(folderItem?.querySelector('details[data-card-menu]')).not.toBeNull();

    const open = Array.from(host.querySelectorAll('a')).find(
      (link) => link.textContent === 'Torneo',
    );
    await click(open);
    await waitFor(() => {
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).toContain('Commander');
      expect(host.textContent).toContain('0 decks');
      expect(host.textContent).not.toContain('Folder: Torneo');
    });
  });

  it('shows the empty state when the user has no decks', async () => {
    stubFetch(() => json({ decks: [], total_count: 0, page_info: { ...PAGE_INFO, total_pages: 0 } }));

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('You have no decks yet');
    });
  });

  it('filters the library by name and status without refetching', async () => {
    const fetchMock = stubFetch(() =>
      json({
        decks: [
          summary(),
          summary({ id: 11, deck_name: 'Dragones', status: 'published' }),
          summary({ id: 12, deck_name: 'En cola', status: 'pending_review' }),
        ],
        total_count: 3,
        page_info: PAGE_INFO,
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Dragones');
    });

    const search = getField<HTMLInputElement>(
      host,
      'Search decks',
    );
    await typeInto(search, 'drag');
    await waitFor(() => {
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).not.toContain('Mono Red');
    });

    await typeInto(search, '');
    await click(getButton(host, 'Published'));
    await waitFor(() => {
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).not.toContain('Mono Red');
      expect(host.textContent).not.toContain('En cola');
    });

    await click(getButton(host, 'In review'));
    await waitFor(() => {
      expect(host.textContent).toContain('En cola');
      expect(host.textContent).not.toContain('Dragones');
      expect(host.textContent).not.toContain('Mono Red');
    });
    expect(fetchMock).toHaveBeenCalledTimes(3);
  });

  it('imports a list into a new deck from the library', async () => {
    const requests: Array<{ path: string; body: Record<string, unknown> }> = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/formats')) return json(FORMATS);
        if (pathname.endsWith('/folders')) return json([]);
        if (pathname.endsWith('/decks/summaries')) {
          return json({ decks: [], total_count: 0, page_info: { ...PAGE_INFO, total_pages: 0 } });
        }
        if (pathname.endsWith('/decks') && request.method === 'POST') {
          requests.push({ path: pathname, body: JSON.parse(await request.text()) });
          return json({ id: 99, user_id: 1, deck_name: 'Imported', format: 1 }, 201);
        }
        if (pathname.endsWith('/decks/99/import')) {
          const body = JSON.parse(await request.text());
          requests.push({ path: pathname, body });
          return json({
            dry_run: body.dry_run,
            summary: { lines: 1, resolved: 1, unresolved: 0, ignored: 0 },
            issues: [],
            ...(body.dry_run
              ? {}
              : {
                  deck: {
                    id: 99,
                    user_id: 1,
                    deck_name: 'Imported',
                    format: 1,
                    main_board: [],
                    side_board: [],
                    maybe_board: [],
                  },
                }),
          });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(getButton(host, 'Import list')).toBeDefined();
    });

    await click(getButton(host, 'Import list'));
    await waitFor(() => {
      expect(getOpenDialog(host)).toBeDefined();
    });
    const dialog = getOpenDialog(host);
    const name = dialog.querySelector<HTMLInputElement>('input[maxlength="100"]');
    await typeInto(name, 'Imported');
    const textarea = getField<HTMLTextAreaElement>(dialog, 'Card list');
    await typeInto(textarea, '4 Lightning Bolt');
    await waitFor(() => {
      expect(getButton(dialog, 'Preview').disabled).toBe(false);
    });
    await click(getButton(dialog, 'Preview'));
    await waitFor(() => {
      expect(dialog.textContent).toContain('1 of 1 lines resolved');
    });
    await click(getButton(dialog, 'Import'));
    await waitFor(() => {
      expect(requests).toHaveLength(3);
    });

    expect(requests[0]?.path).toContain('/decks');
    expect(requests[0]?.body).toMatchObject({ deck_name: 'Imported', format: 1 });
    expect(requests[1]?.body).toMatchObject({
      text: '4 Lightning Bolt',
      mode: 'replace',
      dry_run: true,
    });
    expect(requests[2]?.body).toMatchObject({
      text: '4 Lightning Bolt',
      mode: 'replace',
      dry_run: false,
    });
  });

  it('closes the deck actions menu when clicking elsewhere or pressing Escape', async () => {
    stubFetch(() => json({ decks: [summary()], total_count: 1, page_info: PAGE_INFO }));

    await render();
    await waitFor(() => {
      expect(host.querySelector('details[data-card-menu]')).not.toBeNull();
    });

    const details = host.querySelector<HTMLDetailsElement>('details[data-card-menu]');
    expect(details).not.toBeNull();
    details!.open = true;
    await act(async () => {
      document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }));
    });
    expect(details!.open).toBe(false);

    details!.open = true;
    await act(async () => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    });
    expect(details!.open).toBe(false);
  });

  it('shows the error state with a retry action', async () => {
    stubFetch(() => json({ error: 'BOOM' }, 500));

    await render();
    await waitFor(() => {
      expect(getByRole(host, 'alert')).toBeDefined();
      expect(host.textContent).toContain('Retry');
    });
  });

  it('asks anonymous visitors to sign in', async () => {
    session.status = 'anonymous';
    session.user = null;
    stubFetch(() => json({ decks: [], total_count: 0, page_info: PAGE_INFO }));

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Sign in to see your decks');
      expect(host.querySelector('a[href="/login"]')).not.toBeNull();
    });
  });

  it('shows a loading status while the summaries are in flight', async () => {
    let release: (response: Response) => void = () => undefined;
    const pending = new Promise<Response>((resolve) => {
      release = resolve;
    });
    const fetchMock = stubFetch(() => json({ decks: [], total_count: 0, page_info: PAGE_INFO }));
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      const pathname = new URL(request.url).pathname;
      if (pathname.endsWith('/formats')) return json(FORMATS);
      return pending;
    });

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Loading your decks');
    });

    release(json({ decks: [], total_count: 0, page_info: PAGE_INFO }));
    await waitFor(() => {
      expect(host.textContent).toContain('You have no decks yet');
    });
  });
});
