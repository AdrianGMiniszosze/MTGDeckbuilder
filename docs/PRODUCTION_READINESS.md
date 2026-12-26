# Production readiness

Phase 13 prepares deployable defaults and startup checks. It does **not** mean a
production deployment is approved: no hosting platform, public domain, SMTP
provider, backup target, or recovery objective has been selected.

The verified build baseline is Java 21, Spring Boot 4.2.1 / Spring Framework 7.1,
Jackson 3, and Testcontainers 2.0.5 for PostgreSQL-backed verification.

## Production profile

The image defaults to `SPRING_PROFILES_ACTIVE=prod`. The local
`infra/docker-compose.yml` explicitly overrides this to `dev` and includes
Mailpit; it is a development stack, not a production deployment manifest.

The `prod` profile fails startup unless these are configured:

| Variable | Requirement |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Remote PostgreSQL with pgvector; not loopback; `sslmode=require`, `verify-ca` or `verify-full` |
| `JWT_SECRET` | Unique secret, at least 32 UTF-8 bytes |
| `MAIL_HOST`, `MAIL_FROM` | Real SMTP host and provider-verified sender |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Required when SMTP AUTH is enabled |
| `AUTH_EMAIL_OUTBOX_ENCRYPTION_KEY` | Separate secret of at least 32 UTF-8 bytes for queued action tokens |
| `MAIL_SMTP_CONNECTION_TIMEOUT_MS`, `MAIL_SMTP_READ_TIMEOUT_MS`, `MAIL_SMTP_WRITE_TIMEOUT_MS` | Positive SMTP timeouts; default 5000 ms each |
| `MAIL_STARTTLS`, `MAIL_SSL` | Exactly one secure transport enabled; implicit TLS requires `MAIL_STARTTLS=false` |
| `APP_PUBLIC_URL` | HTTPS origin for account-action links |
| `CORS_ALLOWED_ORIGINS` | Exact HTTPS browser origins; must include `APP_PUBLIC_URL`'s origin and use its host with the `SameSite=Strict` refresh cookie |

`BOOTSTRAP_ADMIN_ENABLED` defaults to false. If enabled for initial provisioning,
the production validator logs a warning; use a secret-manager value, create the
first admin, then disable it and restart.
`application-prod.properties` disables Flyway auto-baselining; provision a clean
schema with `V1`–`V32`. Do not set `baseline-on-migrate=true` to make a failed
migration appear successful.

## Migration rollout notes

`docs/migration-preflight.sql` is a read-only checklist with the queries below.
Run it against a restored production backup (or read-only snapshot) before
applying Flyway and again after it finishes. On a clean install there is no
`flyway_schema_history` yet; skip step 1.

1. **Extensions (`V1` / `V16`).** Confirm `pg_trgm` is available and the
   migration role can create it, or pre-install it as DBA. The query in step 2
   shows `installed_version`; if it is null, create the extension before
   Flyway (or confirm the role is allowed to). Managed PostgreSQL providers may
   require allowlisting `pg_trgm`. Do the same for `vector` if the target
   database does not have it.
2. **Trigram index (`V16`).** If `idx_cards_name_trgm` already exists, check
   `pg_index.indisvalid`; an invalid index from a failed concurrent build must
   be dropped and recreated before V16 treats it as present. On a populated
    `cards` table with no index, either run V16 in a maintenance window or
    pre-install `pg_trgm` and run, outside a transaction:
    `CREATE INDEX CONCURRENTLY idx_cards_name_trgm ON cards USING gin (lower(card_name) gin_trgm_ops)`.
    V16 then sees the valid index and skips creation.
3. **Search indexes (`V31`).** On populated databases, check that
   `idx_cards_text_trgm` and `idx_decks_name_trgm` do not already exist in an invalid
   state. To avoid blocking writes during the migration, the DBA may build either index
   ahead of time, outside a transaction:
   `CREATE INDEX CONCURRENTLY idx_cards_text_trgm ON cards USING gin (lower(card_text) gin_trgm_ops)`
   and
   `CREATE INDEX CONCURRENTLY idx_decks_name_trgm ON decks USING gin (lower(deck_name) gin_trgm_ops)`.
   V31 uses `IF NOT EXISTS`; verify `pg_index.indisvalid` before relying on a prebuilt
   index, and drop/recreate any invalid index before applying V31.
4. **Quantity cap (`V22`).** Step 5 must return `over_limit = 0` and
   `null_quantity = 0`. Any `card_deck` rows above `9999` or null are listed for
   manual resolution with a business decision; do not truncate them silently.
   The migration adds `CHECK (quantity <= 9999)` and fails if such rows remain.
5. **Legacy email normalization (`V23`).** Step 7 counts `users.pending_email`
   and `EMAIL_CHANGE` token contexts that differ from `lower(btrim(...))`.
   V23 normalizes them; blank values are not removed by the migration, so
   review the listed blank rows and resolve them before or after the rollout.
   There is no unique constraint on `pending_email`, so normalization does not
   fail on duplicates.
6. **Single label and tagging pipeline (`V28` / `V29`).** V28 renames
   `label_en` to `label` and drops `label_es` on `canonical_card_tags` and
   `canonical_card_tag_proposals` (preserving English values). V29 creates
   `tagging_vocabulary_snapshots`, `tagging_runs`, `tagging_run_items`,
   `tag_recommendations` and `tagging_vocabulary_gaps`, and replaces the audit
   target check with `ck_canonical_card_tag_audit_target_type`. V28 preserves
   existing English values and V29 only adds objects; verify the columns,
   tables, checks and indexes after rollout with steps 8–10.
7. **Color identity compaction (`V30`).** V30 rebuilds/compacts
   `cards.color_identity` and adds `chk_cards_color_identity_compact` (null or
   only `W`/`U`/`B`/`R`/`G`). Step 11 must report zero invalid values.
8. **Auth email outbox (`V32`).** V32 creates `auth_email_outbox` with its
   message type/purpose and payload checks plus due/expiry indexes. Confirm the
   table, constraints and indexes after rollout (steps 8–12), and configure the
   outbox worker and `AUTH_EMAIL_OUTBOX_ENCRYPTION_KEY` from the variables table.
9. **Verification.** After Flyway completes, confirm step 1 ends at `V32` with
   `success = true`, step 4 reports `indisvalid = true`, step 8 lists all
   expected constraints (including the V21/V22, V29, V30 and V32 checks), and
   the V22/V23 checks return zero unnormalized/over-limit rows, both V31 indexes
   are valid, step 9 lists all fifteen V26/V27/V29/V32 tables and shows `label`
   present with `label_es`/`label_en` absent, step 10 lists every V29/V31/V32
   index as valid, step 11 returns zero invalid color identities, and step 12
   returns zero invalid outbox payload rows. Then run the restore-rehearsal
   tests described in [Database backups and rollout](#database-backups-and-rollout).

Migration history remains forward-only. Never edit an applied `V*` file and
never set `baseline-on-migrate=true` to hide a failed migration.

The production configuration validator also rejects loopback databases, missing
or disabled PostgreSQL `sslmode`, Mailpit or loopback SMTP, plaintext or
conflicting SMTP transports, insecure share-link URLs, cross-site CORS origins,
wildcard/non-HTTPS CORS, disabled shared rate limits, and auto-baselining.

## Database runtime limits and timestamps

- JPA Open Session in View is disabled, so controllers/services must load data
  before response serialization; PostgreSQL `TIMESTAMPTZ` values mapped to
  `LocalDateTime` use Hibernate's `hibernate.jdbc.time_zone=UTC`.
- The production JVM runs in UTC (`-Duser.timezone=UTC`); the container image
  starts with that setting. Keep application and database timestamps in UTC.
- PostgreSQL connections start with `statement_timeout=30000` (30 seconds) and
  `lock_timeout=5000` (5 seconds). Hikari leak detection logs connections held
  longer than 60000 ms. Tune these limits with measured production workloads;
  do not disable them to mask slow queries or leaked connections.

## Network and browser security

- Terminate TLS at the ingress/load balancer and redirect HTTP to HTTPS there.
- `server.forward-headers-strategy=none`: forwarded headers are not trusted by
  the application. Ingress must strip client-supplied forwarding headers.
- Application rate limits use the TCP peer address, plus HMAC identity buckets
  for login and email resend/reset. Logout is deliberately exempt so a limiter
  cannot prevent cookie clearing or refresh-token revocation. Behind a proxy,
  callers may share one peer; configure edge limits for auth and expensive API
  routes. Strip client-supplied forwarding headers and never trust
  `X-Forwarded-For` without an approved trusted-proxy allowlist.
- CORS accepts only the explicit HTTPS origins in `CORS_ALLOWED_ORIGINS`; no
  wildcard. Credentials are enabled because the browser must send the refresh
  cookie, so every origin must be trusted.
- The refresh token is an HttpOnly cookie named `mtg_refresh_token` with
  `Secure`, `SameSite=Strict` and `Path=/auth`. HTTPS is mandatory: without it the
  browser rejects the cookie. The proxy must preserve the public origin so CORS
  and cookie scoping stay correct.
- Verify in a real browser DevTools that the cookie shows `HttpOnly`, `Secure` and
  `SameSite=Strict`, that login/refresh responses include `Cache-Control: no-store`,
  and that logout clears it. If `SameSite=None` or a cross-site frontend is ever
  required, add double-submit CSRF protection first.
- `GET /actuator/health` and readiness/liveness status are public, with details
  hidden. Other actuator endpoints, including metrics and Prometheus, require
  `ADMIN`; expose/scrape them only on a trusted network. `SecurityIntegrationTest`
  covers anonymous health/probe reads and denies anonymous metrics access.
- The container uses a JRE and non-root `app` user. Do not publish Mailpit or use
  the development Compose stack in production.
- **Frontend same-origin delivery:** `infra/Dockerfile` builds the API only. Serve
  the `frontend/dist` static build on the same HTTPS origin behind the chosen
  reverse proxy, with production `VITE_API_BASE_URL` left empty (default `/api`) or set
  explicitly to `/api`. The proxy must strip that `/api/` prefix before forwarding to
  the root-level backend routes, rewrite `Set-Cookie: mtg_refresh_token; Path=/auth` to
  `Path=/api/auth` (as `infra/frontend-nginx.conf.example` does with
  `proxy_cookie_path`), and send every other GET route to `/index.html` for React
  Router. Keeping the API under `/api` prevents collisions with SPA routes such as
  `/decks` and `/cards/:id`, and keeps the refresh cookie HttpOnly/Secure/SameSite=Strict
  on the same origin without cross-site CORS or `SameSite=None`. The static/proxy layer
  must send `Content-Security-Policy`, `Strict-Transport-Security` (on HTTPS only),
  `X-Content-Type-Options: nosniff` and `Referrer-Policy`; the example uses a strict
  `script-src 'self'` policy with the theme bootstrap in `theme-init.js`. If an operator
  chooses a separate API origin instead, HTTPS, explicit CORS credentials and CSP
  `connect-src`/`img-src` must be reviewed together. Because forwarded headers are
  deliberately ignored by the backend, the example also defines per-client edge
  rate-limit zones for `/api/auth/` and the remaining `/api/` routes so users do not
  all share the proxy's peer bucket. The example is adaptable and does not select a
  hosting provider.

## Secrets and email

- Store database, JWT, SMTP and bootstrap values in the deployment secret manager,
  not in `.env`, image layers, CI logs or command-line arguments.
- Generate a JWT secret with at least 32 bytes of entropy, for example
  `openssl rand -base64 48`. Rotate it deliberately: rotating invalidates all
  outstanding access JWTs.
- Keep `AUTH_EMAIL_OUTBOX_ENCRYPTION_KEY` separate from `JWT_SECRET`; generate
  it with `openssl rand -hex 32`. It encrypts retryable action tokens in the
  database. Keep it stable while queued messages exist; drain pending deliveries
  before rotation because old rows cannot be decrypted with a new key.
- Use an SMTP provider with TLS and an authenticated, verified sender. The app
  does not bundle a production mail provider. Configure SPF, DKIM and DMARC for
  the sender domain and verify delivery to the real provider before launch.
- Authentication messages are committed to PostgreSQL with their action-token
  rows, then sent by a scheduled worker. Delivery is at-least-once: the worker
  leases rows across replicas and retries transient failures with exponential
  backoff (30 seconds to 6 hours, eight attempts by default). Expired or
  exhausted token payloads are scrubbed; monitor the failure counter and the
  outbox's oldest pending/dead rows during rollout. Configure an alert when
  `auth.email.delivery.failure` increases over a five-minute window; keep tags
  limited to `purpose`.
- Email action delivery failures are counted by `auth.email.delivery.failure`
  with purpose-only tags; metrics and logs contain no email address or token.
  Resend/reset requests remain generic `202`, even when SMTP is unavailable or
  the HMAC identity cooldown suppresses delivery.

## Database backups and rollout

- Enable encrypted automated backups and point-in-time recovery according to the
  chosen RPO/RTO. Compose's `postgres_data` volume is **not** a backup.
- Store backups off-host with retention and access controls.
- Before launch, restore a recent backup into an isolated PostgreSQL/pgvector
  database and run the migration/schema validation tests against it.
- Deploy schema changes forward-only. `FlywayMigrationSmokeIntegrationTest`
  verifies clean installation; `SchemaValidationIntegrationTest` checks JPA
  mappings against migrations.
- Roll out one instance first so Flyway completes, then add replicas. Rate-limit
  buckets and account-action tokens are shared in PostgreSQL.

## Readiness checklist

This checklist separates controls implemented/tested in the repository from
environment choices and operational work. Repository checks do **not** approve a
production release.

### Repository controls (automated or source-verified)

- Production startup rejects missing or literal loopback database/SMTP hosts,
  insecure frontend/CORS and cookie settings, insecure SMTP, nonpositive SMTP
  timeouts, disabled rate limiting, and Flyway auto-baselining. Unit coverage:
  `ProductionConfigurationValidatorTest`.
- `/actuator/health` and readiness/liveness are public without details; all other
  `/actuator/**` endpoints are admin-only. Integration coverage:
  `SecurityIntegrationTest`.
- Rate limiting keys on the TCP peer address and HMACs of normalized identity
  values; no raw identity or forwarding header is stored. Login identity limits
  return `429`; resend/reset identity limits suppress delivery but keep `202`.
  Cost limits cover card reads/search, deck lists/summaries, validation, text
  import, collection reads/writes and existing URL import routes. Logout is
  excluded. Keep `server.forward-headers-strategy=none`; this repository does
  not establish a trusted-proxy allowlist.
- CI runs compilation, unit/integration suites, the Flyway clean-install smoke
  test and schema checks. The production preflight SQL remains an operator-run
  checklist; check the current PR/branch run for CI results.
- `infra/Dockerfile` uses a JRE and non-root `app` user. The release image build
  is a manual verification command below, not a deployment approval.

### Environment decisions and operations (still pending)

- [ ] Choose hosting/region, DNS, TLS termination and trusted ingress.
- [ ] Supply production DB, JWT, SMTP, frontend URL, and exact CORS origins.
- [ ] Provision an admin; disable bootstrap afterward.
- [ ] Choose backup retention/RPO/RTO and complete a restore rehearsal.
- [ ] Restrict actuator/Prometheus scraping to trusted monitoring.
- [ ] Configure edge rate limiting for auth and expensive API routes while the app
      uses the TCP peer behind a proxy; strip client forwarding headers and do not
      trust `X-Forwarded-For` without a separately approved trusted-proxy design.
- [ ] Confirm GitHub CI and CodeQL pass; configure master protection to require
      review and checks rather than bypass.
- [ ] Smoke-test register → verify → login → refresh → reset → login in staging,
      including the `mtg_refresh_token` cookie attributes and logout clearing it.

Local verification before release:

```powershell
.\mvnw.cmd clean verify "-Dapi.version=1.56" "-DforkCount=1" "-DreuseForks=true"
docker build -f infra/Dockerfile -t mtgdeckbuilder:release .
```

**Current gate:** no hosting, region, domain, SMTP provider, backup target, or
RPO/RTO is selected. Even green automated checks would leave production
sign-off pending on the environment and operations above.
