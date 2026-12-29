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

  it('keeps folder cards and counts from the unfiltered library when filters are active', async () => {
    const requests: URL[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) {
          return json([
            {
              id: 2,
              user_id: 1,
              name: 'Torneo',
              parent_id: null,
              creation_date: '2026-12-09T10:00:00',
              last_modification: '2026-12-09T10:00:00',
            },
          ]);
        }
        if (url.pathname.endsWith('/decks/summaries')) {
          requests.push(url);
          if (url.searchParams.get('status') === 'published') {
            return json({
              decks: [summary({ id: 11, status: 'published', folder_id: 2 })],
              total_count: 1,
              page_info: PAGE_INFO,
            });
          }
          return json({
            decks: [summary(), summary({ id: 11, status: 'published', folder_id: 2 })],
            total_count: 2,
            page_info: PAGE_INFO,
          });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Torneo');
      expect(host.textContent).toContain('1 deck');
    });

    await click(getButton(host, 'Published'));
    await waitFor(() => {
      expect(requests.some((url) => url.searchParams.get('status') === 'published')).toBe(true);
      expect(host.textContent).toContain('Torneo');
      expect(host.textContent).toContain('1 deck');
    });
  });

  it('shows the empty state when the user has no decks', async () => {
    stubFetch(() => json({ decks: [], total_count: 0, page_info: { ...PAGE_INFO, total_pages: 0 } }));

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('You have no decks yet');
    });
  });

  it('filters the library by name, status and issues on the server', async () => {
    const summaryRequests: URL[] = [];
    const all = [
      summary(),
      summary({ id: 11, deck_name: 'Dragones', status: 'published' }),
      summary({ id: 12, deck_name: 'En cola', status: 'pending_review' }),
    ];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/summaries')) {
          summaryRequests.push(url);
          const name = url.searchParams.get('name');
          const status = url.searchParams.get('status');
          const hasIssues = url.searchParams.get('has_issues');
          let decks = all;
          if (name) decks = decks.filter((deck) => deck.deck_name.toLowerCase().includes(name.toLowerCase()));
          if (status) decks = decks.filter((deck) => deck.status === status);
          if (hasIssues === 'true') decks = [summary({ id: 13, deck_name: 'Con avisos' })];
          return json({ decks, total_count: decks.length, page_info: PAGE_INFO });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).toContain('Mono Red');
    });
    expect(summaryRequests[0]?.searchParams.get('include_validation')).toBe('true');
    expect(summaryRequests[0]?.searchParams.get('name')).toBeNull();

    const search = getField<HTMLInputElement>(host, 'Search decks');
    await typeInto(search, 'drag');
    await waitFor(() => {
      expect(
        summaryRequests.some(
          (url) =>
            url.searchParams.get('name') === 'drag' &&
            url.searchParams.get('include_validation') === 'true',
        ),
      ).toBe(true);
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).not.toContain('Mono Red');
    });

    await typeInto(search, '');
    await click(getButton(host, 'Published'));
    await waitFor(() => {
      expect(
        summaryRequests.some(
          (url) =>
            url.searchParams.get('status') === 'published' &&
            url.searchParams.get('include_validation') === 'true',
        ),
      ).toBe(true);
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).not.toContain('Mono Red');
      expect(host.textContent).not.toContain('En cola');
    });

    await click(getButton(host, 'In review'));
    await waitFor(() => {
      expect(
        summaryRequests.some((url) => url.searchParams.get('status') === 'pending_review'),
      ).toBe(true);
      expect(host.textContent).toContain('En cola');
      expect(host.textContent).not.toContain('Dragones');
      expect(host.textContent).not.toContain('Mono Red');
    });

    await click(getButton(host, 'All'));
    await click(getButton(host, 'With issues'));
    await waitFor(() => {
      expect(
        summaryRequests.some(
          (url) =>
            url.searchParams.get('has_issues') === 'true' &&
            url.searchParams.get('include_validation') === 'true',
        ),
      ).toBe(true);
      expect(getButton(host, 'With issues').getAttribute('aria-pressed')).toBe('true');
      expect(host.textContent).toContain('Con avisos');
      expect(host.textContent).not.toContain('Dragones');
    });
  });

  it('clears name, status and issues filters and returns to the unfiltered request', async () => {
    const summaryRequests: URL[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/summaries')) {
          summaryRequests.push(url);
          const name = url.searchParams.get('name');
          const status = url.searchParams.get('status');
          const hasIssues = url.searchParams.get('has_issues');
          if (name || status || hasIssues) {
            return json({ decks: [], total_count: 0, page_info: { ...PAGE_INFO, total_pages: 0 } });
          }
          return json({ decks: [summary()], total_count: 1, page_info: PAGE_INFO });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Mono Red');
    });
    await typeInto(getField(host, 'Search decks'), 'missing');
    await click(getButton(host, 'Draft'));
    await click(getButton(host, 'With issues'));
    await waitFor(() => {
      expect(host.textContent).toContain('No decks match');
      expect(getButton(host, 'Clear filters')).toBeDefined();
    });
    await click(getButton(host, 'Clear filters'));
    await waitFor(() => {
      expect(host.textContent).toContain('Mono Red');
      expect(getField<HTMLInputElement>(host, 'Search decks').value).toBe('');
      expect(getButton(host, 'All').getAttribute('aria-pressed')).toBe('true');
      expect(getButton(host, 'With issues').getAttribute('aria-pressed')).toBe('false');
    });
    expect(summaryRequests.some((url) => !url.searchParams.get('name') && !url.searchParams.get('status') && !url.searchParams.get('has_issues'))).toBe(true);
  });

  it('shows validation status and counts only when the summary reports them', async () => {
    stubFetch(() =>
      json({
        decks: [
          summary({
            id: 10,
            deck_name: 'Con errores',
            validation_status: 'illegal',
            error_count: 2,
            warning_count: 1,
          }),
          summary({
            id: 11,
            deck_name: 'Sin avisos',
            validation_status: 'legal',
            error_count: 0,
            warning_count: 0,
          }),
          summary({
            id: 12,
            deck_name: 'Sin validacion',
            validation_status: null,
            error_count: null,
            warning_count: null,
          }),
        ],
        total_count: 3,
        page_info: PAGE_INFO,
      }),
    );

    await render();
    await waitFor(() => {
      const text = host.textContent ?? '';
      expect(text).toContain('Con errores');
      expect(text).toContain('Illegal');
      expect(text).toContain('2 errors');
      expect(text).toContain('1 warning');
      expect(text).toContain('Sin avisos');
      expect(text).toContain('Legal');
      expect(text).toContain('Sin validacion');
      expect(text).not.toContain('0 errors');
      expect(text).not.toContain('0 warnings');
      expect(text).not.toContain('0 avisos');
    });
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

  it('loads a large library lazily instead of downloading every page', async () => {
    const summaryRequests: URL[] = [];
    const total = 250;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/summaries')) {
          summaryRequests.push(url);
          const page = Number(url.searchParams.get('pagenumber') ?? '0');
          const pageSize = Number(url.searchParams.get('pagesize') ?? '20');
          const start = page * pageSize;
          const decks = Array.from(
            { length: Math.max(0, Math.min(pageSize, total - start)) },
            (_, index) => summary({ id: start + index + 1, deck_name: `Deck ${start + index + 1}` }),
          );
          const totalPages = Math.ceil(total / pageSize);
          return json({
            decks,
            total_count: total,
            page_info: {
              current_page: page,
              page_size: pageSize,
              total_pages: totalPages,
              has_next_page: page < totalPages - 1,
              has_previous_page: page > 0,
            },
          });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Deck 1');
      expect(host.textContent).toContain('250 decks');
    });
    expect(summaryRequests).toHaveLength(1);
    expect(summaryRequests[0]?.searchParams.get('pagenumber')).toBe('0');
    expect(summaryRequests[0]?.searchParams.get('pagesize')).toBe('100');
    expect(host.textContent).not.toContain('Deck 101');

    await click(getButton(host, 'Load more'));
    await waitFor(() => {
      expect(summaryRequests).toHaveLength(2);
      expect(summaryRequests[1]?.searchParams.get('pagenumber')).toBe('1');
      expect(host.textContent).toContain('Deck 1');
      expect(host.textContent).toContain('Deck 101');
      expect(host.textContent).not.toContain('Deck 201');
    });
    expect(summaryRequests.some((url) => url.searchParams.get('pagenumber') === '2')).toBe(false);

    await click(getButton(host, 'Load more'));
    await waitFor(() => {
      expect(summaryRequests).toHaveLength(3);
      expect(summaryRequests[2]?.searchParams.get('pagenumber')).toBe('2');
      expect(host.textContent).toContain('Deck 250');
    });
    expect(host.textContent).not.toContain('Load more');
  });

  it('resets lazy paging when a server filter changes', async () => {
    const summaryRequests: URL[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/summaries')) {
          summaryRequests.push(url);
          if (url.searchParams.get('status') === 'published') {
            return json({
              decks: [summary({ id: 11, deck_name: 'Dragones', status: 'published' })],
              total_count: 1,
              page_info: PAGE_INFO,
            });
          }
          const page = Number(url.searchParams.get('pagenumber') ?? '0');
          return json({
            decks: [summary({ id: page + 1, deck_name: `Deck ${page + 1}` })],
            total_count: 2,
            page_info: {
              ...PAGE_INFO,
              current_page: page,
              total_pages: 2,
              has_next_page: page === 0,
            },
          });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Deck 1');
    });
    await click(getButton(host, 'Load more'));
    await waitFor(() => {
      expect(host.textContent).toContain('Deck 2');
    });

    await click(getButton(host, 'Published'));
    await waitFor(() => {
      expect(
        summaryRequests.some(
          (url) =>
            url.searchParams.get('status') === 'published' &&
            url.searchParams.get('pagenumber') === '0',
        ),
      ).toBe(true);
      expect(host.textContent).toContain('Dragones');
      expect(host.textContent).not.toContain('Deck 2');
    });
  });

  it('does not misreport folder counts or empty folders while more pages remain', async () => {
    const total = 150;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) {
          return json([
            {
              id: 2,
              user_id: 1,
              name: 'Torneo',
              parent_id: null,
              creation_date: '2026-12-09T10:00:00',
              last_modification: '2026-12-09T10:00:00',
            },
          ]);
        }
        if (url.pathname.endsWith('/decks/summaries')) {
          const page = Number(url.searchParams.get('pagenumber') ?? '0');
          const pageSize = Number(url.searchParams.get('pagesize') ?? '20');
          const start = page * pageSize;
          const decks = Array.from(
            { length: Math.max(0, Math.min(pageSize, total - start)) },
            (_, index) =>
              summary({
                id: start + index + 1,
                deck_name: `Deck ${start + index + 1}`,
                folder_id: start + index + 1 === 101 ? 2 : null,
              }),
          );
          const totalPages = Math.ceil(total / pageSize);
          return json({
            decks,
            total_count: total,
            page_info: {
              current_page: page,
              page_size: pageSize,
              total_pages: totalPages,
              has_next_page: page < totalPages - 1,
              has_previous_page: page > 0,
            },
          });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Deck 1');
      expect(host.textContent).toContain('Torneo');
    });
    const folderItem = Array.from(host.querySelectorAll('li')).find(
      (item) => item.querySelector('h2')?.textContent === 'Torneo',
    );
    expect(folderItem?.textContent).not.toContain('0 decks');
    expect(folderItem?.textContent).not.toContain('1 deck');

    const open = Array.from(host.querySelectorAll('a')).find(
      (link) => link.textContent === 'Torneo',
    );
    await click(open);
    await waitFor(() => {
      expect(host.textContent).toContain('More decks may be in this folder');
      expect(host.textContent).toContain('Load more');
      expect(host.textContent).not.toContain('This folder is empty');
    });

    await click(getButton(host, 'Load more'));
    await waitFor(() => {
      expect(host.textContent).toContain('Deck 101');
      expect(host.textContent).not.toContain('More decks may be in this folder');
    });

    const crumbs = host.querySelector('nav[aria-label="Folder path"]');
    const home = Array.from(crumbs?.querySelectorAll('a') ?? []).find(
      (link) => link.textContent === 'My decks',
    );
    await click(home);
    await waitFor(() => {
      const card = Array.from(host.querySelectorAll('li')).find(
        (item) => item.querySelector('h2')?.textContent === 'Torneo',
      );
      expect(card?.textContent).toContain('1 deck');
    });
  });

  it('shows a specific translated message when validation filtering hits the 1000-deck limit', async () => {
    const summaryRequests: URL[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/formats')) return json(FORMATS);
        if (url.pathname.endsWith('/folders')) return json([]);
        if (url.pathname.endsWith('/decks/summaries')) {
          summaryRequests.push(url);
          return json(
            {
              error: 'INVALID_PARAMETER',
              message: 'The validation filter matches too many visible decks; narrow the filters',
            },
            400,
          );
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('A query parameter is not valid.');
    });
    expect(host.textContent).not.toContain('Too many visible decks match the validation filter');

    await click(getButton(host, 'With issues'));
    await waitFor(() => {
      expect(summaryRequests.some((url) => url.searchParams.get('has_issues') === 'true')).toBe(
        true,
      );
      const alert = getByRole(host, 'alert');
      expect(alert.textContent).toContain(
        'Too many visible decks match the validation filter (limit: 1000). Narrow the filters, for example with a name or status, and try again.',
      );
      expect(alert.textContent).not.toContain('A query parameter is not valid.');
    });

    await act(async () => {
      await i18n.changeLanguage('es');
    });
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain(
        'Hay demasiados mazos visibles para el filtro de validación (límite: 1000). Acota los filtros, por ejemplo con un nombre o estado, e inténtalo de nuevo.',
      );
    });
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
