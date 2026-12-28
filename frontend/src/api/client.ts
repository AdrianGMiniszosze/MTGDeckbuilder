import createClient from 'openapi-fetch';
import { toApiError } from './errors';
import type { components, paths } from './schema';
import { clearSession, getAccessToken, hasSessionHint, setAccessToken } from './tokenStore';

/**
 * Dev requests go through the Vite proxy so the browser sees a single origin.
 * Production defaults to the same-origin `/api` reverse-proxy prefix, which
 * avoids collisions with SPA routes such as `/decks`. The refresh cookie is
 * scoped to `/auth`, so each proxy rewrites its Path to match its own prefix.
 */
export const API_BASE_URL: string =
  import.meta.env.VITE_API_BASE_URL || (import.meta.env.DEV ? '/api-proxy' : '/api');

const nativeFetch: typeof fetch = (input, init) => globalThis.fetch(input, init);

const PUBLIC_AUTH_SUFFIXES = [
  '/auth/register',
  '/auth/login',
  '/auth/refresh',
  '/auth/logout',
  '/auth/verify-email',
  '/auth/verify-email/resend',
  '/auth/password-reset/request',
  '/auth/password-reset',
  '/auth/email/confirm',
];

function isPublicAuthPath(pathname: string): boolean {
  return PUBLIC_AUTH_SUFFIXES.some(
    (suffix) => pathname === suffix || pathname.endsWith(suffix),
  );
}

function withAuthHeaders(headers: Headers, includeBearer: boolean): Headers {
  const next = new Headers(headers);
  const token = includeBearer ? getAccessToken() : null;
  if (token) next.set('Authorization', `Bearer ${token}`);
  else next.delete('Authorization');
  return next;
}

let refreshInFlight: Promise<boolean> | null = null;

const REFRESH_CHANNEL_NAME = 'mtg-refresh-token';
const REFRESH_LOCK_KEY = 'mtg.refresh.lock';
const REFRESH_LOCK_TTL_MS = 60_000;
const REFRESH_LOCK_SETTLE_MS = 30;
const REFRESH_WAIT_TIMEOUT_MS = 25_000;
const REFRESH_POLL_MS = 25;

interface RefreshOutcome {
  ok: boolean;
  accessToken?: string;
  permanent?: boolean;
}

interface RefreshLock {
  owner: string;
  expiresAt: number;
}

function createRefreshChannel(): BroadcastChannel | null {
  if (typeof BroadcastChannel === 'undefined') return null;
  try {
    return new BroadcastChannel(REFRESH_CHANNEL_NAME);
  } catch {
    return null;
  }
}

function readRefreshLock(): RefreshLock | null {
  try {
    const raw = localStorage.getItem(REFRESH_LOCK_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<RefreshLock>;
    if (typeof parsed.owner !== 'string' || typeof parsed.expiresAt !== 'number') return null;
    return { owner: parsed.owner, expiresAt: parsed.expiresAt };
  } catch {
    return null;
  }
}

function lockHeldByOther(owner: string): boolean {
  const lock = readRefreshLock();
  return lock != null && lock.owner !== owner && lock.expiresAt > Date.now();
}

async function acquireRefreshLock(owner: string): Promise<boolean> {
  if (lockHeldByOther(owner)) return false;
  // No await between this final check and the write: a tab that resumed after
  // reading must not overwrite a lock another tab acquired in the meantime.
  if (lockHeldByOther(owner)) return false;
  try {
    localStorage.setItem(
      REFRESH_LOCK_KEY,
      JSON.stringify({ owner, expiresAt: Date.now() + REFRESH_LOCK_TTL_MS }),
    );
  } catch {
    // Storage is unavailable, so there is no cross-tab lock to take.
    return true;
  }
  // Let simultaneous writers settle; only the last writer keeps the lock.
  await new Promise((resolve) => setTimeout(resolve, REFRESH_LOCK_SETTLE_MS));
  return readRefreshLock()?.owner === owner;
}

function releaseRefreshLock(owner: string): void {
  if (readRefreshLock()?.owner !== owner) return;
  try {
    localStorage.removeItem(REFRESH_LOCK_KEY);
  } catch {
    // Best effort.
  }
}

function waitForOtherRefresh(
  owner: string,
  channel: BroadcastChannel | null,
  deadline: number,
): Promise<'retry' | boolean> {
  return new Promise((resolve) => {
    let settled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const finish = (value: 'retry' | boolean) => {
      if (settled) return;
      settled = true;
      if (timer !== undefined) clearTimeout(timer);
      channel?.removeEventListener('message', onMessage);
      resolve(value);
    };
    const onMessage = (event: MessageEvent) => {
      const data = event.data as Partial<RefreshOutcome> | null;
      if (!data || typeof data.ok !== 'boolean') return;
      if (data.ok && typeof data.accessToken === 'string') {
        setAccessToken(data.accessToken);
        finish(true);
      } else {
        if (data.permanent) clearSession();
        finish(false);
      }
    };
    channel?.addEventListener('message', onMessage);
    const poll = () => {
      if (settled) return;
      if (Date.now() >= deadline) {
        finish(false);
        return;
      }
      if (!lockHeldByOther(owner)) {
        finish('retry');
        return;
      }
      timer = setTimeout(poll, REFRESH_POLL_MS);
    };
    timer = setTimeout(poll, REFRESH_POLL_MS);
  });
}

async function requestRefreshOutcome(): Promise<RefreshOutcome> {
  try {
    const response = await nativeFetch(`${API_BASE_URL}/auth/refresh`, {
      method: 'POST',
      credentials: 'include',
      headers: { Accept: 'application/json' },
    });

    if (!response.ok) {
      // 401/403 mean the cookie is gone, expired or revoked. A 429/5xx is
      // transient: keep the hint so the next load can retry.
      const permanent = response.status >= 400 && response.status < 500 && response.status !== 408
        && response.status !== 429;
      return { ok: false, permanent };
    }

    const tokens = (await response.json()) as components['schemas']['TokenResponse'];
    if (typeof tokens.access_token !== 'string' || tokens.access_token.length === 0) {
      return { ok: false };
    }
    return { ok: true, accessToken: tokens.access_token };
  } catch {
    // Offline: keep the hint and the current access token.
    return { ok: false };
  }
}

function applyRefreshOutcome(outcome: RefreshOutcome): boolean {
  if (outcome.ok && outcome.accessToken) {
    setAccessToken(outcome.accessToken);
    return true;
  }
  if (outcome.permanent) clearSession();
  return false;
}

/**
 * Rotates the HttpOnly refresh cookie once per browser session. Web Locks are
 * preferred; without them a timestamped localStorage lock serialises tabs and
 * BroadcastChannel shares the resulting access token so a single-use cookie is
 * never replayed concurrently.
 */
export function refreshSession(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = performRefresh().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

async function performRefresh(): Promise<boolean> {
  if (!hasSessionHint()) return false;

  if (typeof navigator !== 'undefined' && 'locks' in navigator && navigator.locks) {
    return navigator.locks.request('mtg-refresh-token', async () => {
      if (!hasSessionHint()) return false;
      return applyRefreshOutcome(await requestRefreshOutcome());
    });
  }

  const owner = `${Date.now()}-${Math.random().toString(36).slice(2)}`;
  const channel = createRefreshChannel();
  const deadline = Date.now() + REFRESH_WAIT_TIMEOUT_MS;
  try {
    while (!(await acquireRefreshLock(owner))) {
      const result = await waitForOtherRefresh(owner, channel, deadline);
      if (result !== 'retry') return result;
      if (Date.now() >= deadline) return false;
    }
    try {
      if (!hasSessionHint()) return false;
      const outcome = await requestRefreshOutcome();
      applyRefreshOutcome(outcome);
      if (channel) {
        try {
          channel.postMessage(outcome);
        } catch {
          // The lock still serialises the next refresh if messaging is unavailable.
        }
      }
      return outcome.ok;
    } finally {
      releaseRefreshLock(owner);
    }
  } finally {
    channel?.close();
  }
}

export const client = createClient<paths>({
  baseUrl: API_BASE_URL,
  fetch: async (request) => {
    // Keep an unsent copy so the request can be replayed after a refresh.
    const base = request.clone();
    const pathname = new URL(base.url).pathname;
    const isAuthPath = pathname.includes('/auth/');
    const includeBearer = !isPublicAuthPath(pathname);

    const send = () =>
      nativeFetch(
        new Request(base.clone(), {
          headers: withAuthHeaders(base.headers, includeBearer),
          credentials: 'include',
        }),
      );

    let response = await send();
    if (response.status === 401 && !isAuthPath && hasSessionHint()) {
      const refreshed = await refreshSession();
      if (refreshed) {
        response = await send();
        // A valid refresh plus a 401 means the access token is unusable.
        if (response.status === 401) clearSession();
      }
    }
    return response;
  },
});

export interface ApiResult<T> {
  data?: T;
  error?: unknown;
  response: Response;
}

/** Returns the payload or throws a normalised {@link ApiError}. */
export function unwrap<T>(result: ApiResult<T>): T {
  if (result.error !== undefined || !result.response.ok) {
    throw toApiError(result.error, result.response);
  }
  if (result.data === undefined) {
    throw toApiError({ error: 'EMPTY_RESPONSE' }, result.response);
  }
  return result.data;
}

/** For 204 responses: throws on failure, returns nothing on success. */
export function unwrapVoid(result: ApiResult<unknown>): void {
  if (result.error !== undefined || !result.response.ok) {
    throw toApiError(result.error, result.response);
  }
}
