import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import { click, getButton, getField, json, toRequest, waitFor } from '../test/helpers';
import { installDialogPolyfills } from '../test/deckPageTestUtils';

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  installDialogPolyfills();
  host = document.createElement('div');
  document.body.append(host);
  root = createRoot(host);
  (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
});

afterEach(() => {
  act(() => root.unmount());
  host.remove();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
});

async function render() {
  const { DeckShareDialog } = await import('./DeckShareDialog');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <DeckShareDialog deckId={10} onClose={() => undefined} />
      </QueryClientProvider>,
    );
  });
}

describe('DeckShareDialog', () => {
  it('creates a link, shows the URL once and revokes an active link', async () => {
    const requests: Array<{ method: string; path: string; body?: unknown }> = [];
    let links: Array<{
      id: number;
      created_at: string;
      expires_at: string;
      revoked_at: string | null;
      active: boolean;
    }> = [
      {
        id: 1,
        created_at: '2026-12-18T10:00:00Z',
        expires_at: '2027-01-17T10:00:00Z',
        revoked_at: null,
        active: true,
      },
    ];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        requests.push({
          method: request.method,
          path: url.pathname,
          body: request.method === 'POST' ? await request.json() : undefined,
        });
        if (url.pathname.endsWith('/decks/10/share-links') && request.method === 'POST') {
          const created = {
            id: 2,
            token: 'raw-token',
            url: 'http://localhost:3000/shared/decks/raw-token',
            created_at: '2026-12-18T12:00:00Z',
            expires_at: '2027-01-17T12:00:00Z',
          };
          links = [
            ...links,
            {
              id: 2,
              created_at: created.created_at,
              expires_at: created.expires_at,
              revoked_at: null,
              active: true,
            },
          ];
          return json(created, 201);
        }
        if (
          url.pathname.endsWith('/decks/10/share-links/1') &&
          request.method === 'DELETE'
        ) {
          links = links.map((link) =>
            link.id === 1
              ? { ...link, revoked_at: '2026-12-18T12:05:00Z', active: false }
              : link,
          );
          return new Response(null, { status: 204 });
        }
        if (url.pathname.endsWith('/decks/10/share-links')) {
          return json({ links });
        }
        return json({});
      }),
    );

    await render();
    await waitFor(() => {
      expect(host.textContent).toContain('Private share link');
      expect(host.textContent).toContain('Active');
    });

    await act(async () => {
      const input = getField<HTMLInputElement>(host, 'Expires in (days)');
      const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
      setter?.call(input, '45');
      input.dispatchEvent(new Event('input', { bubbles: true }));
    });
    await click(getButton(host, 'Create link'));
    await waitFor(() => {
      expect(host.textContent).toContain('Link created');
      expect(
        host.querySelector<HTMLInputElement>('input[readonly]')?.value,
      ).toBe('http://localhost:3000/shared/decks/raw-token');
    });
    expect(
      requests.find((request) => request.method === 'POST')?.body,
    ).toEqual({ expires_in_days: 45 });

    await click(getButton(host, 'Revoke'));
    await waitFor(() => {
      expect(
        requests.some(
          (request) =>
            request.method === 'DELETE' && request.path.endsWith('/decks/10/share-links/1'),
        ),
      ).toBe(true);
      expect(host.textContent).toContain('Revoked');
    });
  });
});
