export const DEFAULT_STAGING_COOKIE_PATH = '/api/auth';

export function resolveExpectedCookiePath(value) {
  const path = value === undefined || value === null || value.trim() === ''
    ? DEFAULT_STAGING_COOKIE_PATH
    : value.trim();
  if (!path.startsWith('/') || /[\s;]/.test(path)) {
    throw new Error(`STAGING_COOKIE_PATH must be an absolute cookie path (received "${value}")`);
  }
  return path;
}

export function assert(condition, message) {
  if (!condition) {
    throw new Error(message);
  }
}

export function cookieFrom(response) {
  const cookies = typeof response.headers.getSetCookie === 'function'
    ? response.headers.getSetCookie()
    : [response.headers.get('set-cookie') ?? ''];
  return cookies.find((cookie) => cookie.startsWith('mtg_refresh_token=')) ?? null;
}

export function assertCookieAttributes(cookie, expectedCookiePath, label) {
  assert(cookie, `${label} did not set mtg_refresh_token`);
  assert(/;\s*HttpOnly(?:;|$)/i.test(cookie), `${label} cookie lacks HttpOnly`);
  assert(/;\s*Secure(?:;|$)/i.test(cookie), `${label} cookie lacks Secure`);
  assert(/;\s*SameSite=Strict(?:;|$)/i.test(cookie), `${label} cookie lacks SameSite=Strict`);
  const escapedPath = expectedCookiePath.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  assert(new RegExp(`;\\s*Path=${escapedPath}(?:;|$)`, 'i').test(cookie),
    `${label} cookie Path is not ${expectedCookiePath}`);
}
