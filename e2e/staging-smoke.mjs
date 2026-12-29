import {
  assert,
  assertCookieAttributes,
  cookieFrom,
  resolveExpectedCookiePath,
} from './staging-smoke-lib.mjs';

const required = (name) => {
  const value = process.env[name];
  if (!value) {
    throw new Error(`${name} is required to run the staging smoke`);
  }
  return value;
};

const webUrl = required('STAGING_WEB_URL').replace(/\/+$/, '');
const apiUrl = (process.env.STAGING_API_URL ?? `${webUrl}/api`).replace(/\/+$/, '');
const username = required('STAGING_ADMIN_USERNAME');
const password = required('STAGING_ADMIN_PASSWORD');
const expectedCookiePath = resolveExpectedCookiePath(process.env.STAGING_COOKIE_PATH);

async function checkSecurityHeaders() {
  const response = await fetch(`${webUrl}/`, { redirect: 'follow' });
  assert(response.status === 200, `Web root returned ${response.status}`);
  assert(response.url.startsWith('https://'), 'Staging web root did not end on HTTPS');
  const requiredHeaders = [
    'strict-transport-security',
    'content-security-policy',
    'x-content-type-options',
    'referrer-policy',
  ];
  for (const header of requiredHeaders) {
    assert((response.headers.get(header) ?? '').trim().length > 0, `Missing security header ${header}`);
  }
  assert(response.headers.get('x-content-type-options')?.toLowerCase() === 'nosniff',
    'X-Content-Type-Options must be nosniff');
}

async function checkRefreshCookieLifecycle() {
  const login = await fetch(`${apiUrl}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  assert(login.status === 200, `Login returned ${login.status}`);
  assert(/no-store/i.test(login.headers.get('cache-control') ?? ''), 'Login response lacks Cache-Control: no-store');
  const loginCookie = cookieFrom(login);
  assertCookieAttributes(loginCookie, expectedCookiePath, 'Login');

  const refresh = await fetch(`${apiUrl}/auth/refresh`, {
    method: 'POST',
    headers: { Cookie: loginCookie.split(';')[0], Accept: 'application/json' },
  });
  assert(refresh.status === 200, `Refresh returned ${refresh.status}`);
  assert(/no-store/i.test(refresh.headers.get('cache-control') ?? ''), 'Refresh response lacks Cache-Control: no-store');
  const rotatedCookie = cookieFrom(refresh);
  assertCookieAttributes(rotatedCookie, expectedCookiePath, 'Refresh');
  assert(rotatedCookie.split(';')[0] !== loginCookie.split(';')[0], 'Refresh did not rotate the token');

  const logout = await fetch(`${apiUrl}/auth/logout`, {
    method: 'POST',
    headers: { Cookie: rotatedCookie.split(';')[0] },
  });
  assert(logout.status === 204, `Logout returned ${logout.status}`);
  const cleared = cookieFrom(logout);
  assert(cleared, 'Logout did not clear mtg_refresh_token');
  assert(/Max-Age=0/i.test(cleared) || /Expires=Thu, 01 Jan 1970/i.test(cleared),
    'Logout cookie is not expired');
}

await checkSecurityHeaders();
await checkRefreshCookieLifecycle();
console.log(`Staging smoke passed: security headers and refresh cookie lifecycle on ${webUrl}`);
