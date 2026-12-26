import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { json, toRequest } from '../test/helpers';

async function load() {
  vi.resetModules();
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  const React = await import('react');
  const { createRoot } = await import('react-dom/client');
  const session = await import('./SessionProvider');
  const auth = await import('../api/auth');
  return { React, act: React.act, createRoot, ...session, ...auth };
}

function authenticatedFetch(seen: { refresh: number; me: number }) {
  return vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    const url = new URL(request.url);
    if (url.pathname.endsWith('/auth/refresh')) {
      seen.refresh += 1;
      return json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 });
    }
    if (url.pathname.endsWith('/auth/me')) {
      seen.me += 1;
      return request.headers.get('Authorization') === 'Bearer fresh'
        ? json({ id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' })
        : json({ error: 'UNAUTHORIZED' }, 401);
    }
    return json({});
  });
}

async function waitForSession(
  act: (callback: () => Promise<void>) => Promise<void>,
  check: () => void,
  timeout = 2000,
): Promise<void> {
  await vi.waitFor(
    async () => {
      await act(async () => {
        await Promise.resolve();
      });
      check();
    },
    { timeout, interval: 10 },
  );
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
    const seenCalls = { refresh: 0, me: 0 };
    vi.stubGlobal('fetch', authenticatedFetch(seenCalls));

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
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('authenticated');
    });

    expect(localStorage.getItem('mtg.session')).toBe('1');
    expect(seenCalls.refresh).toBe(1);
    expect(seenCalls.me).toBe(1);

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
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('anonymous');
    });

    expect(localStorage.getItem('mtg.session')).toBeNull();

    act(() => root.unmount());
    host.remove();
  });

  it('keeps the authenticated session visible on logout failure and clears it on retry', async () => {
    localStorage.setItem('mtg.session', '1');
    const { React, act, createRoot, SessionProvider, useSession } = await load();
    let logoutAttempts = 0;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/auth/refresh')) {
          return json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 });
        }
        if (url.pathname.endsWith('/auth/me')) {
          return json({ id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' });
        }
        if (url.pathname.endsWith('/auth/logout')) {
          logoutAttempts += 1;
          return logoutAttempts === 1 ? json({ error: 'RATE_LIMIT_EXCEEDED' }, 429) : new Response(null, { status: 204 });
        }
        return json({}, 404);
      }),
    );

    function Probe() {
      const session = useSession();
      const logoutStatus = (session as unknown as { logoutStatus?: string }).logoutStatus;
      return React.createElement(
        'div',
        null,
        React.createElement('span', { role: 'status' }, `${session.status}:${logoutStatus ?? 'idle'}`),
        React.createElement('button', { onClick: () => void session.signOut() }, 'Sign out'),
      );
    }

    const host = document.createElement('div');
    document.body.append(host);
    const root = createRoot(host);
    await act(async () => {
      root.render(React.createElement(SessionProvider, null, React.createElement(Probe)));
    });
    await waitForSession(act, () => {
      expect(host.querySelector('[role="status"]')?.textContent).toContain('authenticated:');
    });

    await act(async () => {
      host.querySelector('button')?.click();
    });
    await waitForSession(act, () => {
      expect(host.querySelector('[role="status"]')?.textContent).toBe('authenticated:failed');
    });
    expect(localStorage.getItem('mtg.session')).toBe('1');

    await act(async () => {
      host.querySelector('button')?.click();
    });
    await waitForSession(act, () => {
      expect(host.querySelector('[role="status"]')?.textContent).toBe('anonymous:idle');
    });
    expect(localStorage.getItem('mtg.session')).toBeNull();
    expect(logoutAttempts).toBe(2);

    act(() => root.unmount());
    host.remove();
  });

  it('bootstraps only once under StrictMode double effects', async () => {
    localStorage.setItem('mtg.session', '1');
    const { React, act, createRoot, SessionProvider, useSession } = await load();
    const calls = { refresh: 0, me: 0 };
    vi.stubGlobal('fetch', authenticatedFetch(calls));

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
      root.render(
        React.createElement(
          React.StrictMode,
          null,
          React.createElement(SessionProvider, null, React.createElement(Probe)),
        ),
      );
    });
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('authenticated');
    });

    expect(calls.refresh).toBe(1);
    expect(calls.me).toBe(1);
    expect(seen.filter((status) => status === 'authenticated')).toHaveLength(1);

    act(() => root.unmount());
    host.remove();
  });

  it('reuses the cached bootstrap on unmount and remount (double mount)', async () => {
    localStorage.setItem('mtg.session', '1');
    const { React, act, createRoot, SessionProvider, useSession } = await load();
    const calls = { refresh: 0, me: 0 };
    vi.stubGlobal('fetch', authenticatedFetch(calls));

    const seen: string[] = [];
    function Probe() {
      const { status } = useSession();
      React.useEffect(() => {
        seen.push(status);
      }, [status]);
      return null;
    }

    const firstHost = document.createElement('div');
    document.body.append(firstHost);
    const firstRoot = createRoot(firstHost);
    await act(async () => {
      firstRoot.render(React.createElement(SessionProvider, null, React.createElement(Probe)));
    });
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('authenticated');
    });
    act(() => firstRoot.unmount());
    firstHost.remove();

    const secondHost = document.createElement('div');
    document.body.append(secondHost);
    const secondRoot = createRoot(secondHost);
    await act(async () => {
      secondRoot.render(React.createElement(SessionProvider, null, React.createElement(Probe)));
    });
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('authenticated');
    });
    expect(calls.refresh).toBe(1);
    expect(calls.me).toBe(1);

    act(() => secondRoot.unmount());
    secondHost.remove();
  });

  it('shares one bootstrapSession promise across concurrent callers', async () => {
    localStorage.setItem('mtg.session', '1');
    const { bootstrapSession } = await load();
    let refreshCalls = 0;
    let meCalls = 0;
    let releaseRefresh: (response: Response) => void = () => undefined;
    const pendingRefresh = new Promise<Response>((resolve) => {
      releaseRefresh = resolve;
    });
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        if (url.pathname.endsWith('/auth/refresh')) {
          refreshCalls += 1;
          return pendingRefresh;
        }
        if (url.pathname.endsWith('/auth/me')) {
          meCalls += 1;
          return json({ id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' });
        }
        return json({});
      }),
    );

    const first = bootstrapSession();
    const second = bootstrapSession();
    expect(second).toBe(first);
    await vi.waitFor(() => {
      expect(refreshCalls).toBe(1);
    });

    releaseRefresh(json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 }));
    const [firstUser, secondUser] = await Promise.all([first, second]);

    expect(firstUser).toMatchObject({ id: 1, username: 'demo' });
    expect(secondUser).toEqual(firstUser);
    expect(refreshCalls).toBe(1);
    expect(meCalls).toBe(1);
  });

  it('returns null without a request when there is no session hint', async () => {
    const { bootstrapSession } = await load();
    const fetchMock = vi.fn(async () => json({}));
    vi.stubGlobal('fetch', fetchMock);

    expect(await bootstrapSession()).toBeNull();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('restores the session when another tab signs in (storage event)', async () => {
    const { React, act, createRoot, SessionProvider, useSession } = await load();
    const calls = { refresh: 0, me: 0 };
    vi.stubGlobal('fetch', authenticatedFetch(calls));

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
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('anonymous');
    });

    localStorage.setItem('mtg.session', '1');
    await act(async () => {
      window.dispatchEvent(
        new StorageEvent('storage', { key: 'mtg.session', newValue: '1' }),
      );
    });
    await waitForSession(act, () => {
      expect(seen.at(-1)).toBe('authenticated');
    });
    expect(calls.refresh).toBe(1);

    act(() => root.unmount());
    host.remove();
  });
});
