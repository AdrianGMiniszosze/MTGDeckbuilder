import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

const DECK = {
  id: 10,
  user_id: 1,
  deck_name: 'Mono Red',
  format: 1,
  is_private: true,
  status: 'draft',
  description: 'Fast deck.',
  folder_id: 3,
  commander_card_ids: [],
  cover_card_id: 1,
  main_board: [
    {
      card_id: 1,
      quantity: 4,
      section: 'main',
      card_name: 'Goblin Guide',
      type_line: 'Creature',
      image_url: null,
      art_crop_url: 'https://img.test/goblin-art.jpg',
    },
    {
      card_id: 2,
      quantity: 4,
      section: 'main',
      card_name: 'Lightning Bolt',
      type_line: 'Instant',
      image_url: 'https://img.test/bolt.jpg',
      art_crop_url: 'https://img.test/bolt-art.jpg',
    },
  ],
  side_board: [],
  maybe_board: [],
};

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '');
  };
  HTMLDialogElement.prototype.close = function close() {
    this.removeAttribute('open');
  };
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

async function settle() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

describe('DeckEditDialog', () => {
  it('prefills the name and saves the chosen cover', async () => {
    let coverBody: unknown = null;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const pathname = new URL(request.url).pathname;
        if (request.method === 'PUT' && pathname.endsWith('/decks/10/cover')) {
          coverBody = JSON.parse(await request.text());
          return json({ ...DECK, cover_card_id: 2 });
        }
        if (pathname.endsWith('/decks/10')) return json(DECK);
        return json({});
      }),
    );
    const onSaved = vi.fn();

    const { DeckEditDialog } = await import('./DeckEditDialog');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <DeckEditDialog deckId={10} onClose={() => undefined} onSaved={onSaved} />
        </QueryClientProvider>,
      );
    });
    await settle();

    const input = host.querySelector<HTMLInputElement>('input');
    expect(input?.value).toBe('Mono Red');

    const cover = host.querySelector<HTMLButtonElement>(
      'button[role="radio"][aria-label="Lightning Bolt"]',
    );
    expect(cover).not.toBeNull();
    await act(async () => cover?.click());

    const submit = Array.from(host.querySelectorAll<HTMLButtonElement>('button')).find(
      (button) => button.type === 'submit',
    );
    expect(submit?.disabled).toBe(false);
    const form = host.querySelector('form');
    await act(async () => {
      form?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
    await settle();

    expect(coverBody).toEqual({ card_id: 2 });
    expect(onSaved).toHaveBeenCalled();
  });

  it('blocks saving an empty name', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => json(DECK)),
    );

    const { DeckEditDialog } = await import('./DeckEditDialog');
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <DeckEditDialog deckId={10} onClose={() => undefined} />
        </QueryClientProvider>,
      );
    });
    await settle();

    const input = host.querySelector<HTMLInputElement>('input');
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    await act(async () => {
      setter?.call(input, '   ');
      input?.dispatchEvent(new Event('input', { bubbles: true }));
    });

    const submit = Array.from(host.querySelectorAll<HTMLButtonElement>('button')).find(
      (button) => button.type === 'submit',
    );
    expect(submit?.disabled).toBe(true);
  });
});
