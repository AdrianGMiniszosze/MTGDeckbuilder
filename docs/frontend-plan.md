# Frontend Implementation Plan

**Goal:** Terminar la aplicación web partiendo de `docs/mockups/frontend-v1.html`, sin romper lo ya construido y conectando cada pantalla al contrato real del backend.

**Source material:**

- Mock: `docs/mockups/frontend-v1.html` + `docs/mockups/cards-data.js`.
- Product decisions and current status: `frontend/PLAN.md`.
- Backend contract: `src/main/resources/api/openapi.yml`.
- Deck library decisions: `AGENTS.md` (D-064/D-065).
- Existing frontend: `frontend/` (React 19, TypeScript, Vite, React Router, TanStack Query, i18next).

**Status:** Plan only. No production code has been written for this plan yet.

---

## 1. Mock audit

### Screens present in the mock

| Mock view | What it contains | Current frontend |
|---|---|---|
| `#landing` | Header, hero search, advanced search, random card, recent sets, card fan | Implemented |
| `#explore` | Header search, filter drawer, active filter pills, results count, grid/list toggle, sort menu, card grid | Placeholder |
| `#decks` | Search, filters, folders, deck grid with cover/status/warnings, new deck/folder dialogs, move dialog, preview | Placeholder |
| `#editor` | Name, add-card search, preview/save, visibility/publish, main/side/maybe tabs, list/mosaic, row quantity/menu, drag, diagnosis, mana curve, preview dialog | Placeholder |
| Card detail | Modal dialog with tabs, printings and legalities | Already implemented as page `/cards/:id` (D-060) |
| `#mobile` | PWA phone mockups and bottom navigation | Deferred |

### Mock elements that must not be copied literally

- **Card detail dialog:** superseded by `/cards/:id` (D-060). Do not reintroduce `?card=` or a modal.
- **Share links:** `share_url` exists in the contract but there is no endpoint to generate them. Defer.
- **Manual cover selection:** the backend derives and stores the cover; do not add a picker.
- **“72 %” score:** there is no formula. Use real validation counts; no invented percentage.
- **“124 cartas”, “hace 12 s”, “3 avisos”:** use real API values or omit.
- **Fake card names/sets:** use real catalogue data.
- **Folders beyond two levels:** the library is a two-level tree; do not invent deeper nesting.
- **Mock mobile navigation:** out of scope until the web app is closed.
- **`<details>` filter drawer:** use an accessible controlled disclosure, as already decided in `frontend/PLAN.md`.
- **Card names and rules text:** canonical English (D-059). UI labels remain ES/EN.

### Real backend constraints that affect the mock

| Need | Contract | Gap |
|---|---|---|
| Explore search | `GET /cards/search` with `unique=true` | Ready; use canonical English type/name values |
| Explore sets | `GET /sets` (max 100/page) | 845 sets; load pages on demand and cache |
| Explore formats | `GET /formats` | Ready |
| Deck list | `GET /decks/summaries` | Ready; includes `folder_id`, `cover_card_id`, `cover_art_crop_url`; still no validation fields |
| Deck create/rename/delete | `POST /decks`, `PUT /decks/{id}`, `DELETE /decks/{id}` | Ready |
| Duplicate deck | `POST /decks/{id}/duplicate` | Ready; server copies cards and commanders |
| Folders | `GET/POST /folders`, `PUT/DELETE /folders/{id}` | Ready; private two-level tree; delete returns `409 FOLDER_NOT_EMPTY` |
| Move deck | `PUT /decks/{id}/folder` | Ready; `folder_id: null` moves to root |
| Deck cover | `cover_art_crop_url` in `DeckSummary`/`Deck` | Derived server-side; no manual picker |
| Card art crop | `art_crop_url` in `Card`/`CardDeck` | Ready; use for deck row/mosaic art if useful |
| Editor metadata | `PUT /decks/{id}` without `deck_contents` | Ready; preserves `card_deck.added_at` |
| Add/remove cards | `POST` / `DELETE /decks/{id}/cards` | Remove-last-copy currently 500; fix before editor |
| Move between sections | No atomic endpoint | Client remove + add with rollback |
| Absolute quantity | Only delta add/remove | Client computes delta; race risk |
| Multi-tab safety | No ETag/version | Dirty guard + warning only |
| Publish | `POST /decks/{id}/publish` | Returns 409 + issues; ready |
| Validation | `GET /decks/{id}/validation` | Ready |
| Collection | `/collection` | Ready; no mock, later |

**Blocking backend bug found:** deleting the last copy of a card returns `500 ObjectDeletedException`. It must be fixed before the editor quantity controls are considered done.

---

## 2. Chosen approach

**Evolve the existing SPA from the mock.** The existing app already has the shell, authentication, landing, card page, account and design tokens. Rebuilding from the static mock would throw away working API integration and accessibility decisions.

**URL first for list/search screens.** Explore and deck filters live in the URL, so Back/refresh/share reproduce the view. TanStack Query owns server state; React state owns only transient UI (drawer open, menus, dialogs, unsaved draft).

**Shared primitives, page-specific composition.** Add small shared components (dialog, menu, chip, segmented control, empty/error/skeleton) and compose them in each page. Do not copy the mock’s 200 KB of global CSS into the app.

**Web first.** Mobile-specific navigation and touch adaptations are deferred. Responsive rules stay as a baseline, but no mobile phase in this plan.

### Alternatives considered

1. Rebuild from `frontend-v1.html` as a fresh app — rejected: loses working auth/card/account work.
2. Keep all filters in local state — rejected: breaks refresh, sharing and Back.
3. One huge page component per screen — rejected: the editor especially needs focused row/section/dialog components.

---

## 3. Architecture

### Routes

| Route | Page |
|---|---|
| `/explore` | `ExplorePage` |
| `/decks` | `DecksPage` |
| `/decks/:id` | `DeckEditorPage` |
| `/cards/:id` | Existing `CardPage` |
| `/collection` | Later; not in this plan |

`App.tsx` replaces the current placeholders for explore and decks.

### URL contracts

**Explore** (`/explore`):

- `name`, `type`, `rarity`, `colors`, `cmc_min`, `cmc_max`, `set_id`, `format_id`, `text_contains`
- `sort` (`name|cmc|rarity|type|set|power|toughness`), `order` (`asc|desc`)
- `page` (0-based, matching `Pagination`), `size` (20|40|60), `view` (`grid|list`)

Map URL names to backend `pagesize`, `pagenumber`, `sort_by`, `sort_order`. Do not send UI language; card data is English.

**Decks** (`/decks`):

- `q` (client-side name filter), `status` (`all|draft|published`), `folder` (`root` or folder id)
- `warnings` later; only if backend adds validation summaries

**Editor** (`/decks/:id`):

- `section` (`main|sideboard|maybeboard`), `view` (`list|mosaic`), `sort` (`type|cost|name`)
- Unsaved drafts stay local; the URL only reflects the active section/view.

### State ownership

| State | Owner |
|---|---|
| Search/filter/sort/page/view | URL + `useSearchParams` |
| Server data/caching | TanStack Query |
| Filter drawer open, menus, dialogs | Local component state |
| Editor metadata draft | Local state + dirty flag |
| Editor card mutations | Optimistic mutation + rollback |
| Session/user | Existing `SessionProvider` |

### Query keys

```text
['cards', 'search', params]
['cards', 'random', params]
['sets', 'all']
['formats']
['folders']
['decks', 'summaries', userId, status]
['deck', deckId]
['deck', deckId, 'validation']
['collection', params]        // later
```

### Component map

**Explore**

- `ExplorePage`
- `ExploreToolbar`
- `FilterDisclosure` (controlled drawer)
- `ColorIdentityChips`
- `FilterPills`
- `ResultsMeta`
- `ViewToggle`
- `SortMenu`
- `CardGrid` / `CardTile`
- `Pagination` (existing)
- `ExploreSkeleton`, `ExploreEmpty`, `ExploreError`

**Decks**

- `DecksPage`
- `DecksToolbar`
- `FolderTree` / `FolderSection`
- `FolderDialog` (create/rename), `DeleteFolderDialog`
- `DeckCard` (cover art crop, status, format, counts, menu)
- `DeckStatusBadge`
- `NewDeckDialog`
- `RenameDeckDialog`, `DeleteDeckDialog`, `MoveDeckDialog`
- `DecksEmpty`

**Editor**

- `DeckEditorPage`
- `DeckEditorHeader` (back, name, preview, save, visibility, publish)
- `DeckMeta` (status, size, format, updated)
- `DeckTabs`
- `DeckViewbar`
- `DeckSection`
- `DeckRow` (thumbnail, name/type, mana, quantity, menu)
- `QuantityStepper`
- `DeckRowMenu`
- `AddCardSearch`
- `CommanderPicker`
- `DeckDiagnosis`
- `ManaCurve`
- `DeckPreviewDialog`
- `UnsavedChangesGuard`

**Shared**

- `Dialog` (native `<dialog>`, focus return)
- `Menu` (keyboard + outside click)
- `SegmentedControl`
- `FilterChip`
- `EmptyState`, `ErrorState`, `Skeleton`
- Existing `ManaCost`, `CardArtwork`, `StatusBadge`, `Pagination`

### Data mapping rules

- `unique=true` for explore; one result per `oracle_id`.
- Card names/rules are English; labels translate.
- Type filter sends canonical English (`Creature`, `Instant`, …) but displays Spanish labels.
- Color identity is exact; show “Identidad exacta” help.
- Deck covers come from `cover_art_crop_url`; fall back to a format glyph when null.
- Folders are a flat API response rendered as a two-level tree by `buildDeckLibrary`; a deck with an unknown folder stays at the root.
- Duplicate through `POST /decks/{id}/duplicate`; the server copies cards and commanders.
- Move through `PUT /decks/{id}/folder`; `null` means root. Do not fake folders client-side.
- Do not show warnings/filters based on validation until summaries provide it.
- Deck size uses section counts from the summary; editor uses real `deck_contents`.

---

## 4. Plan

### Task 1: Frontend test harness — done

**Files:**
- Modify: `frontend/package.json`
- Create: `frontend/vitest.config.ts`
- Create: `frontend/src/test/setup.ts`
- Create: `frontend/src/api/client.test.ts`, `errors.test.ts`, `tokenStore.test.ts`
- Create: `frontend/src/i18n/i18nParity.test.ts`, `format.test.ts`
- Create: `frontend/src/mana/symbols.test.ts`
- Create: `frontend/src/utils/images.test.ts`, `deckLibrary.test.ts`
- Create: `frontend/src/hooks/useDebouncedValue.test.tsx`

**Interfaces:**
- `npm run test` runs the logic suite once; `npm run test:watch` watches.
- No Testing Library, no browser, no real network.

- [x] Add Vitest and jsdom as dev dependencies.
- [x] Configure jsdom and the setup file.
- [x] Add tests for session/refresh, errors, i18n parity, format, symbols, images, debounce and deck library.
- [x] Run `npm run test`; 44 tests pass.
- [x] Run `npm run typecheck`; expect success.

### Task 2: API layer and contract mapping

**Files:**
- Modify: `frontend/src/api/cards.ts`
- Modify: `frontend/src/api/decks.ts`
- Create: `frontend/src/api/formats.ts`
- Create: `frontend/src/api/decks.test.ts` (or mapping tests)
- Regenerate: `frontend/src/api/schema.d.ts` via `npm run codegen`

**Interfaces:**
- `SearchCardsOptions` includes all explore filters, `sortBy`, `sortOrder`, `unique`, `pageSize`, `pageNumber`.
- `searchCards` returns `CardSearchResponse`.
- `listAllSets(): Promise<CardSet[]>` loads pages of 100 and caches by query key.
- `listFormats(): Promise<Format[]>`.
- `listDeckSummaries(params)`, `createDeck(body)`, `updateDeckMetadata(id, body)`, `deleteDeck(id)`.
- `getDeck(id)`, `getDeckValidation(id)`, `publishDeck(id)`, `unpublishDeck(id)`.
- `addCardToDeck`, `removeCardFromDeck`.

- [ ] Write tests for URL-to-query mapping (size default, page mapping, sort names).
- [ ] Extend the API functions and types.
- [ ] Remove the old “group printings in the client” comment/behaviour; explore uses `unique=true`.
- [ ] Run `npm run codegen`, `npm run typecheck`, `npm run test`.

### Task 3: Shared UI primitives

**Files:**
- Create: `frontend/src/components/Dialog.tsx` + CSS module
- Create: `frontend/src/components/Menu.tsx` + CSS module
- Create: `frontend/src/components/SegmentedControl.tsx` + CSS module
- Create: `frontend/src/components/FilterChip.tsx` + CSS module
- Create: `frontend/src/components/EmptyState.tsx`, `ErrorState.tsx`, `Skeleton.tsx`
- Modify: `frontend/src/styles/global.css` only for tokens if needed

- [ ] Write tests for dialog focus return, Escape close and menu keyboard navigation.
- [ ] Implement primitives with existing tokens and 44 px controls.
- [ ] Run tests and typecheck.

### Task 4: Explore URL state and query

**Files:**
- Create: `frontend/src/utils/exploreParams.ts`
- Create: `frontend/src/utils/exploreParams.test.ts`
- Create: `frontend/src/hooks/useExploreQuery.ts`
- Create: `frontend/src/pages/ExplorePage.tsx`
- Create: `frontend/src/pages/ExplorePage.module.css`
- Modify: `frontend/src/App.tsx`

**Interfaces:**
- `parseExploreParams(searchParams): ExploreFilters`
- `toExploreSearchParams(filters): URLSearchParams`
- `useExploreQuery(filters)` returns a TanStack query with `unique=true`.

- [ ] Test parsing: defaults, invalid values, page/size, color order, empty filters.
- [ ] Implement the page shell with header search, active pills and results region.
- [ ] On mount with no URL filters, show the default list (name sort).
- [ ] Run tests and typecheck.

### Task 5: Explore results, grid/list and pagination

**Files:**
- Create: `frontend/src/components/explore/CardGrid.tsx` + CSS
- Create: `frontend/src/components/explore/CardTile.tsx` + CSS
- Create: `frontend/src/components/explore/ResultsMeta.tsx`
- Create: `frontend/src/components/explore/ViewToggle.tsx`
- Create: `frontend/src/components/explore/SortMenu.tsx`
- Modify: `frontend/src/pages/ExplorePage.tsx`
- Reuse: `CardArtwork`, `ManaCost`, `Pagination`

- [ ] Test empty, error, loading skeleton and card link rendering.
- [ ] Render card image, name, mana, rarity, set code and P/T.
- [ ] Wire sort and page changes to URL.
- [ ] Keep previous results visible while the next query loads.
- [ ] Run tests and typecheck.

### Task 6: Explore filters and scroll restoration

**Files:**
- Create: `frontend/src/components/explore/FilterDisclosure.tsx` + CSS
- Create: `frontend/src/components/explore/FilterPills.tsx`
- Create: `frontend/src/components/explore/ColorIdentityChips.tsx`
- Modify: `frontend/src/pages/ExplorePage.tsx`
- Modify: `frontend/src/utils/exploreParams.ts`

- [ ] Test opening/closing, Escape, focus return and filter count.
- [ ] Test type options send English values while labels are Spanish.
- [ ] Test color exactness copy and clear-all.
- [ ] Save scroll position before navigating to `/cards/:id`; restore on return.
- [ ] Run tests and typecheck.

### Task 7: Decks page shell and summaries

**Files:**
- Create: `frontend/src/pages/DecksPage.tsx` + CSS
- Create: `frontend/src/components/decks/DeckCard.tsx` + CSS
- Create: `frontend/src/components/decks/DecksToolbar.tsx`
- Create: `frontend/src/components/decks/NewDeckDialog.tsx`
- Create: `frontend/src/utils/deckLibrary.ts`
- Create: `frontend/src/utils/deckLibrary.test.ts`
- Modify: `frontend/src/App.tsx`
- Modify: `frontend/src/api/decks.ts`

- [ ] Test `buildDeckLibrary`: two levels, sorting, unknown folder, root decks.
- [ ] Test `resolveDeckCover`: trimmed cover and null fallback.
- [ ] Load summaries and folders; render the two-level folder tree and root decks.
- [ ] Render name, format, status, counts and updated date; cover from `cover_art_crop_url`, glyph fallback.
- [ ] Implement “Nuevo mazo” with name, format and private default.
- [ ] Run tests and typecheck.

### Task 8: Deck list actions, folders and filters

**Files:**
- Create: `frontend/src/components/decks/DeckActionsMenu.tsx`
- Create: `frontend/src/components/decks/RenameDeckDialog.tsx`
- Create: `frontend/src/components/decks/DeleteDeckDialog.tsx`
- Create: `frontend/src/components/decks/FolderDialog.tsx`
- Create: `frontend/src/components/decks/DeleteFolderDialog.tsx`
- Create: `frontend/src/components/decks/MoveDeckDialog.tsx`
- Modify: `frontend/src/pages/DecksPage.tsx`
- Modify: `frontend/src/api/decks.ts`

- [ ] Test rename, delete confirmation includes the deck name, duplicate and filters.
- [ ] Duplicate via `POST /decks/{id}/duplicate` with optional `deck_name`; navigate/open the copy.
- [ ] Create/rename folders with `parent_id`; render only two levels.
- [ ] Move a deck with `PUT /decks/{id}/folder`; `null` returns it to the root.
- [ ] Delete a folder; handle `409 FOLDER_NOT_EMPTY` without deleting decks.
- [ ] Filter by status, name and `folder` client-side over the loaded summaries.
- [ ] Show “Con avisos” only if/when the summary contract provides validation.
- [ ] Run tests and typecheck.

### Task 9: Editor shell, metadata and dirty guard

**Files:**
- Create: `frontend/src/pages/DeckEditorPage.tsx` + CSS
- Create: `frontend/src/components/editor/DeckEditorHeader.tsx`
- Create: `frontend/src/components/editor/DeckMeta.tsx`
- Create: `frontend/src/components/editor/UnsavedChangesGuard.tsx`
- Modify: `frontend/src/App.tsx`
- Modify: `frontend/src/api/decks.ts`

- [ ] Test loads deck, 404, error and read-only/foreign deck.
- [ ] Test name dirty state, save, revert on error and `beforeunload`.
- [ ] Implement back link, name input, save, visibility and publish controls.
- [ ] `PUT` metadata without `deck_contents`.
- [ ] Run tests and typecheck.

### Task 10: Editor rows, sections, quantities and commander

**Files:**
- Create: `frontend/src/components/editor/DeckTabs.tsx`
- Create: `frontend/src/components/editor/DeckSection.tsx`
- Create: `frontend/src/components/editor/DeckRow.tsx` + CSS
- Create: `frontend/src/components/editor/QuantityStepper.tsx`
- Create: `frontend/src/components/editor/DeckRowMenu.tsx`
- Create: `frontend/src/components/editor/AddCardSearch.tsx`
- Create: `frontend/src/components/editor/CommanderPicker.tsx`

- [ ] Test quantity increment/decrement and optimistic rollback.
- [ ] Test section tabs, row menu, keyboard-only move and remove.
- [ ] Add card search with debounce, existing copies and copy-limit feedback.
- [ ] Use `art_crop_url` for row/mosaic thumbnails when available; keep `CardArtwork` for full card art.
- [ ] Add commander selection up to two; send `commander_card_ids: []` to clear.
- [ ] Do not send `added_at`; the backend preserves it per `(card_id, section)`.
- [ ] Warn before editing a published deck (it returns to draft).
- [ ] Run tests and typecheck.

### Task 11: Editor diagnosis, publish and preview

**Files:**
- Create: `frontend/src/components/editor/DeckDiagnosis.tsx`
- Create: `frontend/src/components/editor/ManaCurve.tsx`
- Create: `frontend/src/components/editor/DeckPreviewDialog.tsx`
- Modify: `frontend/src/pages/DeckEditorPage.tsx`

- [ ] Test validation counts, error/warning rendering and publish 409 issues.
- [ ] Compute composition and mana curve from real `deck_contents`.
- [ ] Show no invented percentage.
- [ ] Implement read-only preview using the same card rows.
- [ ] Run tests and typecheck.

### Task 12: Cross-cutting polish and verification

**Files:**
- Modify: i18n locale files, page CSS modules, shared components.
- Update: `frontend/PLAN.md` status only after verification.

- [ ] Check ES/EN copy, no hardcoded strings.
- [ ] Keyboard-only pass on explore, decks, editor.
- [ ] Reduced motion and focus-visible checks.
- [ ] Manual browser pass: explore → card → back scroll; deck list actions; editor publish with issues.
- [ ] Run `npm run typecheck`, `npm run build`, `npm run test`.

---

## 5. Risks and mitigations

1. **Fake mock data gives false confidence.**
   - Mitigation: every screen uses real API values; no hardcoded counts, scores or times.
2. **Deck list warnings are not backed yet.**
   - Mitigation: show real cover/folder/counts; omit the warnings filter until summaries expose validation.
3. **Folder tree has only two levels and delete can fail.**
   - Mitigation: render two levels, handle `409 FOLDER_NOT_EMPTY` and never delete decks with a folder.
4. **Share links are still not backed.**
   - Mitigation: hide the action; do not fake a URL.
5. **Removing the last card currently returns 500.**
   - Mitigation: backend fix is a precondition for editor acceptance.
6. **Move/quantity are non-atomic.**
   - Mitigation: optimistic UI with rollback; declare the limitation; add atomic backend endpoints later.
7. **Two tabs overwrite each other.**
   - Mitigation: dirty guard now; ETag/version later.
8. **Explore duplicate printings.**
   - Mitigation: send `unique=true`; never dedupe client pages.
9. **845 sets make the set filter heavy.**
   - Mitigation: load all sets on demand, cache, and filter client-side; backend `q` later if needed.
10. **Scope creep into mobile.**
   - Mitigation: mobile remains out of scope; only keep responsive baseline.

---

## 6. Open decisions for approval

1. **Deck list warnings:** show no warning filter until `/decks/summaries` exposes validation fields?
2. **Share links:** keep hidden until an endpoint exists? Recommendation: yes.
3. **Editor blocking fixes:** fix the remove-last-copy 500 before editor; atomic move/absolute quantity can be a second backend slice.
4. **Test stack:** Vitest logic suite already added; do we need Testing Library later for pages? Recommendation: only when the pages exist.

## 7. Definition of Done

- `/explore`, `/decks` and `/decks/:id` are real pages, not placeholders.
- Explore uses real filters, URL state, unique cards, pagination and restored scroll.
- Deck list uses summaries, real cover art, folders, create/rename/delete/duplicate and real counts.
- Folder tree is two levels; move and delete handle the backend errors.
- Editor uses real deck data, validation and publish; no fake score.
- Mock-only features are either backed by the API or explicitly hidden.
- Typecheck, build and frontend tests pass.
- `frontend/PLAN.md` status is updated after browser verification.
