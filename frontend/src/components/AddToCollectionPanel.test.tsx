import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' },
}));

vi.mock('../session/SessionProvider', () => ({ useSession: () => session }));

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'authenticated';
  session.user = { id: 1, username: 'demo', name: 'Demo', email: 'demo@example.com' };
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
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

describe('AddToCollectionPanel', () => {
  it('adds a card with quantity, finish, condition and language', async () => {
    const bodies: unknown[] = [];
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        if (new URL(request.url).pathname.endsWith('/collection')) {
          bodies.push(JSON.parse(await request.text()));
          return json(
            {
              id: 9,
              card_id: 7,
              card_name: 'Sol Ring',
              finish: 'foil',
              condition: 'near_mint',
              language: 'es',
              quantity: 2,
              updated_at: '2026-12-13T10:00:00',
            },
            201,
          );
        }
        return json({});
      });
    vi.stubGlobal('fetch', fetchMock);

    const { AddToCollectionPanel } = await import('./AddToCollectionPanel');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <AddToCollectionPanel cardId={7} cardName="Sol Ring" />
        </QueryClientProvider>,
      );
    });

    const trigger = host.querySelector<HTMLButtonElement>('button');
    await act(async () => trigger?.click());
    const form = host.querySelector('form');
    expect(form).not.toBeNull();

    const quantity = form?.querySelector<HTMLInputElement>('input[type="number"]');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(quantity, '2');
      quantity?.dispatchEvent(new Event('input', { bubbles: true }));
    });

    const foil = Array.from(form?.querySelectorAll('button') ?? []).find(
      (button) => button.textContent === 'Foil',
    );
    await act(async () => foil?.click());

    const selects = Array.from(form?.querySelectorAll('select') ?? []);
    const language = selects[1];
    await act(async () => {
      if (language) {
        language.value = 'es';
        language.dispatchEvent(new Event('change', { bubbles: true }));
      }
    });

    const submit = form?.querySelector<HTMLButtonElement>('button[type="submit"]');
    expect(submit).not.toBeNull();
    await act(async () => submit?.click());
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 50));
    });

    expect(fetchMock).toHaveBeenCalled();
    expect(bodies[0]).toEqual({
      card_id: 7,
      quantity: 2,
      finish: 'foil',
      condition: 'near_mint',
      language: 'es',
    });
  });
});
