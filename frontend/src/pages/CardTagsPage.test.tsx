import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { CanonicalCardTagAssignment, CanonicalTagProposal } from '../api/cardTags';
import i18n from '../i18n';
import {
  choose,
  click,
  deferred,
  getButton,
  getByRole,
  getField,
  json,
  queryButton,
  submitForm,
  toRequest,
  typeInto,
  waitFor,
} from '../test/helpers';

const session = vi.hoisted(() => ({
  status: 'authenticated' as 'loading' | 'anonymous' | 'authenticated',
  user: {
    id: 1,
    username: 'admin',
    name: 'Admin',
    email: 'admin@example.com',
    role: 'ADMIN',
  } as
    | {
        id: number;
        username: string;
        name: string;
        email: string;
        role?: 'USER' | 'ADMIN';
      }
    | null,
}));

vi.mock('../session/SessionProvider', () => ({ useSession: () => session }));

const PAGE_INFO = {
  current_page: 0,
  page_size: 20,
  total_pages: 1,
  has_next_page: false,
  has_previous_page: false,
};

const TAG: {
  id: string;
  tag_key: string;
  label: string;
  definition: string;
  family: 'effect' | 'condition' | 'affinity';
  visibility: 'public' | 'internal';
  status: 'active' | 'merged';
  merged_into_id?: string | null;
  aliases: string[];
  version: number;
  created_by: string;
  updated_by: string;
  created_at: string;
  updated_at: string;
} = {
  id: 'tag-1',
  tag_key: 'draw-card',
  label: 'Draw card',
  definition: 'Draws one or more cards.',
  family: 'effect',
  visibility: 'public',
  status: 'active',
  merged_into_id: null,
  aliases: ['draw'],
  version: 2,
  created_by: 'admin',
  updated_by: 'admin',
  created_at: '2026-12-18T10:00:00',
  updated_at: '2026-12-18T11:00:00',
};

const TAG2 = {
  ...TAG,
  id: 'tag-2',
  tag_key: 'ramp',
  label: 'Ramp',
  definition: 'Adds mana.',
  aliases: [],
  version: 1,
};

const PROPOSAL: CanonicalTagProposal = {
  id: 'prop-1',
  proposed_key: 'treasure',
  label: 'Treasure',
  definition: 'Creates Treasure tokens.',
  family: 'effect' as const,
  visibility: 'public' as const,
  status: 'pending' as const,
  created_by: 'agent',
  reviewed_by: null,
  merged_into_tag_id: null,
  review_note: null,
  created_at: '2026-12-18T10:00:00',
  reviewed_at: null,
};

const ASSIGNMENT: CanonicalCardTagAssignment = {
  assignment_id: 'a-1',
  tag_id: 'tag-1',
  tag_key: 'draw-card',
  intensity: 'strong',
  confidence: 'low',
  source: 'ai_text',
  evidence: 'tagger-evidence: oracle text draws a card',
  vocabulary_version: 3,
  model_version: 'm1',
  playbook_version: 'p1',
  is_locked: false,
  created_by: 'agent',
  updated_by: 'agent',
  created_at: '2026-12-18T10:00:00',
  updated_at: '2026-12-18T11:00:00',
};

const ASSIGNMENT2: CanonicalCardTagAssignment = {
  ...ASSIGNMENT,
  assignment_id: 'a-2',
  tag_id: 'tag-2',
  tag_key: 'ramp',
  intensity: 'medium',
  confidence: 'high',
  source: 'admin',
  evidence: null,
  is_locked: true,
  created_by: 'admin',
  updated_by: 'admin',
};

const AUDIT = {
  id: 'ev-1',
  actor: 'admin',
  action: 'tag_created',
  target_type: 'tag',
  target_id: 'tag-1',
  details: { tag_key: 'draw-card' },
  created_at: '2026-12-18T10:00:00',
};

const RECOMMENDATION = {
  id: 'rec-1',
  run_id: 'run-1',
  oracle_id: 'oracle-1' as string | null,
  fallback_card_id: null as number | null,
  tag_id: 'tag-1',
  intensity: 'strong' as 'strong' | 'medium' | 'weak',
  confidence: 'low' as 'high' | 'medium' | 'low',
  evidence: 'Creates a Treasure token.',
  status: 'pending' as 'pending' | 'approved' | 'rejected' | 'superseded',
  created_at: '2026-12-21T12:00:00Z',
  reviewed_by: null as string | null,
  reviewed_at: null as string | null,
  review_note: null as string | null,
  assignment_conflict: false,
};

const RECOMMENDATION2 = {
  ...RECOMMENDATION,
  id: 'rec-2',
  oracle_id: null,
  fallback_card_id: 42,
  tag_id: 'tag-2',
  intensity: 'weak' as const,
  confidence: 'high' as const,
  evidence: 'Fallback ramp evidence.',
};

const GAP = {
  id: 'gap-1',
  run_id: 'run-gap-1',
  oracle_id: 'oracle-gap-1' as string | null,
  fallback_card_id: null as number | null,
  suggested_key: 'extra-turns' as string | null,
  explanation: 'Takes extra turns repeatedly.',
  created_at: '2026-12-21T13:00:00Z',
};

const GAP2 = {
  ...GAP,
  id: 'gap-2',
  oracle_id: null,
  fallback_card_id: 99,
  suggested_key: null,
  explanation: 'Unnamed vocabulary suggestion.',
};

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'authenticated';
  session.user = {
    id: 1,
    username: 'admin',
    name: 'Admin',
    email: 'admin@example.com',
    role: 'ADMIN',
  };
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

function LocationProbe() {
  const location = useLocation();
  return <output data-testid="location">{location.pathname}</output>;
}

async function renderPage() {
  const { CardTagsPage } = await import('./CardTagsPage');
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  await act(async () => {
    root.render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/card-tags']}>
          <LocationProbe />
          <Routes>
            <Route path="/card-tags" element={<CardTagsPage />} />
            <Route path="/decks" element={<p>Decks marker</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );
  });
}

function noContent(): Response {
  return new Response(null, { status: 204 });
}

function stubFetch(
  handler: (request: Request, url: URL) => Response | Promise<Response>,
) {
  const requests: Request[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    requests.push(request.clone());
    return handler(request, new URL(request.url));
  });
  vi.stubGlobal('fetch', fetchMock);
  return { requests, fetchMock };
}

function requestBodies(requests: Request[], pathname: string, method: string) {
  return requests.filter(
    (request) => new URL(request.url).pathname.endsWith(pathname) && request.method === method,
  );
}

describe('CardTagsPage access', () => {
  it('redirects non-admin users without calling the admin API', async () => {
    session.user = {
      id: 2,
      username: 'demo',
      name: 'Demo',
      email: 'demo@example.com',
      role: 'USER',
    };
    const { fetchMock } = stubFetch(() => json({}));
    await renderPage();
    await waitFor(() => {
      expect(host.textContent).toContain('Decks marker');
      expect(host.querySelector('[data-testid="location"]')?.textContent).toBe('/decks');
    });
    expect(fetchMock).not.toHaveBeenCalled();
  });
});

describe('CardTagsPage vocabulary', () => {
  it('lists, filters, paginates, opens a tag and updates labels, aliases and merges', async () => {
    let detailTag = { ...TAG, aliases: [...TAG.aliases] };
    const patches: unknown[] = [];
    const { requests } = stubFetch(async (request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/tags/tag-1/merge') && request.method === 'POST') {
        return json(TAG2);
      }
      if (pathname.endsWith('/admin/card-tags/tags/tag-1/aliases') && request.method === 'POST') {
        const body = (await request.json()) as { alias_key: string };
        detailTag = { ...detailTag, aliases: [...detailTag.aliases, body.alias_key] };
        return json(detailTag, 201);
      }
      if (
        pathname.includes('/admin/card-tags/tags/tag-1/aliases/') &&
        request.method === 'DELETE'
      ) {
        const alias = decodeURIComponent(pathname.split('/').pop() ?? '');
        detailTag = { ...detailTag, aliases: detailTag.aliases.filter((item) => item !== alias) };
        return noContent();
      }
      if (pathname.endsWith('/admin/card-tags/tags/tag-1') && request.method === 'PUT') {
        const body = (await request.json()) as Record<string, unknown>;
        patches.push(body);
        detailTag = {
          ...detailTag,
          tag_key: body.tag_key as string,
          label: body.label as string,
          definition: body.definition as string,
          family: body.family as typeof TAG.family,
          visibility: body.visibility as typeof TAG.visibility,
          aliases: body.aliases as string[],
          version: detailTag.version + 1,
        };
        return json(detailTag);
      }
      if (pathname.endsWith('/admin/card-tags/tags/tag-1')) return json(detailTag);
      if (pathname.endsWith('/admin/card-tags/tags/tag-2')) return json(TAG2);
      if (pathname.endsWith('/admin/card-tags/tags')) {
        const isPicker = !url.searchParams.has('pagenumber');
        const page = url.searchParams.get('pagenumber') ?? '0';
        if (isPicker) {
          return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
        }
        const items = url.searchParams.get('status') === 'merged' ? [] : page === '1' ? [TAG2] : [TAG];
        return json({
          items,
          total_count: 2,
          page_info: {
            current_page: Number(page),
            page_size: 20,
            total_pages: 2,
            has_next_page: page === '0',
            has_previous_page: page === '1',
          },
        });
      }
      return json({});
    });

    await renderPage();
    await waitFor(() => {
      expect(host.textContent).toContain('Draw card');
      expect(host.textContent).toContain('draw-card');
      expect(host.textContent).toContain('2 tags');
    });

    const search = getField<HTMLInputElement>(host, 'Search vocabulary');
    await typeInto(search, 'draw');
    await submitForm(search.closest('form'));
    await waitFor(() => {
      const last = requestBodies(requests, '/admin/card-tags/tags', 'GET').at(-1);
      expect(new URL(last!.url).searchParams.get('q')).toBe('draw');
    });

    await choose(getField<HTMLSelectElement>(host, 'Family'), 'effect');
    await choose(getField<HTMLSelectElement>(host, 'Visibility'), 'public');
    await choose(getField<HTMLSelectElement>(host, 'Status'), 'merged');
    await waitFor(() => {
      const last = requestBodies(requests, '/admin/card-tags/tags', 'GET').at(-1);
      const params = new URL(last!.url).searchParams;
      expect(params.get('family')).toBe('effect');
      expect(params.get('visibility')).toBe('public');
      expect(params.get('status')).toBe('merged');
      expect(params.get('q')).toBe('draw');
    });
    await click(getButton(host, 'Clear filters'));
    await waitFor(() => {
      const last = requestBodies(requests, '/admin/card-tags/tags', 'GET').at(-1);
      const params = new URL(last!.url).searchParams;
      expect(params.get('q')).toBeNull();
      expect(params.get('family')).toBeNull();
      expect(params.get('status')).toBe('active');
    });

    await click(getButton(host, /Next/));
    await waitFor(() => {
      expect(host.textContent).toContain('Ramp');
      expect(new URL(requestBodies(requests, '/admin/card-tags/tags', 'GET').at(-1)!.url).searchParams.get('pagenumber')).toBe('1');
    });
    await click(getButton(host, /Previous/));
    await waitFor(() => {
      expect(host.textContent).toContain('Draw card');
    });

    const item = getButton(host, /Draw card/);
    await click(item);
    await waitFor(() => {
      expect(host.textContent).toContain('Draws one or more cards.');
      expect(host.textContent).toContain('Draw card');
      expect(host.textContent).toContain('Label');
      expect(host.querySelector('[aria-label="Tag details"]')).not.toBeNull();
    });

    await click(getButton(host, 'Edit tag'));
    const label = getField<HTMLInputElement>(host, 'Label');
    const editForm = label.closest('form');
    await typeInto(label, 'Draw cards');
    await choose(getField<HTMLSelectElement>(editForm!, 'Visibility'), 'internal');
    await submitForm(editForm);
    await waitFor(() => {
      expect(patches).toHaveLength(1);
      expect(patches[0]).toMatchObject({
        tag_key: 'draw-card',
        label: 'Draw cards',
        visibility: 'internal',
        aliases: ['draw'],
      });
      expect(host.textContent).toContain('Draw cards');
      expect(host.textContent).toContain('Internal');
    });

    const aliasField = getField<HTMLInputElement>(host, 'New alias');
    await typeInto(aliasField, 'card-draw');
    await submitForm(aliasField.closest('form'));
    await waitFor(() => {
      expect(host.textContent).toContain('card-draw');
      expect(getButton(host, 'Remove alias draw')).toBeDefined();
    });

    await click(getButton(host, 'Remove alias draw'));
    await waitFor(() => {
      expect(queryButton(host, 'Remove alias draw')).toBeUndefined();
      expect(
        requests.some(
          (request) =>
            request.method === 'DELETE' &&
            new URL(request.url).pathname.endsWith('/tags/tag-1/aliases/draw'),
        ),
      ).toBe(true);
    });

    await click(getButton(host, 'Merge into another tag'));
    await waitFor(() => {
      expect(host.textContent).toContain('will be marked as merged');
    });
    const targetSelect = getField<HTMLSelectElement>(host, 'Target tag');
    await choose(targetSelect, 'tag-2');
    await click(getButton(host, 'Confirm merge'));
    await waitFor(() => {
      const mergeRequest = requestBodies(requests, '/admin/card-tags/tags/tag-1/merge', 'POST')[0];
      expect(mergeRequest).toBeDefined();
      expect(host.textContent).toContain('Ramp');
    });
    const mergeBody = await requestBodies(requests, '/admin/card-tags/tags/tag-1/merge', 'POST')[0].json();
    expect(mergeBody).toEqual({ target_tag_id: 'tag-2' });
  });

  it('creates a tag, handles empty lists and retries a failed list', async () => {
    let failList = true;
    let created: typeof TAG | null = null;
    const { requests } = stubFetch(async (request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/tags') && request.method === 'POST') {
        const body = (await request.json()) as Record<string, unknown>;
        created = {
          ...TAG,
          id: 'tag-new',
          tag_key: body.tag_key as string,
          label: body.label as string,
          definition: body.definition as string,
          aliases: body.aliases as string[],
          version: 1,
        };
        return json(created, 201);
      }
      if (pathname.endsWith('/admin/card-tags/tags/tag-new')) return json(created ?? TAG);
      if (pathname.endsWith('/admin/card-tags/tags')) {
        if (failList) {
          failList = false;
          return json({ error: 'INTERNAL_SERVER_ERROR' }, 500);
        }
        return json({
          items: created ? [created] : [],
          total_count: created ? 1 : 0,
          page_info: PAGE_INFO,
        });
      }
      return json({});
    });

    await renderPage();
    await waitFor(() => {
      expect(host.querySelector('[role="alert"]')?.textContent).toContain(
        'The server failed. Please try again later.',
      );
    });
    await click(getButton(host, 'Retry'));
    await waitFor(() => {
      expect(host.textContent).toContain('No canonical tags match the filters.');
    });

    await click(getButton(host, 'New tag'));
    await typeInto(getField<HTMLInputElement>(host, 'Tag key'), 'draw-extra');
    await typeInto(getField<HTMLInputElement>(host, 'Label'), 'Draw extra');
    await typeInto(getField<HTMLTextAreaElement>(host, 'Definition'), 'Draws extra cards.');
    await typeInto(getField<HTMLInputElement>(host, 'Aliases'), 'draw, draw-more');
    const form = getField<HTMLInputElement>(host, 'Tag key').closest('form');
    await submitForm(form);
    await waitFor(() => {
      expect(created).not.toBeNull();
      const createRequest = requestBodies(requests, '/admin/card-tags/tags', 'POST')[0];
      expect(createRequest).toBeDefined();
      expect(host.textContent).toContain('Draw extra');
      expect(host.textContent).toContain('draw-more');
    });
    const body = await requestBodies(requests, '/admin/card-tags/tags', 'POST')[0].json();
    expect(body).toMatchObject({
      tag_key: 'draw-extra',
      aliases: ['draw', 'draw-more'],
      family: 'effect',
      visibility: 'public',
    });
  });
});

describe('CardTagsPage proposals', () => {
  it('creates, approves, rejects, merges and filters proposals', async () => {
    let current: CanonicalTagProposal = { ...PROPOSAL };
    const { requests } = stubFetch(async (request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/proposals') && request.method === 'POST') {
        return json(current, 201);
      }
      if (pathname.endsWith('/proposals/prop-1/approve') && request.method === 'POST') {
        current = { ...current, status: 'approved' };
        return json(TAG, 201);
      }
      if (pathname.endsWith('/proposals/prop-1/reject') && request.method === 'POST') {
        const body = (await request.json()) as { review_note: string };
        current = {
          ...current,
          status: 'rejected',
          review_note: body.review_note,
          reviewed_by: 'admin',
        };
        return json(current);
      }
      if (pathname.endsWith('/proposals/prop-1/merge') && request.method === 'POST') {
        current = {
          ...current,
          status: 'merged',
          merged_into_tag_id: 'tag-2',
          reviewed_by: 'admin',
        };
        return json(current);
      }
      if (pathname.endsWith('/admin/card-tags/proposals')) {
        const status = url.searchParams.get('status') ?? 'pending';
        const isPending = status === 'pending';
        const listStatus = isPending ? 'pending' : status;
        return json({
          items: isPending ? [{ ...PROPOSAL }] : [{ ...PROPOSAL, status: listStatus }],
          total_count: 1,
          page_info: PAGE_INFO,
        });
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Proposals'));
    await waitFor(() => {
      expect(host.textContent).toContain('treasure');
      expect(host.textContent).toContain('Creates Treasure tokens.');
      expect(host.textContent).toContain('agent');
    });

    await click(getButton(host, 'New proposal'));
    await typeInto(getField<HTMLInputElement>(host, 'Proposed key'), 'treasure');
    await typeInto(getField<HTMLInputElement>(host, 'Label'), 'Treasure');
    await typeInto(getField<HTMLTextAreaElement>(host, 'Definition'), 'Creates Treasure.');
    await submitForm(getField<HTMLInputElement>(host, 'Proposed key').closest('form'));
    await waitFor(() => {
      expect(requestBodies(requests, '/admin/card-tags/proposals', 'POST')).toHaveLength(1);
    });

    await click(getButton(host, 'Approve'));
    await waitFor(() => {
      expect(
        requests.some(
          (request) =>
            request.method === 'POST' &&
            new URL(request.url).pathname.endsWith('/proposals/prop-1/approve'),
        ),
      ).toBe(true);
    });

    await click(getButton(host, 'Reject'));
    const note = getField<HTMLTextAreaElement>(host, 'Rejection note');
    await typeInto(note, 'Duplicate of draw-card');
    await click(getButton(host, 'Confirm rejection'));
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/proposals/prop-1/reject', 'POST'),
      ).toHaveLength(1);
    });
    expect(
      await requestBodies(requests, '/admin/card-tags/proposals/prop-1/reject', 'POST')[0].json(),
    ).toEqual({ review_note: 'Duplicate of draw-card' });

    await click(getButton(host, 'Merge into existing'));
    await waitFor(() => {
      expect(getField<HTMLSelectElement>(host, 'Target tag')).toBeDefined();
    });
    await choose(getField<HTMLSelectElement>(host, 'Target tag'), 'tag-2');
    await click(getButton(host, 'Merge proposal'));
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/proposals/prop-1/merge', 'POST'),
      ).toHaveLength(1);
    });
    expect(
      await requestBodies(requests, '/admin/card-tags/proposals/prop-1/merge', 'POST')[0].json(),
    ).toEqual({ target_tag_id: 'tag-2' });

    await choose(getField<HTMLSelectElement>(host, 'Proposal status'), 'approved');
    await waitFor(() => {
      const last = requestBodies(requests, '/admin/card-tags/proposals', 'GET').at(-1);
      expect(new URL(last!.url).searchParams.get('status')).toBe('approved');
      expect(host.textContent).toContain('Approved');
      expect(queryButton(host, 'Approve')).toBeUndefined();
    });
  });
});

describe('CardTagsPage assignments', () => {
  it('loads evidence, filters, corrects, adds and removes assignments', async () => {
    let assignments: CanonicalCardTagAssignment[] = [{ ...ASSIGNMENT }, { ...ASSIGNMENT2 }];
    const { requests } = stubFetch(async (request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/cards/7') && request.method === 'GET') {
        return json({ card_id: 7, oracle_id: 'oracle-1', assignments });
      }
      if (pathname.includes('/admin/card-tags/cards/7/assignments/') && request.method === 'PUT') {
        const tagId = pathname.split('/').pop() ?? '';
        const body = (await request.json()) as {
          intensity: 'strong' | 'medium' | 'weak';
          confidence: 'high' | 'medium' | 'low';
          evidence?: string;
        };
        const existing = assignments.find((item) => item.tag_id === tagId);
        if (existing) {
          const updated: CanonicalCardTagAssignment = {
            ...existing,
            intensity: body.intensity,
            confidence: body.confidence,
            evidence: body.evidence ?? existing.evidence,
            source: 'admin',
            is_locked: true,
          };
          assignments = assignments.map((item) =>
            item.tag_id === tagId ? updated : item,
          );
          return json(updated);
        }
        const added: CanonicalCardTagAssignment = {
          ...ASSIGNMENT,
          assignment_id: 'a-new',
          tag_id: tagId,
          tag_key: 'ramp',
          intensity: body.intensity,
          confidence: body.confidence,
          evidence: body.evidence ?? null,
          source: 'admin',
          is_locked: true,
        };
        assignments = [...assignments, added];
        return json(added);
      }
      if (pathname.includes('/admin/card-tags/cards/7/assignments/') && request.method === 'DELETE') {
        const tagId = pathname.split('/').pop() ?? '';
        assignments = assignments.filter((item) => item.tag_id !== tagId);
        return noContent();
      }
      if (pathname.endsWith('/admin/card-tags/cards/8')) {
        return json({ card_id: 8, oracle_id: null, assignments: [] });
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Assignments'));
    await waitFor(() => {
      expect(host.textContent).toContain('Enter a card ID to review');
    });
    const cardIdField = getField<HTMLInputElement>(host, 'Card ID');
    await typeInto(cardIdField, 'abc');
    await submitForm(cardIdField.closest('form'));
    await waitFor(() => {
      expect(host.textContent).toContain('Enter a positive card ID.');
    });

    await typeInto(cardIdField, '7');
    await submitForm(cardIdField.closest('form'));
    await waitFor(() => {
      expect(host.textContent).toContain('Card #7');
      expect(host.textContent).toContain('Oracle: oracle-1');
      expect(host.textContent).toContain('draw-card');
      expect(host.textContent).toContain('tagger-evidence: oracle text draws a card');
      expect(host.textContent).toContain('AI text');
      expect(host.textContent).toContain('v3');
      expect(host.textContent).toContain('m1');
      expect(host.textContent).toContain('p1');
      expect(host.querySelectorAll('[data-testid="assignment-item"]')).toHaveLength(2);
    });

    await choose(getField<HTMLSelectElement>(host, 'Filter assignments'), 'low');
    await waitFor(() => {
      expect(host.querySelectorAll('[data-testid="assignment-item"]')).toHaveLength(1);
      expect(host.textContent).toContain('draw-card');
      expect(host.textContent).not.toContain('ramp');
    });
    await choose(getField<HTMLSelectElement>(host, 'Filter assignments'), 'automated');
    await waitFor(() => {
      expect(host.querySelectorAll('[data-testid="assignment-item"]')).toHaveLength(1);
    });
    await choose(getField<HTMLSelectElement>(host, 'Filter assignments'), 'unlocked');
    await waitFor(() => {
      expect(host.querySelectorAll('[data-testid="assignment-item"]')).toHaveLength(1);
    });
    await choose(getField<HTMLSelectElement>(host, 'Filter assignments'), 'all');

    const firstItem = host.querySelector('[data-testid="assignment-item"]')!;
    await click(getButton(firstItem, 'Correct'));
    const correctForm = getField<HTMLTextAreaElement>(host, 'Evidence (including Tagger when present)').closest('form');
    await choose(getField<HTMLSelectElement>(host, 'Intensity'), 'medium');
    await choose(getField<HTMLSelectElement>(host, 'Confidence'), 'high');
    await typeInto(
      getField<HTMLTextAreaElement>(host, 'Evidence (including Tagger when present)'),
      'Reviewed by admin',
    );
    await submitForm(correctForm);
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/cards/7/assignments/tag-1', 'PUT'),
      ).toHaveLength(1);
      expect(host.textContent).toContain('Reviewed by admin');
      expect(host.textContent).toContain('Admin override locked');
    });
    expect(
      await requestBodies(requests, '/admin/card-tags/cards/7/assignments/tag-1', 'PUT')[0].json(),
    ).toEqual({ intensity: 'medium', confidence: 'high', evidence: 'Reviewed by admin' });

    await click(getButton(host, 'Add tag'));
    await waitFor(() => {
      expect(host.textContent).toContain('Add canonical tag');
    });
    const addPanel = host.querySelector('[aria-label="Add canonical tag"]')!;
    await waitFor(() => {
      expect(addPanel.querySelector('select')).not.toBeNull();
    });
    await choose(getField<HTMLSelectElement>(addPanel, 'Tag'), 'tag-2');
    const addForm = addPanel.querySelector('form')!;
    await submitForm(addForm);
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/cards/7/assignments/tag-2', 'PUT'),
      ).toHaveLength(1);
      expect(host.querySelectorAll('[data-testid="assignment-item"]')).toHaveLength(2);
    });

    const itemToRemove = Array.from(
      host.querySelectorAll('[data-testid="assignment-item"]'),
    ).find((item) => item.textContent?.includes('draw-card'))!;
    await click(getButton(itemToRemove, 'Remove'));
    await waitFor(() => {
      expect(host.textContent).toContain('Remove “draw-card” from this card?');
    });
    await click(getButton(itemToRemove, 'Confirm removal'));
    await waitFor(() => {
      expect(
        requests.some(
          (request) =>
            request.method === 'DELETE' &&
            new URL(request.url).pathname.endsWith('/cards/7/assignments/tag-1'),
        ),
      ).toBe(true);
      expect(host.querySelectorAll('[data-testid="assignment-item"]')).toHaveLength(1);
    });

    await typeInto(cardIdField, '8');
    await submitForm(cardIdField.closest('form'));
    await waitFor(() => {
      expect(host.textContent).toContain('Card #8');
      expect(host.textContent).toContain('assignments use the card ID fallback');
      expect(host.textContent).toContain('No canonical tag assignments for this card.');
    });
  });
});

describe('CardTagsPage audit and keyboard tabs', () => {
  it('filters and paginates audit events and supports tab keyboard navigation', async () => {
    const { requests } = stubFetch((_request, url) => {
      if (url.pathname.endsWith('/admin/card-tags/audit')) {
        const page = url.searchParams.get('pagenumber') ?? '0';
        const hasTarget = url.searchParams.has('target_id');
        const items = hasTarget || page === '1'
          ? [
              {
                ...AUDIT,
                id: 'ev-2',
                action: 'unknown_action',
                target_type: 'assignment',
                target_id: 'target-2',
              },
            ]
          : [{ ...AUDIT }];
        return json({
          items,
          total_count: 2,
          page_info: {
            current_page: Number(page),
            page_size: 20,
            total_pages: 2,
            has_next_page: page === '0',
            has_previous_page: page === '1',
          },
        });
      }
      return json({});
    });

    await renderPage();
    const tablist = getByRole(host, 'tablist');
    const wordTab = getByRole<HTMLButtonElement>(host, 'tab', 'Vocabulary');
    expect(wordTab.getAttribute('aria-selected')).toBe('true');
    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true }));
    });
    await waitFor(() => {
      expect(getByRole(host, 'tab', 'Audit').getAttribute('aria-selected')).toBe('true');
      expect(host.textContent).toContain('Tag created');
    });
    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
    });
    await waitFor(() => {
      expect(getByRole(host, 'tab', 'Vocabulary').getAttribute('aria-selected')).toBe('true');
    });
    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true }));
    });
    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'Home', bubbles: true }));
    });
    await click(getByRole(host, 'tab', 'Audit'));
    await waitFor(() => {
      expect(host.textContent).toContain('admin');
      expect(host.textContent).toContain('tag-1');
    });
    await batchDetails(host);
    await click(getButton(host, /Next/));
    await waitFor(() => {
      expect(host.textContent).toContain('unknown_action');
      expect(new URL(requestBodies(requests, '/admin/card-tags/audit', 'GET').at(-1)!.url).searchParams.get('pagenumber')).toBe('1');
    });

    const targetField = getField<HTMLInputElement>(host, 'Target ID (UUID)');
    await typeInto(targetField, 'target-abc');
    await submitForm(targetField.closest('form'));
    await waitFor(() => {
      const last = requestBodies(requests, '/admin/card-tags/audit', 'GET').at(-1);
      expect(new URL(last!.url).searchParams.get('target_id')).toBe('target-abc');
    });
    await click(getButton(host, 'Clear filters'));
    await waitFor(() => {
      const last = requestBodies(requests, '/admin/card-tags/audit', 'GET').at(-1);
      expect(new URL(last!.url).searchParams.get('target_id')).toBeNull();
    });
  });
});

describe('CardTagsPage recommendations', () => {
  it('reviews recommendations with resolved tags, detail conflicts and feedback', async () => {
    let recommendations = [{ ...RECOMMENDATION }, { ...RECOMMENDATION2 }];
    const conflicts: Record<string, boolean> = { 'rec-1': false, 'rec-2': true };
    const { requests } = stubFetch(async (request, url) => {
      const pathname = url.pathname;
      if (
        pathname.endsWith('/admin/card-tags/recommendations/rec-1/approve') &&
        request.method === 'POST'
      ) {
        recommendations = recommendations.map((item) =>
          item.id === 'rec-1'
            ? {
                ...item,
                status: 'approved' as const,
                reviewed_by: 'admin',
                reviewed_at: '2026-12-21T14:00:00Z',
              }
            : item,
        );
        return json({
          ...recommendations.find((item) => item.id === 'rec-1')!,
          assignment_conflict: conflicts['rec-1'],
        });
      }
      if (
        pathname.endsWith('/admin/card-tags/recommendations/rec-2/reject') &&
        request.method === 'POST'
      ) {
        const body = (await request.json()) as { review_note?: string | null };
        recommendations = recommendations.map((item) =>
          item.id === 'rec-2'
            ? {
                ...item,
                status: 'rejected' as const,
                review_note: body.review_note ?? null,
                reviewed_by: 'admin',
                reviewed_at: '2026-12-21T14:05:00Z',
              }
            : item,
        );
        return json({
          ...recommendations.find((item) => item.id === 'rec-2')!,
          assignment_conflict: conflicts['rec-2'],
        });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-1') && request.method === 'GET') {
        return json({
          ...recommendations.find((item) => item.id === 'rec-1')!,
          assignment_conflict: conflicts['rec-1'],
        });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-2') && request.method === 'GET') {
        return json({
          ...recommendations.find((item) => item.id === 'rec-2')!,
          assignment_conflict: conflicts['rec-2'],
        });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations') && request.method === 'GET') {
        const status = url.searchParams.get('status') ?? 'pending';
        const items = recommendations.filter((item) => item.status === status);
        return json({ items, total_count: items.length, page_info: PAGE_INFO });
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Recommendations'));
    const items = () =>
      Array.from(host.querySelectorAll<HTMLElement>('[data-testid="recommendation-item"]'));

    await waitFor(() => {
      expect(items()).toHaveLength(2);
      expect(host.textContent).toContain('Draw card');
      expect(host.textContent).toContain('draw-card');
      expect(host.textContent).toContain('Effect');
      expect(host.textContent).toContain('Oracle: oracle-1');
      expect(host.textContent).toContain('Creates a Treasure token.');
      expect(host.textContent).toContain('Strong');
      expect(host.textContent).toContain('Low');
      expect(host.textContent).toContain('Pending');
      expect(host.textContent).toContain('Card #42');
      expect(host.textContent).toContain('Fallback ramp evidence.');
      expect(host.textContent).toContain('Approve');
      expect(host.textContent).toContain('Reject');
    });

    const conflictItem = items().find((item) => item.textContent?.includes('Card #42'))!;
    await waitFor(() => {
      expect(conflictItem.textContent).toContain(
        'Approval is blocked because this card and tag already have a manual, admin, or locked assignment. You can still reject this recommendation.',
      );
      expect(getButton(conflictItem, 'Approve').disabled).toBe(true);
      expect(getButton(conflictItem, 'Reject').disabled).toBe(false);
    });

    const first = items().find((item) => item.textContent?.includes('Oracle: oracle-1'))!;
    await waitFor(() => {
      expect(getButton(first, 'Approve').disabled).toBe(false);
    });
    await click(getButton(first, 'Approve'));
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/recommendations/rec-1/approve', 'POST'),
      ).toHaveLength(1);
      expect(host.textContent).toContain('Recommendation approved.');
      expect(items()).toHaveLength(1);
      expect(items()[0].textContent).toContain('Card #42');
    });

    const remaining = items()[0];
    await click(getButton(remaining, 'Reject'));
    const note = getField<HTMLTextAreaElement>(remaining, 'Review note (optional)');
    await typeInto(note, 'Needs a clearer explanation');
    await click(getButton(remaining, 'Confirm rejection'));
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/recommendations/rec-2/reject', 'POST'),
      ).toHaveLength(1);
      expect(host.textContent).toContain('Recommendation rejected.');
      expect(host.textContent).toContain('No recommendations with these filters.');
    });
    expect(
      await requestBodies(requests, '/admin/card-tags/recommendations/rec-2/reject', 'POST')[0].json(),
    ).toEqual({ review_note: 'Needs a clearer explanation' });
  });

  it('shows loading, error/retry and empty recommendation states', async () => {
    const first = deferred<Response>();
    let calls = 0;
    stubFetch((_request, url) => {
      if (url.pathname.endsWith('/admin/card-tags/recommendations')) {
        calls += 1;
        if (calls === 1) return first.promise;
        return json({ items: [], total_count: 0, page_info: PAGE_INFO });
      }
      if (url.pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Recommendations'));
    await waitFor(() => {
      expect(host.querySelector('[role="tabpanel"] p[role="status"]')?.textContent).toContain(
        'Loading…',
      );
    });
    await act(async () => {
      first.resolve(json({ error: 'INTERNAL_SERVER_ERROR' }, 500));
    });
    await waitFor(() => {
      expect(host.querySelector('[role="alert"]')?.textContent).toContain(
        'The server failed. Please try again later.',
      );
    });
    await click(getButton(host, 'Retry'));
    await waitFor(() => {
      expect(host.textContent).toContain('No recommendations with these filters.');
      expect(host.textContent).toContain('0 recommendations');
    });
  });

  it('filters, paginates, resets the page and shows reviewed metadata', async () => {
    const approved = {
      ...RECOMMENDATION,
      id: 'rec-approved',
      status: 'approved' as const,
      reviewed_by: 'reviewer',
      reviewed_at: '2026-12-22T12:00:00Z',
      review_note: 'Looks correct',
    };
    const { requests } = stubFetch((_request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/recommendations')) {
        const status = url.searchParams.get('status');
        const page = url.searchParams.get('pagenumber') ?? '0';
        if (status === 'approved') {
          return json({
            items: [approved],
            total_count: 1,
            page_info: { ...PAGE_INFO, current_page: 0 },
          });
        }
        const items = page === '1' ? [{ ...RECOMMENDATION2 }] : [{ ...RECOMMENDATION }];
        return json({
          items,
          total_count: 2,
          page_info: {
            ...PAGE_INFO,
            total_pages: 2,
            has_next_page: page === '0',
            has_previous_page: page === '1',
          },
        });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-1')) {
        return json(RECOMMENDATION);
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-2')) {
        return json(RECOMMENDATION2);
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Recommendations'));
    await waitFor(() => {
      expect(host.textContent).toContain('Draw card');
      expect(host.textContent).toContain('2 recommendations');
    });
    const initial = new URL(
      requestBodies(requests, '/admin/card-tags/recommendations', 'GET')[0].url,
    );
    expect(initial.searchParams.get('status')).toBe('pending');
    expect(initial.searchParams.get('confidence')).toBeNull();
    expect(initial.searchParams.get('pagenumber')).toBe('0');

    await click(getButton(host, /Next/));
    await waitFor(() => {
      expect(host.textContent).toContain('Card #42');
      expect(
        new URL(
          requestBodies(requests, '/admin/card-tags/recommendations', 'GET').at(-1)!.url,
        ).searchParams.get('pagenumber'),
      ).toBe('1');
    });

    await choose(getField<HTMLSelectElement>(host, 'Recommendation status'), 'approved');
    await waitFor(() => {
      const last = new URL(
        requestBodies(requests, '/admin/card-tags/recommendations', 'GET').at(-1)!.url,
      );
      expect(last.searchParams.get('status')).toBe('approved');
      expect(last.searchParams.get('pagenumber')).toBe('0');
      expect(host.textContent).toContain('Approved');
      expect(host.textContent).toContain('reviewer');
      expect(host.textContent).toContain('Looks correct');
      expect(host.textContent).toContain('Dec 22, 2026');
      expect(queryButton(host, 'Approve')).toBeUndefined();
      expect(queryButton(host, 'Reject')).toBeUndefined();
    });

    await choose(getField<HTMLSelectElement>(host, 'Confidence'), 'high');
    await waitFor(() => {
      const last = new URL(
        requestBodies(requests, '/admin/card-tags/recommendations', 'GET').at(-1)!.url,
      );
      expect(last.searchParams.get('status')).toBe('approved');
      expect(last.searchParams.get('confidence')).toBe('high');
      expect(last.searchParams.get('pagenumber')).toBe('0');
    });
  });

  it('surfaces approval conflicts and rejects without a note', async () => {
    const { requests } = stubFetch(async (request, url) => {
      const pathname = url.pathname;
      if (
        pathname.endsWith('/admin/card-tags/recommendations/rec-1/approve') &&
        request.method === 'POST'
      ) {
        return json({ error: 'TAGGING_REVIEW_CONFLICT' }, 409);
      }
      if (
        pathname.endsWith('/admin/card-tags/recommendations/rec-2/reject') &&
        request.method === 'POST'
      ) {
        return json({ error: 'TAGGING_REVIEW_CONFLICT' }, 409);
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-1') && request.method === 'GET') {
        return json(RECOMMENDATION);
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-2') && request.method === 'GET') {
        return json({ ...RECOMMENDATION2, assignment_conflict: false });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations') && request.method === 'GET') {
        return json({
          items: [RECOMMENDATION, { ...RECOMMENDATION2, assignment_conflict: false }],
          total_count: 2,
          page_info: PAGE_INFO,
        });
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Recommendations'));
    const items = () =>
      Array.from(host.querySelectorAll<HTMLElement>('[data-testid="recommendation-item"]'));
    await waitFor(() => expect(items()).toHaveLength(2));

    const first = items().find((item) => item.textContent?.includes('Oracle: oracle-1'))!;
    await waitFor(() => {
      expect(getButton(first, 'Approve').disabled).toBe(false);
    });
    await click(getButton(first, 'Approve'));
    await waitFor(() => {
      expect(items().find((item) => item.textContent?.includes('Oracle: oracle-1'))?.textContent)
        .toContain(
          'The recommendation is no longer pending or conflicts with a manual or locked assignment.',
        );
    });
    const firstAfter = items().find((item) => item.textContent?.includes('Oracle: oracle-1'))!;
    expect(getButton(firstAfter, 'Reject').disabled).toBe(false);

    const second = items().find((item) => item.textContent?.includes('Card #42'))!;
    await click(getButton(second, 'Reject'));
    await click(getButton(second, 'Confirm rejection'));
    await waitFor(() => {
      expect(
        requestBodies(requests, '/admin/card-tags/recommendations/rec-2/reject', 'POST'),
      ).toHaveLength(1);
      expect(second.querySelector('[role="alert"]')?.textContent).toContain(
        'The recommendation is no longer pending or conflicts with a manual or locked assignment.',
      );
    });
    expect(
      await requestBodies(requests, '/admin/card-tags/recommendations/rec-2/reject', 'POST')[0].text(),
    ).toBe('');
  });

  it('waits for detail conflict checks, retries detail errors and resolves missing tags', async () => {
    const firstDetail = deferred<Response>();
    let secondDetailCalls = 0;
    const { requests } = stubFetch((_request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-1')) {
        return firstDetail.promise;
      }
      if (pathname.endsWith('/admin/card-tags/recommendations/rec-2')) {
        secondDetailCalls += 1;
        if (secondDetailCalls === 1) {
          return json({ error: 'INTERNAL_SERVER_ERROR' }, 500);
        }
        return json({ ...RECOMMENDATION2, assignment_conflict: false });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations')) {
        return json({
          items: [RECOMMENDATION, RECOMMENDATION2],
          total_count: 2,
          page_info: PAGE_INFO,
        });
      }
      if (pathname.endsWith('/admin/card-tags/tags/tag-1')) {
        return json(TAG);
      }
      if (pathname.endsWith('/admin/card-tags/tags/tag-2')) {
        return json(TAG2);
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [], total_count: 0, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Recommendations'));
    const items = () =>
      Array.from(host.querySelectorAll<HTMLElement>('[data-testid="recommendation-item"]'));
    await waitFor(() => {
      expect(items()).toHaveLength(2);
      const first = items().find((item) => item.textContent?.includes('Oracle: oracle-1'))!;
      expect(first.textContent).toContain('Draw card');
      expect(first.textContent).toContain('draw-card');
      expect(first.textContent).toContain('Effect');
      expect(first.textContent).toContain('Checking existing assignments…');
      expect(getButton(first, 'Approve').disabled).toBe(true);
      expect(getButton(first, 'Reject').disabled).toBe(false);
      const second = items().find((item) => item.textContent?.includes('Card #42'))!;
      expect(second.textContent).toContain('Ramp');
      expect(second.querySelector('[role="alert"]')?.textContent).toContain(
        'The server failed. Please try again later.',
      );
      expect(getButton(second, 'Approve').disabled).toBe(true);
    });

    const second = items().find((item) => item.textContent?.includes('Card #42'))!;
    await click(getButton(second, 'Retry'));
    await waitFor(() => {
      expect(secondDetailCalls).toBe(2);
      const refreshed = items().find((item) => item.textContent?.includes('Card #42'))!;
      expect(refreshed.querySelector('[role="alert"]')).toBeNull();
      expect(getButton(refreshed, 'Approve').disabled).toBe(false);
    });

    await act(async () => {
      firstDetail.resolve(json({ ...RECOMMENDATION, assignment_conflict: true }));
    });
    await waitFor(() => {
      const first = items().find((item) => item.textContent?.includes('Oracle: oracle-1'))!;
      expect(first.textContent).toContain(
        'Approval is blocked because this card and tag already have a manual, admin, or locked assignment. You can still reject this recommendation.',
      );
      expect(getButton(first, 'Approve').disabled).toBe(true);
      expect(getButton(first, 'Reject').disabled).toBe(false);
    });
    expect(
      requests.some(
        (request) =>
          request.method === 'GET' &&
          new URL(request.url).pathname.endsWith('/admin/card-tags/tags/tag-1'),
      ),
    ).toBe(true);
  });
});

describe('CardTagsPage vocabulary gaps', () => {
  it('lists gaps read-only with warning, pagination and keyboard-reachable tabs', async () => {
    const { requests } = stubFetch((_request, url) => {
      const pathname = url.pathname;
      if (pathname.endsWith('/admin/card-tags/vocabulary-gaps')) {
        const page = url.searchParams.get('pagenumber') ?? '0';
        const items = page === '1' ? [GAP2] : [GAP];
        return json({
          items,
          total_count: 2,
          page_info: {
            ...PAGE_INFO,
            current_page: Number(page),
            total_pages: 2,
            has_next_page: page === '0',
            has_previous_page: page === '1',
          },
        });
      }
      if (pathname.endsWith('/admin/card-tags/recommendations')) {
        return json({ items: [], total_count: 0, page_info: PAGE_INFO });
      }
      if (pathname.endsWith('/admin/card-tags/audit')) {
        return json({ items: [], total_count: 0, page_info: PAGE_INFO });
      }
      if (pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [TAG, TAG2], total_count: 2, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    const tablist = getByRole(host, 'tablist');
    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true }));
    });
    await waitFor(() => {
      expect(getByRole(host, 'tab', 'Audit').getAttribute('aria-selected')).toBe('true');
    });
    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true }));
    });
    await waitFor(() => {
      expect(getByRole(host, 'tab', 'Vocabulary gaps').getAttribute('aria-selected')).toBe('true');
      expect(host.textContent).toContain(
        'These are non-canonical vocabulary suggestions from tagging runs. They are read-only and never create canonical tags or proposals from this screen.',
      );
      expect(host.textContent).toContain('extra-turns');
      expect(host.textContent).toContain('Takes extra turns repeatedly.');
      expect(host.textContent).toContain('Oracle: oracle-gap-1');
      expect(host.textContent).toContain('run-gap-1');
      expect(host.textContent).toContain('2 vocabulary gaps');
    });

    const gapItem = host.querySelector('[data-testid="vocabulary-gap-item"]')!;
    expect(gapItem.querySelectorAll('button')).toHaveLength(0);
    expect(queryButton(host, 'New tag')).toBeUndefined();

    await click(getButton(host, /Next/));
    await waitFor(() => {
      const last = new URL(
        requestBodies(requests, '/admin/card-tags/vocabulary-gaps', 'GET').at(-1)!.url,
      );
      expect(last.searchParams.get('pagenumber')).toBe('1');
      expect(host.textContent).toContain('No suggested key');
      expect(host.textContent).toContain('Card #99');
      expect(host.textContent).toContain('Unnamed vocabulary suggestion.');
    });

    await act(async () => {
      tablist.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true }));
    });
    await waitFor(() => {
      expect(getByRole(host, 'tab', 'Recommendations').getAttribute('aria-selected')).toBe('true');
    });
  });

  it('shows gaps loading, error/retry and empty states', async () => {
    const first = deferred<Response>();
    let calls = 0;
    stubFetch((_request, url) => {
      if (url.pathname.endsWith('/admin/card-tags/vocabulary-gaps')) {
        calls += 1;
        if (calls === 1) return first.promise;
        return json({ items: [], total_count: 0, page_info: PAGE_INFO });
      }
      if (url.pathname.endsWith('/admin/card-tags/tags')) {
        return json({ items: [], total_count: 0, page_info: PAGE_INFO });
      }
      return json({});
    });

    await renderPage();
    await click(getByRole(host, 'tab', 'Vocabulary gaps'));
    await waitFor(() => {
      expect(host.querySelector('[role="tabpanel"] p[role="status"]')?.textContent).toContain(
        'Loading…',
      );
    });
    await act(async () => {
      first.resolve(json({ error: 'INTERNAL_SERVER_ERROR' }, 500));
    });
    await waitFor(() => {
      expect(host.querySelector('[role="alert"]')?.textContent).toContain(
        'The server failed. Please try again later.',
      );
    });
    await click(getButton(host, 'Retry'));
    await waitFor(() => {
      expect(host.textContent).toContain('No vocabulary gaps recorded.');
      expect(host.textContent).toContain('0 vocabulary gaps');
    });
  });
});

async function batchDetails(container: HTMLElement) {
  const details = container.querySelector('details');
  await act(async () => {
    details?.querySelector<HTMLElement>('summary')?.click();
  });
  await waitFor(() => {
    expect(container.textContent).toContain('"tag_key": "draw-card"');
  });
}
