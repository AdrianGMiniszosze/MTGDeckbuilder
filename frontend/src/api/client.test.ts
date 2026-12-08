import { beforeEach, describe, expect, it, vi } from 'vitest';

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

async function getProtected(client: Awaited<ReturnType<typeof loadModules>>['client']) {
  return client.GET('/users/{id}', { params: { path: { id: 1 } } });
}

function clearLocks() {
  delete (navigator as unknown as { locks?: unknown }).locks;
}

describe('API client refresh flow', () => {
  beforeEach(() => {
    localStorage.clear();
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
});
