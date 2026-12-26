# MTG Deckbuilder — Frontend

React 19 + TypeScript + Vite 6 + React Router 7 + TanStack Query, typed against the
Spring Boot API contract.

## Scripts

```powershell
npm install
npm run codegen     # ../src/main/resources/api/openapi.yml -> src/api/schema.d.ts
npm run dev         # http://localhost:3000, proxies /api-proxy -> http://localhost:8080
npm run typecheck
npm run test        # Vitest: pages, auth/account, session/refresh, errors, i18n parity and utilities
npm run test:coverage # Vitest v8 coverage report + thresholds (76/70/67/79)
npm run test:watch
npm run build
```

The real-stack Playwright smoke is documented in [`../e2e/README.md`](../e2e/README.md).

Run `npm run codegen` after any change to `src/main/resources/api/openapi.yml`.
`src/api/schema.d.ts` is generated; never edit it by hand.

Unit and page tests run in jsdom without Testing Library or a real network. They cover
session refresh single-flight and StrictMode remounts, app shell/error boundary/lazy
routes, error normalisation, ES/EN key parity, formatting, mana symbols, image URLs,
the debounce hook, card detail, auth/account flows and deck pages (header/list,
editing, import/export, commander, review, canonical card-tag admin and the public card
tag block). Prefer role/text or `data-testid` selectors and condition-based waits; do not
assert page-title blocks or CSS classes.

## API access

- Dev requests go through the Vite proxy (`/api-proxy`). Production defaults to the
  same-origin `/api` reverse-proxy prefix (override with `VITE_API_BASE_URL`, see
  `.env.example`), keeping SPA routes like `/decks` separate from the API. The API
  scopes the refresh cookie to `Path=/auth`, so each proxy rewrites that path (to
  `/api-proxy/auth` in dev and `/api/auth` in the production example).
- Routes are root-level (`/cards`, `/decks`, …), not `/api/v1`.
- `src/api/client.ts` attaches the Bearer access token, sends `credentials: 'include'`
  and retries a `401` once after a single-flight refresh. `navigator.locks` serialises
  refreshes across tabs when available; without it a timestamped `localStorage` lease
  plus `BroadcastChannel` avoids replaying the single-use refresh cookie.
- Production expects `frontend/dist` and the API on the same HTTPS origin behind a
  reverse proxy. Adapt `infra/frontend-nginx.conf.example` for SPA fallback and the
  CSP/HSTS/X-Content-Type-Options/Referrer-Policy headers; see
  `docs/PRODUCTION_READINESS.md`.
- The access JWT lives in memory only. The refresh token is an **HttpOnly cookie**
  (`mtg_refresh_token`, `Path=/auth`, `SameSite=Strict`, `Secure` in prod) set by the
  API; JavaScript never sees it. `localStorage` only holds the non-sensitive
  `mtg.session` hint used to avoid a refresh request for anonymous visitors.
- Backend failures are normalised to `ApiError`; branch on `error.code` and translate
  it with `useErrorMessage()`. Never render `message` or a deck issue `message`
  directly.

## Structure

```
src/
  api/          schema.d.ts, client, auth, session store, ApiError
  components/   AppShell, LanguageSwitcher, ThemeSwitcher, ManaCost, StatusBadge, Pagination
  i18n/         i18next setup, es/en resources, Intl formatters
  pages/        route views (landing, explore, card, decks, reviews, card-tags, collection, auth)
  session/      SessionProvider (bootstrap, sign in, sign out)
  styles/       tokens.css (theme tokens) + global.css (base layout)
```

`/_design` (dev only) renders the design-system preview.

## Colour and accessibility

- Semantic colour is never the only signal: every state pairs a colour with an icon,
  a border style and text (red-green colourblind safe).
  - positive/legal: cyan `#38BDF8` + `✓`
  - warning/draft: yellow `#FACC15` + `◆` + dashed border
  - error/illegal: crimson `#FB7185` + `⊘` + 3px left bar
- Mana symbols always keep their letter and accessible name; the full 84-symbol
  Scryfall set lives in `public/symbols`, and unknown tokens fall back to a text pip.
- All UI strings live in `src/i18n/locales`; `Intl` handles numbers and dates.
