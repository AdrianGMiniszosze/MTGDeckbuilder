# AGENTS.md

Spring Boot REST API for Magic: The Gathering deck building. One Maven module, Java 21, Spring Boot 3.5.6. This file is verified against `pom.xml`, CI, and source; parts of `README.md` and `docs/*.md` are stale.

## Read this first

- Package root is `src/main/java/com/deckbuilder/mtgdeckbuilder` (all lowercase); main class `MtgdeckbuilderApplication`. The README's dual `Mtgdeckbuilder` / `mtgdeckbuilder` package tree is outdated — do not create a capitalized package.
- Layers: `contract` (controllers, DTO mappers) → `application` (services + business rules) → `infrastructure` (JPA entities, repositories, entity mappers) → `model` (domain). Both mapper layers are intentional: `contract/mapper` maps domain ↔ generated DTO, `infrastructure/mapper` maps domain ↔ entity.
- Keep business logic in `application`/`model`, persistence in `infrastructure`, controllers thin.
- `AGENT_QUICKSTART.md` and `TECHNICAL_AGENT_CONTEXT.md` are short Spanish pointers to this file; use the wrapper commands here. `docs/SCHEMA_DESIGN.md` is historical and points to the Flyway migrations and `docs/DECK_VALIDATION_MODEL.md`. `docs/DB_MIGRATION_STRATEGY.md` and `docs/ARCHITECTURE_DECISIONS.md` are still relevant for schema decisions.
- `docs/DECISION_LOG.md` records product and scope decisions with their reasons and when to revisit them; check it before re-opening a settled choice. `docs/DATA_IMPORT.md` covers how card data is loaded. `docs/IMPLEMENTATION_PLAN.md` is the post-MVP order for frontend, i18n, import/export, rules and subscriptions.
- When asked to prepare a prompt, plan or brief for another session, follow `docs/PROMPT_TEMPLATE.md` and deliver it inline unless the user asks for a file. Do not invent another structure or paste implementation code; the receiving session owns the implementation.

## Naming and paths

- Every directory segment of a tracked path is lowercase and matches the declared `package`. CI fails on any uppercase directory segment; `src/main/java/com/deckbuilder/mtgdeckbuilder` is the only valid form.
- Case-only renames are invisible to Windows (`core.ignorecase=true`). Rename through a temporary name (`git mv A _tmp` then `git mv _tmp a`), or re-stage from disk with `git rm -r --cached` + `git add` when the worktree already has the right casing.
- Java: `PascalCase` types, `camelCase` methods/fields, `SCREAMING_SNAKE_CASE` constants. No capitalized package segments, no second package tree.
- SQL: `snake_case`; tables plural (`cards`, `decks`), join tables `a_b` (`card_deck`, `card_tag`), foreign keys `<entity>_id` (`card_id`, `format_id`, `scryfall_id`).
- API names come from `openapi.yml`, including its deliberate `pagesize`/`pagenumber` vs `pageSize`/`pageNumber` split. DTO fields keep the generated snake_case names.
- The generator emits bare `@RequestParam` without a name, so Spring binds the Java parameter name (e.g. `cmcMin`), not the spec name (`cmc_min`). Always annotate controller overrides with `@RequestParam(name = "<spec name>")`; renaming the Java parameter is not enough and a silent filter drop is worse than a compile error.

## Commands (PowerShell, repo root)

Use the wrapper; a global Maven install is not required.

```powershell
# OpenAPI codegen must run before compiling code that uses generated *Api/*DTO classes
.\mvnw.cmd generate-sources
.\mvnw.cmd compile
.\mvnw.cmd clean package -DskipTests

# Unit tests (no Docker)
.\mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false

# One unit test
.\mvnw.cmd test -Dtest=CardServiceImplTest -DfailIfNoTests=false

# Docker-backed tests (Docker Desktop must be running)
.\mvnw.cmd test -Dtest=FlywayMigrationSmokeIntegrationTest -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true
.\mvnw.cmd test "-Dtest=*IntegrationTest,!FlywayMigrationSmokeIntegrationTest,CardLegalityRepositoryTest,CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true
```

On macOS/Linux substitute `./mvnw`. There is no lint, formatter, or typecheck plugin; verification is codegen + compile + the relevant tests.

On Windows the OpenAPI plugin (6.3.1) can fail right after `clean` with
`File System error trying to create necessary folder api` because `target/` does not exist
yet. Create it (`New-Item -ItemType Directory target`) or run `clean` and the codegen/test
invocation separately.

Coverage is JaCoCo (`pom.xml`): agent on every `test` run, HTML report at
`target/site/jacoco/index.html`, and `jacoco:check` enforcing a bundle floor (99 % lines,
97 % branches) on `verify` or when invoked explicitly. The floors were recalibrated on
2026-12-08 after pruning tautological tests (measured 99.28 % lines / 97.18 % branches; D-067).
They stay a ratchet: raise them when coverage improves, not to chase 100 % with tests that only
call their own mocks. Generated OpenAPI classes, MapStruct `*Impl` and
Lombok-generated methods are excluded (`lombok.config` adds `@lombok.Generated`).

## API contract and generated code

- `src/main/resources/api/openapi.yml` is the source of truth. It generates interfaces (`CardsApi`, `DecksApi`, …) and `*DTO` models into `target/generated-sources/apigenerator`. Controllers implement those generated interfaces, so changing the spec changes controller method signatures/parameter names.
- Never edit `target/` or generated classes. After changing `openapi.yml`, run `generate-sources` and recompile; use `clean` if generated output looks stale.
- The spec's `servers: /api/v1` is **not applied** by the generator or config. Actual routes are root-level (`/cards`, `/decks`, …), despite the README's `/api/v1` examples.
- Pagination is deliberately inconsistent: `/sets` uses `pageSize`/`pageNumber`; every other endpoint uses `pagesize`/`pagenumber`. Both default to 20 items per page and page 0. Match each endpoint's spec. Generated DTO fields can be snake_case (e.g. `page_size`, `card_name`); use the generated names. `GET /sets` returns `SetListResponse` (`sets`, `total_count`, `page_info`) and accepts `q` for a literal, case-insensitive substring on set name or code; `%` and `_` are escaped, and the order is `released_at DESC NULLS LAST`, `name ASC`, `id ASC`.
- Cards and sets are **read-only** over HTTP. `POST/PUT/DELETE` for `/cards` and `/sets` and the global `/card_tag` resource are gone (D-039); card tags live at `/cards/{id}/tags` with `CardTagRequest` on create and `CardTagUpdate` on update. Do not reintroduce a write route for imported data — the importer owns it.
- `GET /decks` accepts optional `user_id`, `format` and `status` (`draft`|`published`) filters (D-042); filters are not authorization. Authentication is stateless: 15-minute HS256 access JWT in the JSON body plus a 7-day opaque refresh token stored only as SHA-256 and rotated on use; replay revokes that user's sessions (D-046). The refresh travels only in the `mtg_refresh_token` HttpOnly cookie (`Secure` in prod, `SameSite=Strict`, `Path=/auth`, `Max-Age` from the refresh TTL) and never in JSON (D-056). CORS uses explicit origins with credentials enabled; `/auth/refresh` and `/auth/logout` read only the cookie. Web profiles require `JWT_SECRET` of at least 32 bytes. `/auth/register` is public and always creates active `USER`; `/users` creation is admin-only (D-047). Self-service credentials go through `POST /auth/password` and `POST /auth/email`, both requiring the current password; `POST /auth/email/confirm` is public because the single-use token is the proof. `/auth/password` and email-change confirmation revoke every refresh session and clear the cookie; the current access token survives at most its 15-minute lifetime (D-058).
- Public reads include `/cards/**`, `/sets/**`, `/formats/**`, `/tags/**`, `/decks` and `/decks/{id}`. Only published non-private decks are public; drafts/private decks are owner/admin only. Deck writes are owner/admin; hidden foreign decks return 404, public foreign writes return 403 (D-048). Reference-data writes and user listing/deletion require admin; profile and user-deck reads are self/admin.
- `/collection` is the caller's private inventory and always requires a bearer token; the owner comes from the JWT `uid`, never from a query parameter, and even an admin cannot read someone else's collection (D-057). Identity is `user_id + card_id + finish + condition + language`; `POST /collection` merges quantity and answers `201`/`200`, `PUT /collection/{id}` only changes `quantity`, and foreign/missing rows return `404 COLLECTION_ENTRY_NOT_FOUND`. Filters are `search`, `set` (set code, case-insensitive), `rarity`, `finish`, `condition`, `language`, `sort` (`name|set|rarity|quantity|updated_at`) and `direction` (`asc|desc`). The per-row cap is 9999 (`COLLECTION_QUANTITY_LIMIT`), invalid payloads/filters return `INVALID_COLLECTION_DATA`, and every `/collection` response sets `Cache-Control: no-store`. Card/set summaries are batch-loaded, never one query per row.
- Deck library (D-064, D-065): `POST /decks/{id}/duplicate` creates a private draft copy owned by the caller, copies cards/commanders and sets `parent_deck_id`; the source needs read access. `/folders` is a private two-level tree (`deck_folders` + `decks.folder_id`); `PUT /decks/{id}/folder` moves a deck and `null` returns it to the root. Deleting a non-empty folder returns `409 FOLDER_NOT_EMPTY` and never deletes decks. `GET /decks`/`/decks/summaries` expose `folder_id`, `cover_card_id` and `cover_art_crop_url`; `Card`/`CardDeck` expose `art_crop_url`. The cover is derived and stored (newest non-land main card by `card_deck.added_at`, else first main card); `PUT /decks/{id}/cover` sets a manual cover from a card in the deck or `null` to restore the derived one (D-071). `PUT /decks/{id}` preserves `added_at` per `(card_id, section, finish)`.
- Deck card finishes (D-070): `POST /decks/{id}/cards` and `DELETE /decks/{id}/cards/{card_id}` accept `finish` (`nonfoil|foil|etched`, default `nonfoil`). `card_deck` row identity is `(deck_id, card_id, section, finish)`, `CardDeck.finish` is returned, and copy limits aggregate all finishes by `oracle_id`.
- First admin bootstrap is opt-in via `BOOTSTRAP_ADMIN_ENABLED=true` and `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD`; disabled by default and only creates an admin if none exists (D-049). Disable it after provisioning.
- Auth abuse limits (D-050) are PostgreSQL-backed, shared across replicas, keyed by HMAC of endpoint + socket peer IP; do not trust `X-Forwarded-For` without a trusted-proxy allowlist. Defaults: login 20/5m, register 10/h, refresh/logout 60/5m; verification/reset endpoints have separate hourly limits, and credential changes default to password change 10/h, email change 5/h and email confirmation 20/h. `429` includes `Retry-After`; unavailable limiter storage fails closed with `503`. Actuator `metrics` requires `ADMIN`; metric tags must stay low-cardinality.
- New registrations remain unverified until a single-use email token is consumed; login and refresh reject unverified accounts. Existing users are grandfathered as verified by `V9`; admin-created users and bootstrap admin are verified. Self-service email changes are a double opt-in (`V11`): `POST /auth/email` stores `users.pending_email` and issues an `EMAIL_CHANGE` token whose `account_action_tokens.context` is the new address; the current verified address stays active until `POST /auth/email/confirm` consumes it. The token is sent to the new address and the old one receives a notice. A direct admin change through `PUT /users/{id}` applies immediately, clears verification, invalidates outstanding action tokens and asks the new address to verify. Password change and email-change confirmation are single-use, BCrypt the replacement password, revoke every refresh session and clear the cookie (D-058). Password reset tokens are single-use, BCrypt the replacement password and revoke every refresh session (D-051). Resend/reset requests are generic `202`, including unknown addresses. Raw action tokens appear only in SMTP email, never API responses, logs or database. Use generic SMTP via `spring.mail.*`; delivery failures are swallowed to avoid account enumeration and counted with purpose-only metrics.
- `application-prod.properties` activates fail-fast production checks: remote PostgreSQL, JWT secret, HTTPS frontend/CORS, TLS SMTP, enabled rate limits and Flyway fresh install (`baseline-on-migrate=false`). Docker image defaults to `prod` and runs non-root; Compose overrides to `dev` with Mailpit. Compose is not a production deployment. Read `docs/PRODUCTION_READINESS.md` before release; proxy, secrets, SMTP, backups and CI/CodeQL still need environment-specific sign-off.
- `Format` exposes the real rules (`min_deck_size`, `max_deck_size`, `max_sideboard_size`, `max_copies`, `singleton`, `requires_commander`, `tracks_legality`, `description`); `deck_size` is a read-only derived summary (D-041). On `POST`, omitted rules take the entity defaults; on `PUT`, omitted rules keep the stored value.
- `ContractConformanceTest` scans the generated `*Api` interfaces and the `@RestController`s and fails when an operation has no explicit override (otherwise the generated `default` answers 501) or an API has no controller (D-040).
- `include_obsolete=true` is the escape hatch on `/cards` and `/cards/search`; obsolete cards (`cards.is_obsolete`) stay hidden otherwise. `/cards/random` excludes them with no override.
- `GET /cards/search` accepts `colors_match=exact|within` (default `exact`). `exact` keeps the same color identity; `within` requires the stored identity to be a subset of `colors` (colorless always matches). `colors` empty or absent ignores the filter; an unknown `colors_match` returns `400 INVALID_PARAMETER`. `unique` still deduplicates before counting and paginating.
- `GET /cards/search` treats `text_contains` as comma-separated AND terms (case-insensitive substrings). Spaces inside a term form a phrase (`draw a card`); empty terms are ignored; at most 10 distinct terms (more returns `400 INVALID_PARAMETER`); `%`, `_` and `\` are literal. The same parser and escaping apply to the Criteria and `unique` native queries; `keywords` remains exact AND.

## Database and schema

- PostgreSQL + pgvector. Local Compose DB is `localhost:5433/mtg_db`; app defaults to port 8080. `DB_PASSWORD` is required unless using the `dev` profile (default `changeme`).
- Flyway is the only schema source. `V1__baseline_schema.sql` creates the full schema and `V2__seed_formats.sql` seeds Standard, Commander, Modern, Legacy, Vintage and Pauper. Docker no longer mounts bootstrap scripts.
- New schema changes: add a focused `V*__*.sql` in `src/main/resources/db/migration/`. Migrations are immutable once applied; fix forward with a new migration. The V1 consolidation is the one-time exception that replaced the old bootstrap plus `V2`–`V5`. `V14__deck_folders.sql` adds the private folder tree and `decks.folder_id`; `V15__deck_cover_and_card_order.sql` adds `cards.art_crop_url`, `decks.cover_card_id` and `card_deck.added_at` (with a one-time art-crop backfill and cover backfill); `V16` adds the card-name trigram index, `V17` the case-insensitive user identities and `V18__deck_card_finish.sql` the `card_deck.finish` column, finish check and four-column row identity.
- Use `scryfall_id` as the unique printing identity; `oracle_id` is non-unique and indexed. Never use card name for dedupe/upsert. Prices live on `cards`.
- `CREATE EXTENSION vector` runs in `V1`, but `cards.embedding`, the similarity index and `find_similar_cards` are deliberately deferred to a later migration (`V3` is the deck validation model, `V4` the commander role, `V5` importer support, `V6` ruling staging) until the embedding model and dimension are chosen. No Java semantic-search endpoint exists yet.
- Deck format rules live in Java (`DeckValidationService`, `CompanionRules`, `CommanderRules`); the database only enforces data shape (FKs, `UNIQUE`, `CHECK` on quantity/section). The old `check_card_quantity` trigger was removed in `V3` (ADR-007, D-002): keep policy out of SQL. Draft decks may be incomplete or illegal; `decks.status` is `draft` until a Java publish check passes. Copy limits come from `cards.copies_limit` (`NULL` = format, `0` = no limit, `N` = exact cap) and are counted by `oracle_id`, across main + sideboard, ignoring `maybeboard`; all `card_deck.finish` rows of a card add to the same copy count. A commander is a `card_deck` row in `main` marked in `deck_commander` (`commander_card_ids`, max 2); it counts inside the deck and is identified by card id, not finish. Change both the validator and `docs/DECK_VALIDATION_MODEL.md`, and add coverage for every rule.
- The entities are aligned with the Flyway schema: the app starts with `ddl-auto=validate` against a freshly migrated database. `SchemaValidationIntegrationTest` keeps it that way, so any entity change that does not match a migration fails CI instead of runtime.
- `DeckEntity.cards` uses `orphanRemoval`; update a deck through `DeckEntityMapper.updateEntity` on the managed entity. Merging a fresh `DeckEntity` whose `cards` list is empty deletes every `card_deck` row even when the payload omits `deck_contents` (D-022).
- Valid deck sections/types: `main`, `sideboard`, `maybeboard`.
- Runtime Hibernate is `ddl-auto=none`; entities must match Flyway-managed tables. The committed local-config template is `application.properties.example` — `src/main/resources/application.properties` is gitignored, so edit the example or profile files instead.
- `users.hashed_password` stores a BCrypt hash, never the raw value. `PasswordHasher` hashes on create and on an update that provides a password; omit it to keep the stored one. Password length is at least 8 characters and at most 72 UTF-8 bytes (BCrypt); invalid lengths are rejected with `400 INVALID_USER_DATA`. Self-service password changes must send `current_password` and get `400 INVALID_CURRENT_PASSWORD` when it does not match. `PUT /users/{id}` keeps accepting `hashed_password` only for administrators; a self update that tries to change the password or email is rejected with `400 INVALID_USER_DATA` and must use the `/auth/*` endpoints.

## Testing quirks

- Repositories/integration tests use Testcontainers image `pgvector/pgvector:pg16`, initialized by `src/test/resources/testcontainers-init.sql`. Extend `PostgresIntegrationTest` for `@SpringBootTest` or `PostgresDataJpaTest` for `@DataJpaTest`; do not add H2.
- The `testcontainers` profile sets Hibernate `ddl-auto=create-drop` and disables Flyway, so `SchemaValidationIntegrationTest` is the drift gate: it applies the migrations to an empty database and boots the context with `ddl-auto=validate`. Use it (or a real local database) after touching entities. `FlywayMigrationSmokeIntegrationTest` starts an empty database, applies migrations `V1`-`V18` and asserts the canonical schema, seed rules, import support, ruling staging, refresh-token, rate-limit, account-action-token, collection, email-change, deck-folder/cover and card-deck finish storage, and that `card_deck` enforces shape while the format-rule trigger is gone. It no longer uses the removed bootstrap scripts.
- Naming drives CI suites: plain `*Test` runs in the no-Docker job; `*IntegrationTest` plus `CardLegalityRepositoryTest` and `CardInDeckRepositoryExtendedTest` need Docker. If you add another Testcontainers test not ending in `IntegrationTest`, update the filter lists in `README.md` and `.github/workflows/ci.yml`.
- `DeckServiceH2IntegrationTest` is a legacy name — it runs on PostgreSQL/Testcontainers. Ignore the H2 references in `application-test.properties`; H2 is not a dependency and no test uses the `test` profile.
- **Known issue — Docker Desktop 29.x + Testcontainers 1.21.x (mitigated):** `docker-java` 3.4.2 defaults to Docker API `1.32`, but Docker 29 rejects API versions below `1.40` with `400 Bad Request`, so Testcontainers fails with `Could not find a valid Docker environment` even though `docker info` works. CI detects the daemon version (`docker version --format '{{.Server.APIVersion}}'`) and passes `-Dapi.version=$DOCKER_API_VERSION` to Maven, so no version is hardcoded. Locally, pass the same property explicitly (for example `-Dapi.version=1.56`). Permanent fix: upgrade Testcontainers/docker-java to a version that negotiates the daemon API (latest on Maven Central at time of writing is Testcontainers `2.0.5`; verify before adopting).

## Git, PRs, CI

- Mandatory guardrails are in `.github/copilot-instructions.md`: never `git push`, open/edit/merge/close a PR, or use admin overrides without explicit approval in the current session. Default to local edits, tests, and commits; ask a direct yes/no confirmation before publishing, e.g. "I am ready to push. Proceed? (yes/no)".
- On PowerShell, write multi-line PR bodies to a file and use `gh pr create --body-file` / `gh pr edit --body-file`; do not embed literal `\n` in `--body`.
- `ci.yml` runs on PRs to `master`/`develop` and pushes to `master`: generate-sources → compile → unit tests → Flyway smoke test → integration tests. `build-check.yml` verifies the JAR packages. No Docker-free full-suite equivalent exists.

## Local-only files

`Summary and improvement.txt`, `plan-*.prompt.md`, `knowledge/`, `docs/scryfall_api_completa.md`, and the Scryfall `*.jsonl` files are gitignored local notes/artifacts. Do not treat them as canonical repo state.
