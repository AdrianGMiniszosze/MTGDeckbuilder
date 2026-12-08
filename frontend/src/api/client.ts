import createClient from 'openapi-fetch';
import { toApiError } from './errors';
import type { components, paths } from './schema';
import { clearSession, getAccessToken, hasSessionHint, setAccessToken } from './tokenStore';

/**
 * Dev requests go through the Vite proxy so the browser sees a single origin.
 * In production the API is expected on the same origin (or VITE_API_BASE_URL).
 * The refresh cookie is scoped to /auth, so the proxy rewrites its Path in dev.
 */
export const API_BASE_URL: string =
  import.meta.env.VITE_API_BASE_URL || (import.meta.env.DEV ? '/api-proxy' : '');

const nativeFetch: typeof fetch = (input, init) => globalThis.fetch(input, init);

function withAuthHeaders(headers: Headers): Headers {
  const next = new Headers(headers);
  const token = getAccessToken();
  if (token) next.set('Authorization', `Bearer ${token}`);
  else next.delete('Authorization');
  return next;
}

let refreshInFlight: Promise<boolean> | null = null;

/**
 * Rotates the HttpOnly refresh cookie once per tab. `navigator.locks` serialises
 * tabs when available so two of them cannot replay the same single-use token.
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

  const run = async (): Promise<boolean> => {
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
        if (permanent) clearSession();
        return false;
      }

      const tokens = (await response.json()) as components['schemas']['TokenResponse'];
      setAccessToken(tokens.access_token);
      return true;
    } catch {
      // Offline: keep the hint and the current access token.
      return false;
    }
  };

  if (typeof navigator !== 'undefined' && 'locks' in navigator && navigator.locks) {
    return navigator.locks.request('mtg-refresh-token', run);
  }
  return run();
}

export const client = createClient<paths>({
  baseUrl: API_BASE_URL,
  fetch: async (request) => {
    // Keep an unsent copy so the request can be replayed after a refresh.
    const base = request.clone();
    const pathname = new URL(base.url).pathname;
    const isAuthPath = pathname.includes('/auth/');

    const send = () =>
      nativeFetch(
        new Request(base.clone(), {
          headers: withAuthHeaders(base.headers),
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
