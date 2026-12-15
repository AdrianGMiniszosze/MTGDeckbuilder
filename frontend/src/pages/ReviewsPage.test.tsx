import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'admin', name: 'Admin', email: 'admin@example.com', role: 'ADMIN' },
}));

vi.mock('../session/SessionProvider', () => ({ useSession: () => session }));

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

const PAGE_INFO = {
  current_page: 0,
  page_size: 20,
  total_pages: 1,
  has_next_page: false,
  has_previous_page: false,
};

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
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

async function settle() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

describe('ReviewsPage', () => {
  it('lists pending decks and approves one', async () => {
    let approved = false;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (pathname.endsWith('/decks/10/validation')) {
          return json({
            deck_id: 10,
            status: 'pending_review',
            validation_status: 'illegal',
            issues: [
              {
                severity: 'error',
                code: 'MAX_COPIES_EXCEEDED',
                message: 'Lightning Bolt: 5 copies exceed the limit of 4.',
              },
              {
                severity: 'warning',
                code: 'LEGALITY_UNKNOWN',
                message: 'Some cards have no legality data.',
              },
            ],
          });
        }
        if (request.method === 'POST' && pathname.endsWith('/decks/10/review')) {
          approved = true;
          return json({ id: 10, deck_name: 'Krenko', status: 'published' });
        }
        if (pathname.endsWith('/decks/summaries')) {
          return json({
            decks: [
              {
                id: 10,
                user_id: 2,
                deck_name: 'Krenko',
                format: 2,
                status: 'pending_review',
                main_count: 100,
                sideboard_count: 0,
                maybeboard_count: 0,
                submitted_at: '2026-12-13T10:00:00',
                error_count: 2,
                warning_count: 1,
              },
            ],
            total_count: 1,
            page_info: PAGE_INFO,
          });
        }
        if (pathname.endsWith('/formats')) {
          return json([{ id: 2, format_name: 'Commander', description: null }]);
        }
        return json({});
      }),
    );

    const { ReviewsPage } = await import('./ReviewsPage');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <MemoryRouter>
            <ReviewsPage />
          </MemoryRouter>
        </QueryClientProvider>,
      );
    });
    await settle();

    expect(host.textContent).toContain('Krenko');
    expect(host.textContent).toContain('Commander');
    expect(host.textContent).toContain('2 errors');
    expect(host.textContent).toContain('1 warning');

    const details = host.querySelector<HTMLDetailsElement>('details');
    expect(details).not.toBeNull();
    await act(async () => {
      details?.querySelector<HTMLElement>('summary')?.click();
    });
    await settle();
    expect(host.textContent).toContain('You exceed the maximum number of copies allowed.');
    expect(host.textContent).toContain('5 copies exceed the limit');
    expect(host.textContent).toContain('There is no legality data for this card');
    expect(host.querySelector('a[href="/decks/10?from=reviews"]')).not.toBeNull();

    const approve = Array.from(host.querySelectorAll('button')).find(
      (button) => button.textContent === 'Approve',
    );
    await act(async () => approve?.click());
    await settle();
    expect(approved).toBe(true);
  });

  it('paginates the pending review queue', async () => {
    const pages: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/decks/summaries')) {
          const page = url.searchParams.get('pagenumber') ?? '0';
          pages.push(page);
          return json({
            decks: [
              {
                id: page === '0' ? 10 : 11,
                user_id: 2,
                deck_name: page === '0' ? 'First pending' : 'Second pending',
                format: 2,
                status: 'pending_review',
              },
            ],
            total_count: 2,
            page_info: {
              current_page: Number(page),
              page_size: 20,
              total_pages: 2,
              has_next_page: page === '0',
              has_previous_page: page === '1',
            },
          });
        }
        if (url.pathname.endsWith('/formats')) return json([]);
        return json({});
      }),
    );

    const { ReviewsPage } = await import('./ReviewsPage');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <MemoryRouter>
            <ReviewsPage />
          </MemoryRouter>
        </QueryClientProvider>,
      );
    });
    await settle();
    expect(host.textContent).toContain('First pending');

    const next = Array.from(host.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Next'),
    );
    await act(async () => next?.click());
    await settle();

    expect(host.textContent).toContain('Second pending');
    expect(pages).toEqual(['0', '1']);
  });
});
