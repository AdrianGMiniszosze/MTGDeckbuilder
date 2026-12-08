/**
 * The access JWT stays in memory: an XSS cannot read it back from storage, and it
 * dies with the tab. The refresh token is an HttpOnly cookie set by the API, so
 * this module never sees it.
 *
 * `mtg.session` is only a non-sensitive hint so an anonymous visitor does not fire
 * a doomed /auth/refresh request on every load. It is not a credential: if the
 * cookie is gone, the refresh fails and the hint is cleared.
 */
const SESSION_HINT_KEY = 'mtg.session';

let accessToken: string | null = null;

export type SessionChangeSource = 'local' | 'storage';

export interface SessionChange {
  source: SessionChangeSource;
  hasSessionHint: boolean;
}

type Listener = (change: SessionChange) => void;
const listeners = new Set<Listener>();

function readHint(): boolean {
  try {
    return localStorage.getItem(SESSION_HINT_KEY) === '1';
  } catch {
    return false;
  }
}

function writeHint(present: boolean): void {
  try {
    if (present) localStorage.setItem(SESSION_HINT_KEY, '1');
    else localStorage.removeItem(SESSION_HINT_KEY);
  } catch {
    // Storage can be unavailable in private modes.
  }
}

function notify(source: SessionChangeSource): void {
  const change: SessionChange = { source, hasSessionHint: readHint() };
  for (const listener of listeners) listener(change);
}

export function getAccessToken(): string | null {
  return accessToken;
}

/** True when this browser may still hold a refresh cookie. Never a guarantee. */
export function hasSessionHint(): boolean {
  return readHint();
}

/** Stores a freshly issued access token and marks the session hint. */
export function setAccessToken(token: string): void {
  accessToken = token;
  writeHint(true);
  notify('local');
}

/** Drops the in-memory access token and the hint. The API clears the cookie. */
export function clearSession(): void {
  accessToken = null;
  writeHint(false);
  notify('local');
}

/** Subscribes to token changes, including logouts or logins from other tabs. */
export function subscribeSession(listener: Listener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (event.key !== SESSION_HINT_KEY) return;
    // Another tab logged in or out: the access token in this tab is stale.
    accessToken = null;
    notify('storage');
  });
}
