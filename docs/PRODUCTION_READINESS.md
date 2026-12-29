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
schema with `V1`–`V35`. Do not set `baseline-on-migrate=true` to make a failed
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
   tables, checks and indexes after rollout with steps 9–11.
7. **Color identity compaction (`V30`).** V30 rebuilds/compacts
   `cards.color_identity` and adds `chk_cards_color_identity_compact` (null or
   only `W`/`U`/`B`/`R`/`G`). Step 12 must report zero invalid values.
8. **Canonical tag vocabulary (`V35`), key convention (`V33`) and run checkpoints (`V34`).**
   V33 normalizes hyphenated keys in canonical tags, tag keys, proposals and
   vocabulary gaps to lowercase underscore slugs and aborts if normalization
   collides in the canonical tag/key registries. A read-only `beforeEachMigrate`
   Flyway callback validates cross-table key ownership before V33 and V35 run:
   normalized `canonical_card_tags.tag_key` values may not collide with another
   tag's `canonical_card_tag_keys.alias_key`, and each of the 15 approved keys
   must have no existing registry row pointing to another tag, under an alias,
   or under a different primary key. It aborts before either migration applies
   partial changes; V33/V35 files remain immutable. Step 8 counts hyphenated and
   invalid keys, lists same-table collisions and joins cross-table normalized
   collisions; resolve them before rollout. V34 adds `tagging_runs.error_code`,
   `checkpoint_oracle_id` and `checkpoint_card_id` with its completion and
   checkpoint checks (legacy failed runs receive `LEGACY_FAILURE`). Step 14
   verifies the new columns and that no hyphenated key remains. V35 seeds the
   15 approved playbook tags and their primary keys with idempotent inserts;
   it aborts if an existing seeded key differs in family, label, definition,
   status or visibility, and creates no aliases, assignments, proposals,
   snapshots or gaps. Step 8b lists existing rows and expected-empty registry
   conflicts for those keys; step 15 reports per key whether the tag is
   active/public, has its matching primary key and has a conflicting key after
   rollout (expected 15 healthy rows and zero conflicts).
9. **Auth email outbox (`V32`).** V32 creates `auth_email_outbox` with its
   message type/purpose and payload checks plus due/expiry indexes. Confirm the
   table, constraints and indexes after rollout (steps 9–13), and configure the
   outbox worker and `AUTH_EMAIL_OUTBOX_ENCRYPTION_KEY` from the variables table.
   The scheduled worker renews the leases of the remaining claimed rows before each
   delivery so a sequential batch can outlast the nominal lease without another
   replica reclaiming rows still in flight; keep `lease-duration` above the worst
   single SMTP attempt (connect, read and write timeouts; default 15 seconds against
   the default 2-minute lease). It counts each real attempt once, records a failure
   metric when expired leases exhaust attempts, isolates state-update failures,
   sends with backoff capped per retry at 6 hours (30 seconds initial, doubling; the
   default eight attempts span about 64 minutes and a final ~32-minute interval),
   purges `DEAD` rows older than 7 days, and uses a two-thread scheduler pool so
   SMTP timeouts do not block cleanup tasks.
10. **Verification.** After Flyway completes, confirm step 1 ends at `V35` with
    `success = true`, step 4 reports `indisvalid = true`, step 9 lists all
    expected constraints (including the V21/V22, V29, V30, V32, V33 and V34
    checks), and the V22/V23 checks return zero unnormalized/over-limit rows,
    both V31 indexes are valid, step 10 lists all fifteen V26/V27/V29/V32
    tables and shows `label` present with `label_es`/`label_en` absent, step 11
    lists every V29/V31/V32 index as valid, step 12 returns zero invalid color
    identities, step 13 returns zero invalid outbox payload rows, step 14
    returns zero remaining hyphenated keys plus the V34 columns, and step 15
    returns 15 rows with `tag_exists`/`active_public`/`has_matching_primary_key`
    true, `conflicting_key` false and `alias_keys_on_tag` zero (re-run step 8
    for zero same-table and cross-table collisions and step 8b for zero registry
    conflicts). Then run the restore-rehearsal tests described in
    [Database backups and rollout](#database-backups-and-rollout).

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
  `Secure`, `SameSite=Strict` and `Path=/auth` as emitted by the backend. HTTPS is
  mandatory: without it the browser rejects the cookie. The proxy must preserve the
  public origin so CORS and cookie scoping stay correct.
- Cookie `Path` depends on how the API is published:
  - **Same-origin `/api` proxy (documented frontend delivery below):** rewrite
    `Path=/auth` to `Path=/api/auth` (as `infra/frontend-nginx.conf.example` does
    with `proxy_cookie_path`); browsers must receive `Path=/api/auth`.
  - **API exposed at the root:** keep the backend path; browsers must receive
    `Path=/auth`.
- Verify in a real browser DevTools that the cookie shows `HttpOnly`, `Secure`,
  `SameSite=Strict` and the `Path` for the chosen deployment (`/api/auth` behind the
  `/api` proxy, `/auth` for a root API), that login/refresh responses include
  `Cache-Control: no-store`, and that logout clears it. If `SameSite=None` or a
  cross-site frontend is ever required, add double-submit CSRF protection first.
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
  leases rows across replicas, renews remaining batch leases before each delivery
  so slow batches are not reclaimed in flight, counts each attempt once and
  isolates a missing-row state update from the rest of the batch. It retries
  transient failures with exponential backoff (30 seconds initial, doubling, capped
  at 6 hours per retry; with the default eight attempts the last interval is ~32
  minutes and the total retry window is ~64 minutes). Expired or exhausted token
  payloads are scrubbed and `DEAD` rows older than 7 days are purged on a schedule;
  exhausted crashed leases also increment the failure counter. The scheduler uses
  a two-thread pool so SMTP timeouts do not block other jobs. Monitor the failure
  counter and the outbox's oldest pending/dead rows during rollout. Configure an
  alert when `auth.email.delivery.failure` increases over a five-minute window;
  keep tags limited to `purpose`.
- Email action delivery failures are counted by `auth.email.delivery.failure`
  with purpose-only tags; metrics and logs contain no email address or token.
  Resend/reset requests remain generic `202`, even when SMTP is unavailable or
  the HMAC identity cooldown suppresses delivery.

## Database backups and rollout

- Enable encrypted automated backups and point-in-time recovery according to the
  chosen RPO/RTO. Compose's `postgres_data` volume is **not** a backup.
- RPO/RTO, backup provider, retention and encryption-key ownership are **not
  selected in this repository**; the deployment owner must supply them.
- Store backups off-host with retention and access controls.
- Before launch, restore a recent backup into an isolated PostgreSQL/pgvector
  database and run the migration/schema validation tests against it:
  - restore the provider's PITR/base backup into a throwaway instance with the
    same PostgreSQL/pgvector extension versions;
  - run `docs/migration-preflight.sql` and the schema/JPA validation
    (`SchemaValidationIntegrationTest`) against that restored database;
  - record restore start/end, achieved RPO/RTO, row/schema checks and the
    operator/reviewer in the release record. Do not point the rehearsal at the
    production database or reuse production secrets in local tooling.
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
- `infra/Dockerfile` uses a pinned JRE base digest, non-root `app` user and an
  HTTP healthcheck against `/actuator/health`; `.dockerignore` keeps local
  secrets, dependencies and build output out of the image context.
- CI runs an authenticated Playwright E2E flow as a required job (`E2E Smoke`):
  register, email verification through Mailpit, login, refresh, deck creation,
  card search/add, import, validation, private share link creation, review
  approval, shared-deck copy and logout. The job is no longer
  `continue-on-error`.
- `Security & Supply Chain` CI runs Trivy filesystem/image scans, CycloneDX
  repository/image SBOM artifacts and a Gitleaks secret scan; the image build
  also verifies the non-root user and healthcheck metadata. The manual
  `Staging Smoke` workflow and `e2e/staging-smoke.mjs` check HTTPS security
  headers and the refresh cookie attributes (including the deployment-specific
  `Path`) on a real deployed URL.
- Frontend coverage thresholds are ratcheted to 80/73/73/83
  (statements/branches/functions/lines).
- Production logs use ECS JSON lines (`logback-prod.xml`) and every HTTP
  request carries an `X-Request-ID` header and `requestId` MDC value for log
  correlation.

### Environment decisions and operations (still pending)

- [ ] Choose hosting/region, DNS, TLS termination and trusted ingress.
- [ ] Supply production DB, JWT, SMTP, frontend URL, and exact CORS origins.
- [ ] Provision an admin; disable bootstrap afterward.
- [ ] Choose backup retention/RPO/RTO, configure encrypted backups/PITR in the
      chosen hosting provider and complete a restore rehearsal against an
      isolated database.
- [ ] Restrict actuator/Prometheus scraping to trusted monitoring and attach
      the alert rules below.
- [ ] Configure edge rate limiting for auth and expensive API routes while the app
      uses the TCP peer behind a proxy; strip client forwarding headers and do not
      trust `X-Forwarded-For` without a separately approved trusted-proxy design.
- [ ] Confirm GitHub CI, Security & Supply Chain and CodeQL pass; configure
      master protection to require review and all checks (including
      `E2E Smoke`) rather than bypass.
- [ ] Deploy staging with HTTPS and run `Staging Smoke` (or `npm run
      test:staging` in `e2e/`) to verify `mtg_refresh_token` attributes
      (`HttpOnly`, `Secure`, `SameSite=Strict`, and `Path=/api/auth` behind the
      documented same-origin `/api` proxy or `Path=/auth` when the API is served at
      the root; the workflow forwards `STAGING_COOKIE_PATH` with `/api/auth` as the
      default and can be set to `/auth`), rotation/clearing on refresh/logout, and
      HSTS/CSP/X-Content-Type-Options/Referrer-Policy headers. Also run the
      authenticated staging Playwright flow for
      register/verify/login/refresh/deck/share/copy/logout.

## Observability, metrics and alerts

Production exposes Prometheus metrics and health probes through Actuator;
`/actuator/health` and probes are public, while metrics/prometheus require an
`ADMIN` token and must be scraped only from trusted monitoring. Logs are ECS JSON
on stdout with no bodies, bearer tokens, cookies or email addresses. The
`requestId` MDC field and `X-Request-ID` response header correlate an incident;
incoming IDs are accepted only when short and safe, otherwise a UUID is
generated.

Suggested first-pass alerts (tune thresholds with real traffic):

| Area | Signal | Suggested alert |
|---|---|---|
| 5xx | `http_server_requests_seconds_count{status=~"5.."}` | More than 1% of requests over 5 minutes, or any sustained 5xx increase |
| Latency | `http_server_requests_seconds_bucket` (histogram enabled in prod) | p95 over 1s for 10 minutes for API routes |
| Hikari pool | `hikaricp_connections_pending`, `hikaricp_connections_active`, `hikaricp_connections_timeout_total` | Pending > 0 for 5 minutes, active/max > 0.8, or timeout counter increasing |
| Rate limit | `auth_rate_limit_rejected_total`, `auth_rate_limit_store_unavailable_total` | Any store-unavailable increment (fails closed with 503); investigate a sudden rejection spike |
| SMTP | `auth_email_delivery_failure_total{purpose=...}` | Any increase over 5 minutes; inspect `auth_email_outbox` PENDING/DEAD/oldest due rows |
| Catalog import | `import_cards_last_updated_timestamp_seconds`, `import_tagger_last_completed_timestamp_seconds`, ECS log events `Import finished` / `Import aborted` | Timestamp older than the agreed import interval, or any aborted/error log |
| Tagging | `tagging_runs_running`, `tagging_runs_last_completed_timestamp_seconds`, `tagging_runs_last_failed_timestamp_seconds`, ECS log `Tagging run ...` | A run left running beyond its expected duration, a failed run newer than the last completed run, or repeated failure logs |

Metric names are Micrometer dots converted to Prometheus underscores by the
scrape endpoint.

## Incident response runbook

1. **Triage:** capture the `X-Request-ID` from the failing response (or generate
   one from logs), check `/actuator/health` and `/actuator/health/readiness`,
   and read the ECS logs for that `requestId`. Never paste tokens, cookies,
   passwords, card prompt payloads or `.env` contents into tickets or chat.
2. **5xx or latency:** inspect `http_server_requests_seconds_*` by `uri`/`status`
   and Hikari gauges. Check database availability/locks and recent deployments;
   roll back by deploying the previous image tag if the regression started with
   a release. Do not disable rate limits or statement timeouts to mask causes.
3. **Rate-limit store unavailable (503):** verify PostgreSQL connectivity and
   `auth_rate_limit_buckets`; the limiter fails closed by design. Restore DB
   connectivity before retrying.
4. **SMTP/outbox:** check `auth_email_delivery_failure_total`, then query counts
   and oldest timestamps in `auth_email_outbox` by status/purpose. Restore the
   SMTP provider/credentials; queued rows retry with backoff. If the
   `AUTH_EMAIL_OUTBOX_ENCRYPTION_KEY` is rotated, drain pending rows first.
5. **Catalog/Tagger import:** check the CLI exit code and ECS event
   (`Import finished`/`Import aborted`). Partial failures skip destructive
   sweeps; rerun the import after fixing the input or lock. Never set
   `baseline-on-migrate=true` to hide a Flyway failure.
6. **Tagging runs:** inspect `tagging_runs` for `failed` rows and `error_code`,
   then review admin recommendations/gaps. Budget/provider failures stop safely;
   resume with `resumeRunId` after fixing the provider/configuration. Superseded
   recommendations are not lost; they remain auditable.
7. **Database restore:** if data loss or corruption is suspected, stop writes,
   restore the chosen encrypted backup/PITR to an isolated PostgreSQL/pgvector
   instance, validate with `SchemaValidationIntegrationTest` and the preflight
   SQL, then follow the documented forward-only rollout. Record RPO/RTO actuals
   in the incident review.
8. **Post-incident:** record timeline, affected `requestId`s, root cause, and a
   follow-up action. Keep secrets out of the record.

Local verification before release:

```powershell
.\mvnw.cmd clean verify "-Dapi.version=1.56" "-DforkCount=1" "-DreuseForks=true"
docker build -f infra/Dockerfile -t mtgdeckbuilder:release .
```

- Backups/PITR/RPO/RTO and restore rehearsal: no backup target, provider,
  credentials or objectives are available in the repository/CI, so encrypted
  backups and the real restore rehearsal remain an external release gate. The
  procedure and required evidence are documented above.
- Staging smoke: the script and manual workflow are defined, but executing them
  requires a deployed HTTPS staging environment, DNS/TLS/ingress and valid
  staging admin credentials; they have not been run from this repository.

**Current gate:** no hosting, region, domain, SMTP provider, backup target, or
RPO/RTO is selected. Automated checks (including mandatory E2E and supply-chain
scans) are repository controls, not production sign-off. Even green automated
checks leave production sign-off pending on the environment and operations above.
