import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com', role: 'USER' },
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

describe('NotificationBell', () => {
  it('shows unread decisions and marks one read when opened', async () => {
    let marked = false;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (request.method === 'POST' && pathname.endsWith('/notifications/5/read')) {
          marked = true;
          return new Response(null, { status: 204 });
        }
        if (pathname.endsWith('/notifications')) {
          return json([
            {
              id: 5,
              deck_id: 10,
              deck_name: 'Krenko',
              type: 'deck_approved',
              note: 'Nice',
              created_at: '2026-12-13T10:00:00',
              read_at: null,
            },
          ]);
        }
        return json({});
      }),
    );

    const { NotificationBell } = await import('./NotificationBell');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <MemoryRouter>
            <NotificationBell />
          </MemoryRouter>
        </QueryClientProvider>,
      );
    });
    await settle();

    expect(host.textContent).toContain('1');
    expect(host.textContent).toContain('Deck approved');
    expect(host.textContent).toContain('Krenko');

    const link = host.querySelector<HTMLAnchorElement>('a[href="/decks/10"]');
    expect(link).not.toBeNull();
    await act(async () => link?.click());
    await settle();
    expect(marked).toBe(true);
  });
});
