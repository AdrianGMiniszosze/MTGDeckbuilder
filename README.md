# MTG Deckbuilder

> A REST API backend for building and managing **Magic: The Gathering** decks — built with Java 21 and Spring Boot.

[![CI](https://github.com/AdrianGMiniszosze/MTGDeckbuilder/actions/workflows/ci.yml/badge.svg)](https://github.com/AdrianGMiniszosze/MTGDeckbuilder/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.6-brightgreen)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-pgvector-blue)

---

## What is this?

MTG Deckbuilder is a backend API that lets users:

- **Manage card collections** — search and browse Magic cards.
- **Build decks** — create decks with main, sideboard and maybeboard sections, following real MTG construction rules (copy limits, format legality, Commander restrictions).
- **Explore cards semantically** — the system stores vector embeddings for each card using the `pgvector` PostgreSQL extension, enabling similarity-based search.

All behaviour is exposed through a clean RESTful API designed contract-first with OpenAPI 3.

---

## Tech Stack

| Technology | Role |
|---|---|
| Java 21 | Primary language |
| Spring Boot 3.5.6 | Web framework |
| Spring Data JPA | Database access layer |
| PostgreSQL + pgvector | Database + vector embeddings |
| OpenAPI 3 | API contract (code generation) |
| JUnit 5 + Mockito + AssertJ | Unit testing |
| Testcontainers | Integration tests against a real PostgreSQL |
| Docker Compose | Local development environment |

---

## Prerequisites

Before you start, make sure you have the following installed:

| Tool | Version | Notes |
|---|---|---|
| [Docker Desktop](https://www.docker.com/products/docker-desktop/) | Latest | Required to run the database locally |
| [Java 21 JDK](https://adoptium.net/temurin/releases/?version=21) | 21 | The JDK, not just the JRE |

> **Maven is not required.** This project includes a Maven wrapper (`mvnw` / `mvnw.cmd`) so you do not need Maven installed globally.

### macOS / Linux — allow the wrapper to run

```bash
chmod +x mvnw
```

### Windows — no extra steps needed

Use `mvnw.cmd` wherever the examples below show `./mvnw`.

---

## Quick Start

There are two ways to run the application:

| Path | Best for |
|---|---|
| **[Option A]** DB in Docker + app locally | Day-to-day development (faster, IDE debugging, hot reload) |
| **[Option B]** Everything in Docker | Quick local demo with database, app and Mailpit |

---

### Option A — DB in Docker, app running locally *(recommended)*

#### 1. Set up environment variables

**macOS / Linux / Git Bash**
```bash
cp infra/.env.example infra/.env
```

**Windows (PowerShell)**
```powershell
Copy-Item infra\.env.example infra\.env
```

**Windows (Command Prompt)**
```cmd
copy infra\.env.example infra\.env
```

Then open `infra/.env` and set a value for `POSTGRES_PASSWORD`. For Option A, this is the only password you need in `infra/.env`.

#### 2. Start the database

```bash
cd infra
docker compose up -d db
```

This starts PostgreSQL (with `pgvector`) on **localhost:5433**. The schema is created automatically on first startup.

#### 3. Set the DB password for the app

The app reads `DB_PASSWORD` from the environment. If you keep the default `changeme` password used by the `dev` profile, you can skip this step. Otherwise, set `DB_PASSWORD` to match what you put in `infra/.env`:

**macOS / Linux**
```bash
export DB_PASSWORD=yourpassword
```

**Windows (PowerShell)**
```powershell
$env:DB_PASSWORD = "yourpassword"
```

**Windows (Command Prompt)**
```cmd
set DB_PASSWORD=yourpassword
```

#### 4. Run the application

**macOS / Linux**
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

**Windows**
```cmd
mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev
```

The API is now available at **http://localhost:8080** (routes are root-level, for example `/cards`).

---

### Option B — Everything in Docker

#### 1. Set up environment variables

**macOS / Linux / Git Bash**
```bash
cp infra/.env.example infra/.env
```

**Windows (PowerShell)**
```powershell
Copy-Item infra\.env.example infra\.env
```

**Windows (Command Prompt)**
```cmd
copy infra\.env.example infra\.env
```

Then open `infra/.env` and set `POSTGRES_PASSWORD`. When running the app container too (Option B), its datasource password must match the database password.

#### 2. Build the JAR first

**macOS / Linux**
```bash
./mvnw clean package -DskipTests
```

**Windows**
```cmd
mvnw.cmd clean package -DskipTests
```

#### 3. Start all services

```bash
cd infra
docker compose up -d
```

Both the database and the app will start. The API is available at **http://localhost:8080** (routes are root-level, for example `/cards`).

To stop everything:

```bash
docker compose down
```

To also remove the database volume (deletes all data):

```bash
docker compose down -v
```

---

## Running Tests

### Unit tests *(fast, no Docker required)*

**macOS / Linux**
```bash
./mvnw test \
  '-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest' \
  -DfailIfNoTests=false
```

**Windows**
```cmd
mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false
```

### Integration tests *(require Docker to be running)*

Testcontainers automatically spins up a temporary PostgreSQL instance — no manual setup needed as long as Docker is running.

`SchemaValidationIntegrationTest` applies the Flyway migrations to an empty database and boots the context with `ddl-auto=validate`, so entity/schema drift fails the suite instead of production.

**macOS / Linux**
```bash
./mvnw test \
  '-Dtest=*IntegrationTest,CardLegalityRepositoryTest,CardInDeckRepositoryExtendedTest' \
  -DfailIfNoTests=false
```

**Windows**
```cmd
mvnw.cmd test "-Dtest=*IntegrationTest,CardLegalityRepositoryTest,CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false
```

### Coverage *(JaCoCo)*

JaCoCo writes `target/jacoco.exec` during tests and the HTML report to
`target/site/jacoco/index.html`. Generated OpenAPI classes, MapStruct
implementations and Lombok-generated methods are excluded.

**Windows**
```cmd
mvnw.cmd jacoco:report
```

The report answers "what is still untested"; the gate (`jacoco:check`, 100 % lines and
97.2 % branches for the whole project) runs in CI and in `mvnw.cmd verify`, where the
unit, smoke and integration suites have all contributed to `target/jacoco.exec`. The
floors are a ratchet: raise them when coverage improves, never lower them to make a
build pass.

---

## API Overview

The full API contract is defined in `src/main/resources/api/openapi.yml`.

| Endpoint | Description |
|---|---|
| `GET /cards` | List and search cards |
| `GET /cards/{id}` | Get a single card |
| `GET /cards/{id}/tags` | List the semantic tags of a card |
| `POST /cards/{id}/tags` | Assign a tag to a card |
| `PUT /cards/{id}/tags/{tag_id}` | Update the weight/confidence of a card tag |
| `DELETE /cards/{id}/tags/{tag_id}` | Remove a card tag (idempotent) |
| `GET /decks` | List decks (optional `user_id`, `format`, `status` filters) |
| `POST /decks` | Create a new deck |
| `PUT /decks/{id}` | Update a deck |
| `DELETE /decks/{id}` | Delete a deck |
| `GET /decks/{id}/validation` | Calculate the full deck diagnosis |
| `POST /decks/{id}/publish` | Publish a deck; illegal decks return `409` with issues |
| `POST /decks/{id}/unpublish` | Return a published deck to `draft` |
| `GET /users` | List users |
| `GET /users/{id}/decks` | List decks for a specific user |
| `GET /collection` | List the authenticated user's private card collection |
| `POST /collection` | Add cards, merging into an existing row (`201` new, `200` merged) |
| `PUT /collection/{id}` | Replace the quantity of a collection row |
| `DELETE /collection/{id}` | Remove a collection row |
| `GET /formats` | List game formats |
| `POST /formats` | Create a format |
| `PUT /formats/{id}` | Update a format (omitted rules keep their value) |
| `GET /sets` | List card sets |
| `GET /tags` | List tags |
| `POST /tags` | Create a tag |
| `POST /auth/register` | Register a regular user |
| `POST /auth/login` | Obtain an access token and set the refresh cookie |
| `POST /auth/refresh` | Rotate the refresh cookie |
| `POST /auth/logout` | Revoke and clear the refresh cookie |
| `POST /auth/verify-email` | Verify email with a single-use token |
| `POST /auth/verify-email/resend` | Resend verification without revealing account state |
| `POST /auth/password-reset/request` | Request password recovery |
| `POST /auth/password-reset` | Set a new password with a single-use token |
| `POST /auth/password` | Change the current password (requires the current password) |
| `POST /auth/email` | Request an email change; the new address receives a confirmation token |
| `POST /auth/email/confirm` | Confirm an email change with a single-use token |
| `GET /auth/me` | Get the authenticated profile |

Cards and sets are read-only over HTTP: their data comes from the Scryfall importer, and there is no create/update/delete route for them.

All list endpoints support pagination and default to 20 items on page 0. Parameter names are not fully standardized in the current contract: `/sets` uses `pageSize` / `pageNumber`, while the rest use `pagesize` / `pagenumber`. Follow `src/main/resources/api/openapi.yml` for each endpoint.

Authentication uses a 15-minute HS256 access JWT returned in the JSON body and a 7-day opaque refresh token delivered only in the `mtg_refresh_token` HttpOnly cookie. The cookie uses `Secure` in production, `SameSite=Strict`, `Path=/auth` and a `Max-Age` equal to the refresh TTL; it is never returned in JSON. `/auth/refresh` and `/auth/logout` read the cookie and accept no body. Refresh tokens rotate on every use; replaying a revoked token revokes the user's sessions and clears the cookie. CORS allows only explicit origins and enables credentials. Supply `JWT_SECRET` with at least 32 bytes in web profiles.

Self-service password and email changes require the current password. `POST /auth/password` stores a new BCrypt hash; `POST /auth/email` keeps the current verified address active while the new one confirms a single-use token. Both endpoints and `POST /auth/email/confirm` revoke every refresh session and clear the cookie, so the user must log in again; the current access token remains valid until it expires (at most 15 minutes). `PUT /users/{id}` continues to support administrative changes but rejects self-service password or email updates and points to the dedicated endpoints (D-058).

Passwords must contain at least 8 characters and at most 72 UTF-8 bytes (BCrypt limit).

Public reads: cards, sets, formats, tags, and published non-private decks. Draft/private decks are visible only to their owner or an administrator. Deck writes require owner or administrator; `user_id` filters are not authorization. Reference-data writes and `GET /users` require `ADMIN`; users can read/update their own profile.

`/collection` is private inventory, not a deck: it always requires a bearer token, the owner comes from the JWT and even an administrator cannot read another user's rows. A row is identified by printing (`card_id`) plus `finish` (`nonfoil`|`foil`|`etched`), `condition` (`mint`|`near_mint`|`lightly_played`|`moderately_played`|`heavily_played`|`damaged`) and `language`; `POST` merges quantities on that identity, `PUT` only changes `quantity`, and foreign/missing rows return `404 COLLECTION_ENTRY_NOT_FOUND`. Filters are `search`, `set` (set code), `rarity`, `finish`, `condition` and `language`; `sort` accepts `name`, `set`, `rarity`, `quantity` or `updated_at`, and `direction` accepts `asc` or `desc`. The per-row cap is 9999 and every response uses `Cache-Control: no-store` (D-057).

To provision the first administrator on an empty database, temporarily set `BOOTSTRAP_ADMIN_ENABLED=true` and provide `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL`, and `BOOTSTRAP_ADMIN_PASSWORD`. Disable bootstrap after startup. It is disabled by default; no default password exists.

Auth endpoints use PostgreSQL-backed fixed windows shared across app instances: login 20/5 min, registration 10/hour, refresh/logout 60/5 min per socket peer; verification/resend/recovery and credential changes have separate hourly limits (password change 10, email change 5, email confirmation 20). Limits are configurable under `app.security.rate-limit.*`. Exceeded limits return `429` with `Retry-After`; an unavailable limiter store fails closed with `503`. The peer address is the TCP socket address: do not trust forwarded-IP headers unless a trusted proxy strips client-supplied values. `/actuator/metrics` requires `ADMIN`; metrics never tag usernames, IPs or tokens.

Registration sends a single-use email verification token; login and refresh stay blocked until verification. Password-reset and verification-resend requests always return `202`, even for unknown emails. Existing accounts stay verified on upgrade. Changing an account's email requires confirmation from the new address; a direct administrative change clears verification and sends a new verification link. Configure generic SMTP (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`) and `APP_PUBLIC_URL`; action tokens are hashed in PostgreSQL and appear only in email. SMTP delivery failures do not disclose account state; inspect `auth.email.delivery.failure` and allow resend.

Compose starts local Mailpit `v1.34.0`: the app connects to `mailpit:1025`; inbox UI is `http://localhost:8025`. Both host ports bind to loopback. Host-run app uses `MAIL_HOST=localhost`. Mailpit is development-only; production must override `MAIL_*` with a real SMTP provider.

`GET /cards` and `GET /cards/search` hide cards with `is_obsolete = true`; pass `include_obsolete=true` to include cards that are missing from the latest Scryfall bulk import. `GET /cards/random` always excludes them.

---

## Configuration Reference

The application resolves configuration from environment variables, with sensible defaults for local development.

| Variable | Default | Description |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/mtg_db` | JDBC URL of the database |
| `DB_USERNAME` | `user` | Database username |
| `DB_PASSWORD` | `changeme` (dev profile default) | Required outside the `dev` profile, or whenever your local DB password differs from the dev default |
| `PORT` | `8080` | HTTP server port |
| `JWT_SECRET` | required outside dev | HS256 signing secret, at least 32 bytes |
| `BOOTSTRAP_ADMIN_ENABLED` | `false` | Opt-in creation of the first admin only |
| `app.security.rate-limit.*` | See config examples | Shared endpoint limits, windows and bucket retention |
| `MAIL_HOST`, `MAIL_PORT` | `localhost`, `1025` in dev | Generic SMTP server |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | empty in dev | SMTP credentials |
| `MAIL_AUTH`, `MAIL_STARTTLS`, `MAIL_SSL` | disabled in dev | SMTP auth and transport security; enable for production |
| `MAIL_FROM` | local no-reply address | Authentication message sender |
| `APP_PUBLIC_URL` | `http://localhost:3000` in dev | Frontend base for verification/reset links |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` in dev | Exact browser origins; HTTPS and required in `prod` |

See `src/main/resources/application.properties.example` and the profile-specific `src/main/resources/application-*.properties` files for the full property list, and `infra/.env.example` for the Docker Compose variables.

---

## Project Structure

```text
MTGDeckbuilder/
├── infra/                          # Docker Compose, Dockerfile, .env.example
├── src/
│   ├── main/
│   │   ├── java/com/deckbuilder/mtgdeckbuilder/  # contract, application, infrastructure, model
│   │   └── resources/
│   │       ├── api/openapi.yml     # API contract (source of truth)
│   │       ├── db/migration/       # Flyway V1-V11
│   │       └── application*.properties
│   └── test/
│       └── java/com/deckbuilder/mtgdeckbuilder/  # *Test (no Docker) and *IntegrationTest
├── docs/                           # Decisions, data import, validation model
└── .github/workflows/              # CI/CD with GitHub Actions
```

> **Important:** Never manually edit files inside `target/generated-sources/` — they are auto-generated from `openapi.yml` on every build.

---

## Database Notes

- The `vector` extension is enabled, but `cards.embedding`, its index and semantic-search function are deferred until the embedding model and dimension are chosen.
- Deck construction rules (copy limits, Commander restrictions, format legality) are enforced in Java; PostgreSQL enforces relational and data-shape constraints only.
- `decks.updated_at` is maintained by the application when a deck changes.
- Valid card sections in a deck: `main`, `sideboard`, `maybeboard`.
- Database migration strategy and change policy: [`docs/DB_MIGRATION_STRATEGY.md`](docs/DB_MIGRATION_STRATEGY.md).

---

## Regenerating Code from the OpenAPI Contract

If you modify `src/main/resources/api/openapi.yml`, regenerate the Java models by running:

**macOS / Linux**
```bash
./mvnw generate-sources
```

**Windows**
```cmd
mvnw.cmd generate-sources
```

---

## CI / CD

| Workflow | Trigger | What it does |
|---|---|---|
| `ci.yml` | PRs to `master` and `develop`; pushes to `master` | Codegen → compile → unit tests → integration tests |
| `build-check.yml` | PRs to `master` and `develop` | Verifies the JAR packages correctly |

Integration tests run on `ubuntu-latest` where Docker is natively available and Testcontainers works with zero extra configuration.

---

## Contributing

1. Follow the layered architecture: `contract` → `application` → `infrastructure`.
2. Never edit code inside `target/generated-sources/` — it is regenerated automatically.
3. After changing the OpenAPI contract, run `generate-sources` and verify the build compiles cleanly.
4. All CI checks must pass before a PR can be merged.

---

## Troubleshooting

**`DB_PASSWORD` error on startup**  
When running with the `dev` profile, `spring.datasource.password` defaults to `changeme`, so you only need to set `DB_PASSWORD` if your local database password is different or if you are running without the `dev` profile. If you do need it, make sure it is exported in your current shell session (see Step 3 of Option A above).

**Port 5433 already in use**  
Another PostgreSQL instance may be running on your machine. Stop it, or change the host port mapping in `infra/docker-compose.yml` and update `DB_URL` to match.

**`Permission denied` running `./mvnw` on macOS / Linux**  
Run `chmod +x mvnw` once from the project root.

**Integration tests failing on Windows**  
Testcontainers requires Docker Desktop to be running. Prefer Docker Desktop's default engine socket with WSL2 integration enabled. Avoid exposing the daemon on unauthenticated TCP (`tcp://localhost:2375` without TLS). If needed, configure `DOCKER_HOST` to a secure local engine endpoint supported by your Docker Desktop setup.

---

## Further Documentation

- Architecture & design decisions: [`docs/ARCHITECTURE_DECISIONS.md`](docs/ARCHITECTURE_DECISIONS.md)
- Production deployment checklist: [`docs/PRODUCTION_READINESS.md`](docs/PRODUCTION_READINESS.md)
- Database migration strategy: [`docs/DB_MIGRATION_STRATEGY.md`](docs/DB_MIGRATION_STRATEGY.md)
- Detailed technical context: [`docs/TECHNICAL_AGENT_CONTEXT.md`](docs/TECHNICAL_AGENT_CONTEXT.md)
- Agent onboarding guide: [`docs/AGENT_QUICKSTART.md`](docs/AGENT_QUICKSTART.md)
