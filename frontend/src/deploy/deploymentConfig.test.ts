/// <reference types="node" />
import { existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const frontendRoot = process.cwd();
const repoRoot = resolve(frontendRoot, '..');
const nginxConfig = readFileSync(resolve(repoRoot, 'infra/frontend-nginx.conf.example'), 'utf8');
const indexHtml = readFileSync(resolve(frontendRoot, 'index.html'), 'utf8');

describe('static deployment configuration', () => {
  it('proxies the /api prefix on the same origin and falls back to the SPA shell', () => {
    expect(nginxConfig).toContain('location ^~ /api/auth/ {');
    expect(nginxConfig).toContain('location ^~ /api/ {');
    expect(nginxConfig).toContain('proxy_pass http://127.0.0.1:8080/;');
    expect(nginxConfig).toContain('proxy_cookie_path /auth /api/auth;');
    expect(nginxConfig).toContain('limit_req_zone $binary_remote_addr zone=mtg_auth:10m');
    expect(nginxConfig).toContain('limit_req zone=mtg_auth burst=20 nodelay;');
    expect(nginxConfig).toContain('limit_req zone=mtg_api burst=80 nodelay;');
    expect(nginxConfig).toContain('try_files $uri $uri/ /index.html;');
  });

  it('sets the required security headers and a strict script policy', () => {
    expect(nginxConfig).toMatch(
      /add_header Strict-Transport-Security "max-age=\d+; includeSubDomains" always;/,
    );
    expect(nginxConfig).toContain('add_header X-Content-Type-Options "nosniff" always;');
    expect(nginxConfig).toContain(
      'add_header Referrer-Policy "strict-origin-when-cross-origin" always;',
    );
    expect(nginxConfig).toContain('add_header Content-Security-Policy "');
    expect(nginxConfig).toContain("script-src 'self'");
    expect(nginxConfig).not.toContain("script-src 'self' 'unsafe-inline'");
    expect(nginxConfig).toContain("object-src 'none'");
    expect(nginxConfig).toContain("frame-ancestors 'none'");
  });

  it('bootstraps the stored theme from a same-origin script instead of inline JavaScript', () => {
    expect(indexHtml).not.toContain('localStorage.getItem(\'mtg.theme\')');
    expect(indexHtml).toContain('<script src="/theme-init.js"></script>');
    expect(existsSync(resolve(frontendRoot, 'public/theme-init.js'))).toBe(true);
  });
});
