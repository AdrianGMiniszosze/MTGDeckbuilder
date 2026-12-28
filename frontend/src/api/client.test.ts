import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { deferred } from '../test/helpers';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

async function loadModules() {
  vi.resetModules();
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api-proxy');
  const tokenStore = await import('./tokenStore');
  const clientModule = await import('./client');
  return { ...tokenStore, ...clientModule };
}

class InMemoryBroadcastChannel {
  static channels = new Set<InMemoryBroadcastChannel>();
  readonly name: string;
  private readonly listeners = new Set<(event: MessageEvent) => void>();
  private closed = false;

  constructor(name: string) {
    this.name = name;
    InMemoryBroadcastChannel.channels.add(this);
  }

  addEventListener(type: string, listener: (event: MessageEvent) => void) {
    if (type === 'message') this.listeners.add(listener);
  }

  removeEventListener(type: string, listener: (event: MessageEvent) => void) {
    if (type === 'message') this.listeners.delete(listener);
  }

  postMessage(data: unknown) {
    for (const channel of [...InMemoryBroadcastChannel.channels]) {
      if (channel === this || channel.closed || channel.name !== this.name) continue;
      queueMicrotask(() => {
        if (channel.closed) return;
        for (const listener of channel.listeners) listener({ data } as MessageEvent);
      });
    }
  }

  close() {
    this.closed = true;
    InMemoryBroadcastChannel.channels.delete(this);
  }
}

async function getProtected(client: Awaited<ReturnType<typeof loadModules>>['client']) {
  return client.GET('/users/{id}', { params: { path: { id: 1 } } });
}

function clearLocks() {
  delete (navigator as unknown as { locks?: unknown }).locks;
}

describe('API client refresh flow', () => {
  beforeEach(() => {
    localStorage.clear();
    InMemoryBroadcastChannel.channels.clear();
    clearLocks();
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
    localStorage.clear();
    InMemoryBroadcastChannel.channels.clear();
    clearLocks();
  });

  it('coalesces concurrent 401 responses into one refresh', async () => {
    let refreshCalls = 0;
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      if (request.url.endsWith('/auth/refresh')) {
        refreshCalls += 1;
        return json({ access_token: 'new-token', token_type: 'Bearer', expires_in: 900 });
      }
      if (request.headers.get('Authorization') === 'Bearer new-token') {
        return json({ id: 1, username: 'demo' });
      }
      return json({ error: 'UNAUTHORIZED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);

    const { client, setAccessToken, getAccessToken } = await loadModules();
    setAccessToken('old-token');

    const [first, second] = await Promise.all([getProtected(client), getProtected(client)]);

    expect(first.response.status).toBe(200);
    expect(second.response.status).toBe(200);
    expect(refreshCalls).toBe(1);
    expect(getAccessToken()).toBe('new-token');
  });

  it('omits the bearer token from public auth endpoints including logout', async () => {
    const seen: (string | null)[] = [];
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      seen.push(request.headers.get('Authorization'));
      return new Response(null, { status: 204 });
    });
    vi.stubGlobal('fetch', fetchMock);

    const { client, setAccessToken } = await loadModules();
    setAccessToken('expired-token');

    const logout = await client.POST('/auth/logout');
    const login = await client.POST('/auth/login', {
      body: { username: 'demo', password: 'secret-password' },
    });
    await client.GET('/auth/me');

    expect(logout.response.status).toBe(204);
    expect(login.response.status).toBe(204);
    expect(seen).toEqual([null, null, 'Bearer expired-token']);
  });

  it('does not refresh for an auth path', async () => {
    let refreshCalls = 0;
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      if (request.url.endsWith('/auth/refresh')) refreshCalls += 1;
      return json({ error: 'INVALID_CREDENTIALS' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);

    const { client, setAccessToken } = await loadModules();
    setAccessToken('old-token');

    const response = await client.GET('/auth/me');

    expect(response.response.status).toBe(401);
    expect(refreshCalls).toBe(0);
  });

  it('retries once and clears the session on a second 401', async () => {
    let refreshCalls = 0;
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      if (request.url.endsWith('/auth/refresh')) {
        refreshCalls += 1;
        return json({ access_token: 'new-token', token_type: 'Bearer', expires_in: 900 });
      }
      return json({ error: 'UNAUTHORIZED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);

    const { client, setAccessToken, getAccessToken, hasSessionHint } = await loadModules();
    setAccessToken('old-token');

    const response = await getProtected(client);

    expect(response.response.status).toBe(401);
    expect(refreshCalls).toBe(1);
    expect(getAccessToken()).toBeNull();
    expect(hasSessionHint()).toBe(false);
  });

  it('does not attempt a refresh without a session hint', async () => {
    let refreshCalls = 0;
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const request = toRequest(input);
      if (request.url.endsWith('/auth/refresh')) refreshCalls += 1;
      return json({ error: 'UNAUTHORIZED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);

    const { client } = await loadModules();
    const response = await getProtected(client);

    expect(response.response.status).toBe(401);
    expect(refreshCalls).toBe(0);
  });

  it.each([
    [401, false],
    [403, false],
    [408, true],
    [429, true],
    [500, true],
  ])('handles refresh status %s and keeps hint=%s', async (status, keepsHint) => {
    const fetchMock = vi.fn(async () => json({ error: 'REFRESH_FAILED' }, status));
    vi.stubGlobal('fetch', fetchMock);

    const { refreshSession, setAccessToken, hasSessionHint } = await loadModules();
    setAccessToken('old-token');

    const result = await refreshSession();

    expect(result).toBe(false);
    expect(hasSessionHint()).toBe(keepsHint);
  });

  it('keeps the hint when the refresh request fails at the network level', async () => {
    const fetchMock = vi.fn(async () => {
      throw new Error('offline');
    });
    vi.stubGlobal('fetch', fetchMock);

    const { refreshSession, setAccessToken, hasSessionHint } = await loadModules();
    setAccessToken('old-token');

    expect(await refreshSession()).toBe(false);
    expect(hasSessionHint()).toBe(true);
  });

  it('serialises refresh through navigator.locks when available', async () => {
    const lockRequest = vi.fn((_name: string, callback: () => Promise<boolean>) => callback());
    Object.defineProperty(navigator, 'locks', {
      configurable: true,
      value: { request: lockRequest },
    });
    const fetchMock = vi.fn(async () => json({ access_token: 'new', token_type: 'Bearer', expires_in: 900 }));
    vi.stubGlobal('fetch', fetchMock);

    const { refreshSession, setAccessToken } = await loadModules();
    setAccessToken('old-token');

    expect(await refreshSession()).toBe(true);
    expect(lockRequest).toHaveBeenCalledWith('mtg-refresh-token', expect.any(Function));
  });

  it('coordinates refresh across two tabs with BroadcastChannel without reusing the refresh token', async () => {
    let refreshCalls = 0;
    let activeRefresh = 0;
    const firstResponse = deferred<Response>();
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        if (!request.url.endsWith('/auth/refresh')) return json({});
        refreshCalls += 1;
        if (activeRefresh > 0) return json({ error: 'INVALID_REFRESH_TOKEN' }, 401);
        activeRefresh = 1;
        return firstResponse.promise.finally(() => {
          activeRefresh = 0;
        });
      }),
    );
    vi.stubGlobal(
      'BroadcastChannel',
      InMemoryBroadcastChannel as unknown as typeof BroadcastChannel,
    );

    const tabA = await loadModules();
    const tabB = await loadModules();
    tabA.setAccessToken('old-a');
    tabB.setAccessToken('old-b');

    const refreshA = tabA.refreshSession();
    const refreshB = tabB.refreshSession();
    await vi.waitFor(() => {
      expect(refreshCalls).toBe(1);
    });
    expect(refreshCalls).toBe(1);

    firstResponse.resolve(json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 }));

    expect(await Promise.all([refreshA, refreshB])).toEqual([true, true]);
    expect(refreshCalls).toBe(1);
    expect(tabA.getAccessToken()).toBe('fresh');
    expect(tabB.getAccessToken()).toBe('fresh');
    expect(tabA.hasSessionHint()).toBe(true);
    expect(tabB.hasSessionHint()).toBe(true);
  });

  it('falls back to a localStorage lock when BroadcastChannel is unavailable', async () => {
    let refreshCalls = 0;
    let activeRefresh = 0;
    const firstResponse = deferred<Response>();
    vi.stubGlobal('BroadcastChannel', undefined);
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const request = toRequest(input);
        if (!request.url.endsWith('/auth/refresh')) return json({});
        refreshCalls += 1;
        if (activeRefresh > 0) return json({ error: 'INVALID_REFRESH_TOKEN' }, 401);
        if (refreshCalls === 1) {
          activeRefresh = 1;
          return firstResponse.promise.finally(() => {
            activeRefresh = 0;
          });
        }
        return json({ access_token: 'fresh-2', token_type: 'Bearer', expires_in: 900 });
      }),
    );

    const tabA = await loadModules();
    const tabB = await loadModules();
    tabA.setAccessToken('old-a');
    tabB.setAccessToken('old-b');

    const refreshA = tabA.refreshSession();
    const refreshB = tabB.refreshSession();
    await vi.waitFor(() => {
      expect(refreshCalls).toBe(1);
    });
    expect(refreshCalls).toBe(1);

    firstResponse.resolve(json({ access_token: 'fresh', token_type: 'Bearer', expires_in: 900 }));

    expect(await Promise.all([refreshA, refreshB])).toEqual([true, true]);
    expect(refreshCalls).toBe(2);
    expect(tabA.getAccessToken()).toBe('fresh');
    expect(tabB.getAccessToken()).toBe('fresh-2');
    expect(tabA.hasSessionHint()).toBe(true);
    expect(tabB.hasSessionHint()).toBe(true);
  });
});
