import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' } as
    | { id: number; username: string; name: string; email: string }
    | null,
}));

vi.mock('../session/SessionProvider', () => ({
  useSession: () => session,
}));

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
  page_size: 100,
  total_pages: 1,
  has_next_page: false,
  has_previous_page: false,
};

const FORMATS = [{ id: 1, format_name: 'Standard', description: null }];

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

async function settle() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

function stubFetch(summaries: () => Response) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const request = toRequest(input);
    const pathname = new URL(request.url).pathname;
    if (pathname.endsWith('/formats')) return json(FORMATS);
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
    await settle();

    expect(host.textContent).toContain('Mono Red');
    expect(host.textContent).toContain('Draft');
    expect(host.textContent).toContain('Main: 4');
    expect(host.querySelector('button[aria-expanded="false"]')).not.toBeNull();
  });

  it('shows the empty state when the user has no decks', async () => {
    stubFetch(() => json({ decks: [], total_count: 0, page_info: { ...PAGE_INFO, total_pages: 0 } }));

    await render();
    await settle();

    expect(host.textContent).toContain('You have no decks yet');
  });

  it('shows the error state with a retry action', async () => {
    stubFetch(() => json({ error: 'BOOM' }, 500));

    await render();
    await settle();

    expect(host.querySelector('[role="alert"]')).not.toBeNull();
    expect(host.textContent).toContain('Retry');
  });

  it('asks anonymous visitors to sign in', async () => {
    session.status = 'anonymous';
    session.user = null;
    stubFetch(() => json({ decks: [], total_count: 0, page_info: PAGE_INFO }));

    await render();
    await settle();

    expect(host.textContent).toContain('Sign in to see your decks');
    expect(host.querySelector('a[href="/login"]')).not.toBeNull();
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
    await settle();

    expect(host.textContent).toContain('Loading your decks');

    release(json({ decks: [], total_count: 0, page_info: PAGE_INFO }));
    await settle();
  });
});
