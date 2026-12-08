import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

async function load() {
  vi.resetModules();
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  const React = await import('react');
  const { createRoot } = await import('react-dom/client');
  const session = await import('./SessionProvider');
  return { React, act: React.act, createRoot, ...session };
}

describe('SessionProvider restore flow', () => {
  beforeEach(() => {
    localStorage.clear();
    delete (navigator as unknown as { locks?: unknown }).locks;
    (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
    localStorage.clear();
    delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
  });

  it('refreshes once and authenticates the user', async () => {
    localStorage.setItem('mtg.session', '1');
    const { React, act, createRoot, SessionProvider, useSession } = await load();
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      const url = new URL(request.url);
      if (url.pathname.endsWith('/auth/refresh')) {
        return json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 });
      }
      if (url.pathname.endsWith('/auth/me')) {
        return request.headers.get('Authorization') === 'Bearer fresh'
          ? json({ id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' })
          : json({ error: 'UNAUTHORIZED' }, 401);
      }
      return json({});
    });
    vi.stubGlobal('fetch', fetchMock);

    const seen: string[] = [];
    function Probe() {
      const { status } = useSession();
      React.useEffect(() => {
        seen.push(status);
      }, [status]);
      return null;
    }

    const host = document.createElement('div');
    document.body.append(host);
    const root = createRoot(host);
    await act(async () => {
      root.render(React.createElement(SessionProvider, null, React.createElement(Probe)));
    });
    await settle(act);

    expect(seen.at(-1)).toBe('authenticated');
    expect(localStorage.getItem('mtg.session')).toBe('1');

    act(() => root.unmount());
    host.remove();
  });

  it('clears the session when the retried request is still unauthorized', async () => {
    localStorage.setItem('mtg.session', '1');
    const { React, act, createRoot, SessionProvider, useSession } = await load();
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      const url = new URL(request.url);
      if (url.pathname.endsWith('/auth/refresh')) {
        return json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 });
      }
      return json({ error: 'UNAUTHORIZED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);

    const seen: string[] = [];
    function Probe() {
      const { status } = useSession();
      React.useEffect(() => {
        seen.push(status);
      }, [status]);
      return null;
    }

    const host = document.createElement('div');
    document.body.append(host);
    const root = createRoot(host);
    await act(async () => {
      root.render(React.createElement(SessionProvider, null, React.createElement(Probe)));
    });
    await settle(act);

    expect(seen.at(-1)).toBe('anonymous');
    expect(localStorage.getItem('mtg.session')).toBeNull();

    act(() => root.unmount());
    host.remove();
  });
});

async function settle(act: (callback: () => Promise<void>) => Promise<void>) {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}
