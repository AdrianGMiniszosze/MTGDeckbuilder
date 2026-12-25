import { afterEach, describe, expect, it, vi } from 'vitest';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

async function loadApi() {
  vi.resetModules();
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  return {
    cards: await import('./cards'),
    collection: await import('./collection'),
    decks: await import('./decks'),
    sets: await import('./sets'),
    auth: await import('./auth'),
    formats: await import('./formats'),
    cardTags: await import('./cardTags'),
  };
}

function capture() {
  const requests: Request[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    requests.push(request);
    return json({});
  });
  vi.stubGlobal('fetch', fetchMock);
  return { requests, fetchMock };
}

describe('API contract query parameters', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
  });

  it('maps every cards search option to its OpenAPI name', async () => {
    const { requests } = capture();
    const { cards } = await loadApi();

    await cards.searchCards({
      name: 'bolt',
      type: 'Instant',
      rarity: 'rare',
      colors: 'WU',
      colorsMatch: 'within',
      cmcMin: 1,
      cmcMax: 5,
      setId: 3,
      formatId: 2,
      textContains: 'target player, draw, discard',
      keywords: 'flying',
      sortBy: 'power',
      sortOrder: 'desc',
      unique: true,
      pageSize: 20,
      pageNumber: 1,
    });

    const url = new URL(requests[0].url);
    expect(url.pathname).toBe('/api/cards/search');
    expect(url.searchParams.get('name')).toBe('bolt');
    expect(url.searchParams.get('type')).toBe('Instant');
    expect(url.searchParams.get('rarity')).toBe('rare');
    expect(url.searchParams.get('colors')).toBe('WU');
    expect(url.searchParams.get('colors_match')).toBe('within');
    expect(url.searchParams.get('cmc_min')).toBe('1');
    expect(url.searchParams.get('cmc_max')).toBe('5');
    expect(url.searchParams.get('set_id')).toBe('3');
    expect(url.searchParams.get('format_id')).toBe('2');
    expect(url.searchParams.get('text_contains')).toBe('target player, draw, discard');
    expect(url.searchParams.get('keywords')).toBe('flying');
    expect(url.searchParams.get('sort_by')).toBe('power');
    expect(url.searchParams.get('sort_order')).toBe('desc');
    expect(url.searchParams.get('unique')).toBe('true');
    expect(url.searchParams.get('pagesize')).toBe('20');
    expect(url.searchParams.get('pagenumber')).toBe('1');
  });

  it('maps card detail, printings and random parameters', async () => {
    const { requests } = capture();
    const { cards } = await loadApi();

    await cards.getCard(7);
    await cards.getCardPrintings(7, { pageSize: 8, pageNumber: 2, q: 'CST' });
    await cards.getRandomCards({ count: 5, rarity: 'mythic', type: 'Creature', formatId: 1 });

    expect(new URL(requests[0].url).pathname).toBe('/api/cards/7');
    const printings = new URL(requests[1].url);
    expect(printings.pathname).toBe('/api/cards/7/printings');
    expect(printings.searchParams.get('pagesize')).toBe('8');
    expect(printings.searchParams.get('pagenumber')).toBe('2');
    expect(printings.searchParams.get('q')).toBe('CST');
    const random = new URL(requests[2].url);
    expect(random.pathname).toBe('/api/cards/random');
    expect(random.searchParams.get('count')).toBe('5');
    expect(random.searchParams.get('rarity')).toBe('mythic');
    expect(random.searchParams.get('type')).toBe('Creature');
    expect(random.searchParams.get('format_id')).toBe('1');
  });

  it('maps deck summaries, creation and card addition', async () => {
    const { requests } = capture();
    const { decks } = await loadApi();

    await decks.listDeckSummaries({
      userId: 1,
      formatId: 2,
      status: 'draft',
      name: 'Mono Red',
      hasIssues: true,
      validationStatus: 'illegal',
      includeValidation: true,
      pageSize: 100,
      pageNumber: 0,
    });
    await decks.createDeck({ deck_name: 'My Deck', format: 1 });
    await decks.addCardToDeck(9, { card_id: 3, quantity: 2, section: 'sideboard' });
    await decks.addCardToDeck(9, {
      card_id: 4,
      quantity: 1,
      section: 'main',
      finish: 'foil',
    });

    const summaries = new URL(requests[0].url);
    expect(summaries.pathname).toBe('/api/decks/summaries');
    expect(summaries.searchParams.get('user_id')).toBe('1');
    expect(summaries.searchParams.get('format')).toBe('2');
    expect(summaries.searchParams.get('status')).toBe('draft');
    expect(summaries.searchParams.get('name')).toBe('Mono Red');
    expect(summaries.searchParams.get('has_issues')).toBe('true');
    expect(summaries.searchParams.get('validation_status')).toBe('illegal');
    expect(summaries.searchParams.get('include_validation')).toBe('true');
    expect(summaries.searchParams.get('pagesize')).toBe('100');
    expect(summaries.searchParams.get('pagenumber')).toBe('0');

    expect(new URL(requests[1].url).pathname).toBe('/api/decks');
    expect(requests[1].method).toBe('POST');
    expect(await requests[1].json()).toEqual({ deck_name: 'My Deck', format: 1 });

    expect(new URL(requests[2].url).pathname).toBe('/api/decks/9/cards');
    expect(requests[2].method).toBe('POST');
    expect(await requests[2].json()).toEqual({
      card_id: 3,
      quantity: 2,
      section: 'sideboard',
      finish: 'nonfoil',
    });

    expect(new URL(requests[3].url).pathname).toBe('/api/decks/9/cards');
    expect(requests[3].method).toBe('POST');
    expect(await requests[3].json()).toEqual({
      card_id: 4,
      quantity: 1,
      section: 'main',
      finish: 'foil',
    });
  });

  it('maps atomic editor operations and If-Match headers', async () => {
    const { requests } = capture();
    const { decks } = await loadApi();

    await decks.updateDeck(9, { deck_name: 'My Deck', format: 1 }, 3);
    await decks.addCardToDeck(9, { card_id: 3, quantity: 2, section: 'main' }, 4);
    await decks.removeCardFromDeck(9, 3, 1, 'main', 'foil', 5);
    await decks.moveCardInDeck(
      9,
      {
        card_id: 3,
        from_section: 'main',
        from_finish: 'nonfoil',
        to_section: 'sideboard',
        to_finish: 'foil',
      },
      6,
    );
    await decks.setCardQuantity(9, 3, 2, 'main', 'etched', 7);
    await decks.setDeckCompanion(9, 4, 8);
    await decks.setDeckCover(9, 4, 9);
    await decks.moveDeckToFolder(9, 2, 10);
    await decks.importDeck(9, { text: '4 Lightning Bolt', mode: 'merge', dry_run: true }, 11);
    await decks.importDeck(9, { text: '4 Lightning Bolt', mode: 'merge', dry_run: false }, 12);

    expect(new URL(requests[0].url).pathname).toBe('/api/decks/9');
    expect(requests[0].method).toBe('PUT');
    expect(requests[0].headers.get('If-Match')).toBe('3');

    expect(new URL(requests[1].url).pathname).toBe('/api/decks/9/cards');
    expect(requests[1].method).toBe('POST');
    expect(requests[1].headers.get('If-Match')).toBe('4');

    const removeUrl = new URL(requests[2].url);
    expect(removeUrl.pathname).toBe('/api/decks/9/cards/3');
    expect(removeUrl.searchParams.get('quantity')).toBe('1');
    expect(removeUrl.searchParams.get('section')).toBe('main');
    expect(removeUrl.searchParams.get('finish')).toBe('foil');
    expect(requests[2].method).toBe('DELETE');
    expect(requests[2].headers.get('If-Match')).toBe('5');

    expect(new URL(requests[3].url).pathname).toBe('/api/decks/9/cards/move');
    expect(requests[3].method).toBe('POST');
    expect(requests[3].headers.get('If-Match')).toBe('6');
    expect(await requests[3].json()).toEqual({
      card_id: 3,
      from_section: 'main',
      from_finish: 'nonfoil',
      to_section: 'sideboard',
      to_finish: 'foil',
    });

    const quantityUrl = new URL(requests[4].url);
    expect(quantityUrl.pathname).toBe('/api/decks/9/cards/3');
    expect(quantityUrl.searchParams.get('section')).toBe('main');
    expect(quantityUrl.searchParams.get('finish')).toBe('etched');
    expect(requests[4].method).toBe('PUT');
    expect(requests[4].headers.get('If-Match')).toBe('7');
    expect(await requests[4].json()).toEqual({ quantity: 2 });

    expect(new URL(requests[5].url).pathname).toBe('/api/decks/9/companion');
    expect(requests[5].headers.get('If-Match')).toBe('8');
    expect(new URL(requests[6].url).pathname).toBe('/api/decks/9/cover');
    expect(requests[6].headers.get('If-Match')).toBe('9');
    expect(new URL(requests[7].url).pathname).toBe('/api/decks/9/folder');
    expect(requests[7].headers.get('If-Match')).toBe('10');
    expect(requests[8].headers.get('If-Match')).toBeNull();
    expect(requests[9].headers.get('If-Match')).toBe('12');
  });

  it('maps private links, shared reads and URL import', async () => {
    const { requests } = capture();
    const { decks } = await loadApi();

    await decks.createDeckShareLink(9, 30);
    await decks.listDeckShareLinks(9);
    await decks.revokeDeckShareLink(9, 44);
    await decks.getSharedDeck('tok en');
    await decks.copySharedDeck('tok en', 'Copy name');
    await decks.importDeckFromUrl(
      9,
      { url: 'https://archidekt.com/decks/42', mode: 'merge', dry_run: true },
      7,
    );
    await decks.importDeckFromUrl(
      9,
      { url: 'https://archidekt.com/decks/42', mode: 'replace', dry_run: false },
      8,
    );

    expect(new URL(requests[0].url).pathname).toBe('/api/decks/9/share-links');
    expect(requests[0].method).toBe('POST');
    expect(await requests[0].json()).toEqual({ expires_in_days: 30 });

    expect(new URL(requests[1].url).pathname).toBe('/api/decks/9/share-links');
    expect(requests[1].method).toBe('GET');

    expect(new URL(requests[2].url).pathname).toBe('/api/decks/9/share-links/44');
    expect(requests[2].method).toBe('DELETE');

    expect(new URL(requests[3].url).pathname).toBe('/api/shared/decks/tok%20en');
    expect(requests[3].method).toBe('GET');

    expect(new URL(requests[4].url).pathname).toBe('/api/shared/decks/tok%20en/copy');
    expect(requests[4].method).toBe('POST');
    expect(await requests[4].json()).toEqual({ deck_name: 'Copy name' });

    expect(new URL(requests[5].url).pathname).toBe('/api/decks/9/import-url');
    expect(requests[5].method).toBe('POST');
    expect(requests[5].headers.get('If-Match')).toBeNull();
    expect(await requests[5].json()).toEqual({
      url: 'https://archidekt.com/decks/42',
      mode: 'merge',
      dry_run: true,
    });

    expect(new URL(requests[6].url).pathname).toBe('/api/decks/9/import-url');
    expect(requests[6].headers.get('If-Match')).toBe('8');
    expect(await requests[6].json()).toEqual({
      url: 'https://archidekt.com/decks/42',
      mode: 'replace',
      dry_run: false,
    });
  });

  it('forwards filters across every summary page', async () => {
    const urls: URL[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = toRequest(input, init);
        const url = new URL(request.url);
        urls.push(url);
        const page = Number(url.searchParams.get('pagenumber'));
        return json({
          decks: [
            {
              id: page + 1,
              user_id: 1,
              deck_name: `Deck ${page + 1}`,
              main_count: 0,
              sideboard_count: 0,
              maybeboard_count: 0,
            },
          ],
          total_count: 2,
          page_info: {
            current_page: page,
            page_size: 100,
            total_pages: 2,
            has_next_page: page === 0,
            has_previous_page: page > 0,
          },
        });
      }),
    );
    const { decks } = await loadApi();

    const result = await decks.listAllDeckSummaries(1, {
      name: 'red',
      status: 'draft',
      hasIssues: true,
      validationStatus: 'illegal',
      includeValidation: true,
    });

    expect(result.map((deck) => deck.id)).toEqual([1, 2]);
    expect(urls).toHaveLength(2);
    for (const [index, url] of urls.entries()) {
      expect(url.pathname).toBe('/api/decks/summaries');
      expect(url.searchParams.get('user_id')).toBe('1');
      expect(url.searchParams.get('name')).toBe('red');
      expect(url.searchParams.get('status')).toBe('draft');
      expect(url.searchParams.get('has_issues')).toBe('true');
      expect(url.searchParams.get('validation_status')).toBe('illegal');
      expect(url.searchParams.get('include_validation')).toBe('true');
      expect(url.searchParams.get('pagesize')).toBe('100');
      expect(url.searchParams.get('pagenumber')).toBe(String(index));
    }
  });

  it('maps every collection option to its OpenAPI name', async () => {
    const { requests } = capture();
    const { collection } = await loadApi();

    await collection.listCollection({
      pageSize: 20,
      pageNumber: 2,
      search: '50%_\\',
      set: 'DMU',
      rarity: 'mythic',
      finish: 'foil',
      condition: 'near_mint',
      language: 'es',
      sort: 'updated_at',
      direction: 'desc',
    });

    const url = new URL(requests[0].url);
    expect(url.pathname).toBe('/api/collection');
    expect(url.searchParams.get('pagesize')).toBe('20');
    expect(url.searchParams.get('pagenumber')).toBe('2');
    expect(url.searchParams.get('search')).toBe('50%_\\');
    expect(url.searchParams.get('set')).toBe('DMU');
    expect(url.searchParams.get('rarity')).toBe('mythic');
    expect(url.searchParams.get('finish')).toBe('foil');
    expect(url.searchParams.get('condition')).toBe('near_mint');
    expect(url.searchParams.get('language')).toBe('es');
    expect(url.searchParams.get('sort')).toBe('updated_at');
    expect(url.searchParams.get('direction')).toBe('desc');
  });

  it('maps the set and format queries', async () => {
    const { requests } = capture();
    const { sets, formats } = await loadApi();

    await sets.listSets(6, 1, 'modern');
    await sets.getSet(4);
    await formats.listFormats();

    const setsUrl = new URL(requests[0].url);
    expect(setsUrl.pathname).toBe('/api/sets');
    expect(setsUrl.searchParams.get('pageSize')).toBe('6');
    expect(setsUrl.searchParams.get('pageNumber')).toBe('1');
    expect(setsUrl.searchParams.get('q')).toBe('modern');
    expect(new URL(requests[1].url).pathname).toBe('/api/sets/4');
    expect(new URL(requests[2].url).pathname).toBe('/api/formats');
  });

  it('maps canonical card tag admin operations and the public read', async () => {
    const { requests } = capture();
    const { cardTags, cards } = await loadApi();

    await cardTags.listCanonicalTags({
      q: 'draw',
      family: 'effect',
      visibility: 'public',
      status: 'active',
      pageSize: 15,
      pageNumber: 2,
    });
    await cardTags.createCanonicalTag({
      tag_key: 'draw-card',
      label: 'Draw card',
      definition: 'Draws cards.',
      family: 'effect',
      visibility: 'public',
      aliases: ['draw'],
    });
    await cardTags.getCanonicalTag('tag-1');
    await cardTags.updateCanonicalTag('tag-1', {
      tag_key: 'draw-card',
      label: 'Draw cards',
      definition: 'Draws one or more cards.',
      family: 'effect',
      visibility: 'internal',
      aliases: [],
    });
    await cardTags.addCanonicalTagAlias('tag-1', 'draw');
    await cardTags.removeCanonicalTagAlias('tag-1', 'draw');
    await cardTags.mergeCanonicalTag('tag-1', 'tag-2');
    await cardTags.listCanonicalProposals({ status: 'pending', pageSize: 10, pageNumber: 1 });
    await cardTags.createCanonicalProposal({
      proposed_key: 'ramp',
      label: 'Ramp',
      definition: 'Adds mana.',
      family: 'effect',
      visibility: 'public',
    });
    await cardTags.approveCanonicalProposal('proposal-1');
    await cardTags.rejectCanonicalProposal('proposal-1', 'Duplicate');
    await cardTags.mergeCanonicalProposal('proposal-1', 'tag-2');
    await cardTags.getCanonicalCardTagAssignments(7);
    await cardTags.upsertCanonicalCardTagAssignment(7, 'tag-1', {
      intensity: 'strong',
      confidence: 'high',
      evidence: 'Oracle text says draw a card.',
    });
    await cardTags.deleteCanonicalCardTagAssignment(7, 'tag-1');
    await cardTags.listCanonicalCardTagAudit({
      targetId: 'target-1',
      pageSize: 5,
      pageNumber: 1,
    });
    await cards.getCardTags(7);

    const listTags = new URL(requests[0].url);
    expect(listTags.pathname).toBe('/api/admin/card-tags/tags');
    expect(listTags.searchParams.get('q')).toBe('draw');
    expect(listTags.searchParams.get('family')).toBe('effect');
    expect(listTags.searchParams.get('visibility')).toBe('public');
    expect(listTags.searchParams.get('status')).toBe('active');
    expect(listTags.searchParams.get('pagesize')).toBe('15');
    expect(listTags.searchParams.get('pagenumber')).toBe('2');

    expect(new URL(requests[1].url).pathname).toBe('/api/admin/card-tags/tags');
    expect(requests[1].method).toBe('POST');
    expect(await requests[1].json()).toEqual({
      tag_key: 'draw-card',
      label: 'Draw card',
      definition: 'Draws cards.',
      family: 'effect',
      visibility: 'public',
      aliases: ['draw'],
    });

    expect(new URL(requests[2].url).pathname).toBe('/api/admin/card-tags/tags/tag-1');
    expect(requests[2].method).toBe('GET');
    expect(requests[3].method).toBe('PUT');
    expect(await requests[3].json()).toMatchObject({ visibility: 'internal', aliases: [] });

    expect(new URL(requests[4].url).pathname).toBe('/api/admin/card-tags/tags/tag-1/aliases');
    expect(requests[4].method).toBe('POST');
    expect(await requests[4].json()).toEqual({ alias_key: 'draw' });
    expect(new URL(requests[5].url).pathname).toBe(
      '/api/admin/card-tags/tags/tag-1/aliases/draw',
    );
    expect(requests[5].method).toBe('DELETE');

    expect(new URL(requests[6].url).pathname).toBe('/api/admin/card-tags/tags/tag-1/merge');
    expect(requests[6].method).toBe('POST');
    expect(await requests[6].json()).toEqual({ target_tag_id: 'tag-2' });

    const proposals = new URL(requests[7].url);
    expect(proposals.pathname).toBe('/api/admin/card-tags/proposals');
    expect(proposals.searchParams.get('status')).toBe('pending');
    expect(proposals.searchParams.get('pagesize')).toBe('10');
    expect(proposals.searchParams.get('pagenumber')).toBe('1');
    expect(requests[8].method).toBe('POST');
    expect(new URL(requests[8].url).pathname).toBe('/api/admin/card-tags/proposals');

    expect(new URL(requests[9].url).pathname).toBe(
      '/api/admin/card-tags/proposals/proposal-1/approve',
    );
    expect(requests[9].method).toBe('POST');
    expect(new URL(requests[10].url).pathname).toBe(
      '/api/admin/card-tags/proposals/proposal-1/reject',
    );
    expect(await requests[10].json()).toEqual({ review_note: 'Duplicate' });
    expect(new URL(requests[11].url).pathname).toBe(
      '/api/admin/card-tags/proposals/proposal-1/merge',
    );
    expect(await requests[11].json()).toEqual({ target_tag_id: 'tag-2' });

    expect(new URL(requests[12].url).pathname).toBe('/api/admin/card-tags/cards/7');
    expect(new URL(requests[13].url).pathname).toBe(
      '/api/admin/card-tags/cards/7/assignments/tag-1',
    );
    expect(requests[13].method).toBe('PUT');
    expect(await requests[13].json()).toEqual({
      intensity: 'strong',
      confidence: 'high',
      evidence: 'Oracle text says draw a card.',
    });
    expect(requests[14].method).toBe('DELETE');
    expect(new URL(requests[14].url).pathname).toBe(
      '/api/admin/card-tags/cards/7/assignments/tag-1',
    );

    const audit = new URL(requests[15].url);
    expect(audit.pathname).toBe('/api/admin/card-tags/audit');
    expect(audit.searchParams.get('target_id')).toBe('target-1');
    expect(audit.searchParams.get('pagesize')).toBe('5');
    expect(audit.searchParams.get('pagenumber')).toBe('1');

    expect(new URL(requests[16].url).pathname).toBe('/api/cards/7/tags');
    expect(requests[16].method).toBe('GET');
  });

  it('maps tagging recommendation review and vocabulary gap endpoints', async () => {
    const { requests } = capture();
    const { cardTags } = await loadApi();

    await cardTags.listTaggingRecommendations({
      status: 'pending',
      confidence: 'low',
      tagId: 'tag-1',
      oracleId: 'oracle-1',
      runId: 'run-1',
      pageSize: 10,
      pageNumber: 2,
    });
    await cardTags.getTaggingRecommendation('rec-1');
    await cardTags.approveTaggingRecommendation('rec-1');
    await cardTags.rejectTaggingRecommendation('rec-1', 'Needs evidence');
    await cardTags.rejectTaggingRecommendation('rec-1');
    await cardTags.listTaggingVocabularyGaps({
      runId: 'run-1',
      oracleId: 'oracle-1',
      pageSize: 5,
      pageNumber: 1,
    });

    const list = new URL(requests[0].url);
    expect(list.pathname).toBe('/api/admin/card-tags/recommendations');
    expect(list.searchParams.get('status')).toBe('pending');
    expect(list.searchParams.get('confidence')).toBe('low');
    expect(list.searchParams.get('tag_id')).toBe('tag-1');
    expect(list.searchParams.get('oracle_id')).toBe('oracle-1');
    expect(list.searchParams.get('run_id')).toBe('run-1');
    expect(list.searchParams.get('pagesize')).toBe('10');
    expect(list.searchParams.get('pagenumber')).toBe('2');

    expect(new URL(requests[1].url).pathname).toBe(
      '/api/admin/card-tags/recommendations/rec-1',
    );
    expect(requests[1].method).toBe('GET');
    expect(new URL(requests[2].url).pathname).toBe(
      '/api/admin/card-tags/recommendations/rec-1/approve',
    );
    expect(requests[2].method).toBe('POST');
    expect(new URL(requests[3].url).pathname).toBe(
      '/api/admin/card-tags/recommendations/rec-1/reject',
    );
    expect(requests[3].method).toBe('POST');
    expect(await requests[3].json()).toEqual({ review_note: 'Needs evidence' });
    expect(new URL(requests[4].url).pathname).toBe(
      '/api/admin/card-tags/recommendations/rec-1/reject',
    );
    expect(requests[4].method).toBe('POST');
    expect(await requests[4].text()).toBe('');

    const gaps = new URL(requests[5].url);
    expect(gaps.pathname).toBe('/api/admin/card-tags/vocabulary-gaps');
    expect(gaps.searchParams.get('run_id')).toBe('run-1');
    expect(gaps.searchParams.get('oracle_id')).toBe('oracle-1');
    expect(gaps.searchParams.get('pagesize')).toBe('5');
    expect(gaps.searchParams.get('pagenumber')).toBe('1');
  });

  it('maps the auth endpoints and bodies', async () => {
    const { requests } = capture();
    const { auth } = await loadApi();

    await auth.loginRequest({ username: 'demo', password: 'secret' });
    await auth.fetchCurrentUser();
    await auth.updateProfileRequest(5, {
      name: 'Demo',
      username: 'demo',
      email: 'demo@example.com',
      country: 'ES',
    });
    await auth.verifyEmailRequest('token-1');

    expect(new URL(requests[0].url).pathname).toBe('/api/auth/login');
    expect(await requests[0].json()).toEqual({ username: 'demo', password: 'secret' });
    expect(new URL(requests[1].url).pathname).toBe('/api/auth/me');
    expect(new URL(requests[2].url).pathname).toBe('/api/users/5');
    expect(requests[2].method).toBe('PUT');
    expect(new URL(requests[3].url).pathname).toBe('/api/auth/verify-email');
    expect(await requests[3].json()).toEqual({ verification_token: 'token-1' });
  });
});
