import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  assertCookieAttributes,
  resolveExpectedCookiePath,
} from './staging-smoke-lib.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const cookie = (path) =>
  `mtg_refresh_token=token; Path=${path}; Max-Age=604800; HttpOnly; Secure; SameSite=Strict`;

test('defaults to the same-origin /api proxy cookie path', () => {
  assert.equal(resolveExpectedCookiePath(undefined), '/api/auth');
  assert.equal(resolveExpectedCookiePath(''), '/api/auth');
});

test('accepts /auth for a root API deployment', () => {
  assert.equal(resolveExpectedCookiePath('/auth'), '/auth');
  assert.doesNotThrow(() => assertCookieAttributes(cookie('/auth'), '/auth', 'Login'));
});

test('accepts /api/auth for a same-origin /api proxy deployment', () => {
  assert.equal(resolveExpectedCookiePath('/api/auth'), '/api/auth');
  assert.doesNotThrow(() => assertCookieAttributes(cookie('/api/auth'), '/api/auth', 'Login'));
});

test('rejects a cookie whose Path does not match the expected deployment path', () => {
  assert.throws(
    () => assertCookieAttributes(cookie('/auth'), '/api/auth', 'Login'),
    /Login cookie Path is not \/api\/auth/,
  );
  assert.throws(
    () => assertCookieAttributes(cookie('/api/auth'), '/auth', 'Login'),
    /Login cookie Path is not \/auth/,
  );
});

test('rejects a relative or malformed STAGING_COOKIE_PATH', () => {
  assert.throws(() => resolveExpectedCookiePath('api/auth'), /absolute cookie path/);
  assert.throws(() => resolveExpectedCookiePath('/api/auth; Domain=example.test'), /absolute cookie path/);
});

test('staging smoke workflow forwards STAGING_COOKIE_PATH with the documented default', async () => {
  const workflow = await readFile(
    resolve(here, '../.github/workflows/staging-smoke.yml'),
    'utf8',
  );
  assert.match(
    workflow,
    /STAGING_COOKIE_PATH:\s*\$\{\{\s*vars\.STAGING_COOKIE_PATH\s*\|\|\s*'\/api\/auth'\s*\}\}/,
  );
});
