# MTG Deckbuilder — Frontend

React 19 + TypeScript + Vite 6 + React Router 7 + TanStack Query, typed against the
Spring Boot API contract.

## Scripts

```powershell
npm install
npm run codegen     # ../src/main/resources/api/openapi.yml -> src/api/schema.d.ts
npm run dev         # http://localhost:3000, proxies /api-proxy -> http://localhost:8080
npm run typecheck
npm run test        # Vitest: session/refresh, errors, i18n parity and pure utilities
npm run test:watch
npm run build
```

Run `npm run codegen` after any change to `src/main/resources/api/openapi.yml`.
`src/api/schema.d.ts` is generated; never edit it by hand.

Tests run in jsdom without Testing Library, Playwright or a real network. They cover
session refresh single-flight, the session hint, error normalisation, ES/EN key parity,
formatting, mana symbols, image URLs, the debounce hook and page flows rendered with
`createRoot` (decks, reviews, import/export and collection).

## API access

- Dev requests go through the Vite proxy (`/api-proxy`). In production the API is
  expected on the same origin; override with `VITE_API_BASE_URL` (see `.env.example`).
  The API scopes the refresh cookie to `Path=/auth`, so the dev proxy rewrites that
  path to `/api-proxy/auth`; a production base URL must keep the API at the root.
- Routes are root-level (`/cards`, `/decks`, …), not `/api/v1`.
- `src/api/client.ts` attaches the Bearer access token, sends `credentials: 'include'`
  and retries a `401` once after a single-flight refresh. `navigator.locks` serialises
  refreshes across tabs when available.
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
  pages/        route views (landing, explore, card, decks, reviews, collection, auth)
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
