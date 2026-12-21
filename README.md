# MTG Deckbuilder

> Full-stack **Magic: The Gathering** deck builder: a Spring Boot 3 REST API and a React 19 frontend, contract-first with OpenAPI 3.

[![CI](https://github.com/AdrianGMiniszosze/MTGDeckbuilder/actions/workflows/ci.yml/badge.svg)](https://github.com/AdrianGMiniszosze/MTGDeckbuilder/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.6-brightgreen)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%20%2B%20pgvector-blue)
![React](https://img.shields.io/badge/React-19-61dafb)

---

## What it is

- **Card and set catalogue** imported from Scryfall. Cards and sets are read-only over HTTP; the importer owns the data.
- **Deck building** with `main`, `sideboard` and `maybeboard` sections and real construction rules: copy limits, format legality, Commander and companion restrictions. Decks start as private drafts; owners submit them for admin review, and approved decks become public and read-only.
- **Private collection** per user, keyed by printing, finish, condition and language.
- **Authentication** with a 15-minute access JWT and a rotating, HttpOnly refresh cookie.
- **React frontend** in `frontend/`, typed from the same OpenAPI contract.

> Semantic search is **not implemented**. The `vector` extension is installed, but `cards.embedding`, its index and the similarity function are deferred until an embedding model and dimension are chosen.

## Stack

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2.1 / Spring Framework 7.1, Jackson 3, Spring Security (JWT), Spring Data JPA |
| Data | PostgreSQL 16 + pgvector, Flyway migrations |
| API contract | OpenAPI 3 (`src/main/resources/api/openapi.yml`), generated interfaces, MapStruct, Lombok |
| Tests | JUnit 5, Mockito, AssertJ, Testcontainers, JaCoCo |
| Local infrastructure | Docker Compose, Mailpit |
| Frontend | React 19, TypeScript, Vite 6, React Router 7, TanStack Query |

## Prerequisites

Docker Desktop (database, Mailpit and Testcontainers), a Java 21 JDK and Node.js 20+ for the frontend. Maven is not required: the wrapper is included (`mvnw` / `mvnw.cmd`); run `chmod +x mvnw` once on macOS/Linux.

---

## Quick start

**1. Database and mail sink**

```bash
cp infra/.env.example infra/.env
cd infra
docker compose up -d db mailpit
```

PostgreSQL (with pgvector) listens on `localhost:5433` and Mailpit on `localhost:1025` (inbox at <http://localhost:8025>). The database starts empty: **Flyway creates the schema when the application starts**. If you change `POSTGRES_PASSWORD` in `infra/.env`, export the same value as `DB_PASSWORD`; the `dev` profile defaults it to `changeme`.

**2. Run the API**

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Windows: `mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev`. The API is at <http://localhost:8080>; routes are root-level (`/cards`, `/decks`, ...), not `/api/v1`.

**3. Run the frontend**

```bash
cd frontend
npm install
npm run codegen
npm run dev
```

The app is served at <http://localhost:3000> and proxies `/api-proxy` to the API. Re-run `npm run codegen` after changing `openapi.yml`; see [`frontend/README.md`](frontend/README.md).

**Everything in Docker:** `./mvnw clean package -DskipTests`, then `cd infra && docker compose up -d`. Starts database, Mailpit and the app on `localhost:8080`; `docker compose down -v` also deletes the database volume. The Compose stack is development-only, not a production deployment.

---

## Load card data

`/cards` and `/sets` stay empty until the Scryfall importer runs. It is a CLI inside the JAR, activated with the `import` profile (it does not start Tomcat):

```bash
java -jar target/mtgdeckbuilder-0.0.1-SNAPSHOT.jar \
  --spring.profiles.active=import \
  --import.file=docs/default-cards-<timestamp>.jsonl \
  --import.rulings=docs/rulings-<timestamp>.jsonl
```

It is idempotent by `scryfall_id`, never deletes cards (missing printings are marked obsolete) and takes a PostgreSQL advisory lock. Requirements and options: [`docs/DATA_IMPORT.md`](docs/DATA_IMPORT.md).

---

## Tests

```bash
# Unit tests: no Docker
./mvnw test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false

# Flyway smoke test and integration tests: Docker required
./mvnw test -Dtest=FlywayMigrationSmokeIntegrationTest -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true
./mvnw test "-Dtest=*IntegrationTest,!FlywayMigrationSmokeIntegrationTest,CardLegalityRepositoryTest,CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true
```

`SchemaValidationIntegrationTest` applies the migrations to an empty database and boots with `ddl-auto=validate`, so entity/schema drift fails the suite. JaCoCo writes `target/site/jacoco/index.html`; the gate (`jacoco:check`, 99 % lines and 97 % branches) runs in CI and `./mvnw verify`. Floors were recalibrated after pruning tautological tests (D-067) and only go up when coverage improves.

```bash
# Frontend
cd frontend
npm run test
npm run test:coverage   # Vitest v8 report and coverage thresholds
npm run typecheck
npm run build
```

The real-stack Playwright smoke lives in [`e2e/`](e2e/README.md) (register, verify through Mailpit, create a deck, search a card, add it, import a list, submit and approve as admin, observe the notification). It is an informational CI job because it needs the dev database, Mailpit, a seeded card and an admin bootstrap.

On Windows use `mvnw.cmd`; keep the `-Dtest=` expression quoted.

> Docker Desktop 29.x may reject the API version used by Testcontainers. Detect it with `docker version --format '{{.Server.APIVersion}}'` and pass `-Dapi.version=<version>` to Maven.

---

## API overview

The contract is [`src/main/resources/api/openapi.yml`](src/main/resources/api/openapi.yml); controllers implement its generated interfaces, so the spec is the source of truth. Routes are root-level:

- `/cards` (+ `/{id}`, `/search`, `/random`, `/{id}/legalities`, `/rulings`, `/printings`, `/tags`), `/sets` (+ `/{id}`)
- `/decks` (+ `/{id}`, `/summaries`, `/{id}/validation`, `/{id}/submit`, `/{id}/review`, `/{id}/unpublish`, `/{id}/cards`, `/{id}/cards/{card_id}`, `/{id}/duplicate`, `/{id}/import`, `/{id}/cover`, `/{id}/folder`), `/folders` (+ `/{id}`), `/collection` (+ `/{id}`)
- `/users` (+ `/{id}`, `/{id}/decks`), `/formats` (+ `/{id}`, `/{id}/cards`), `/tags` (+ `/{id}`)
- `/auth` (`register`, `login`, `refresh`, `logout`, `verify-email`, `password-reset`, `password`, `email`, `me`)

Notes:

- Pagination defaults to 20 items on page 0. `/sets` uses `pageSize` / `pageNumber`; every other endpoint uses `pagesize` / `pagenumber`.
- Public reads: cards, sets, formats, tags, and published decks (published always means public). Draft/private decks are owner/admin only; deck writes are owner/admin; reference-data writes and user administration require `ADMIN`.
- `/collection` always requires a bearer token and is visible only to its owner, administrators included.
- Auth: 15-minute HS256 access JWT in the JSON body plus a 7-day opaque refresh token in the `mtg_refresh_token` HttpOnly cookie (`Path=/auth`, `SameSite=Strict`, `Secure` in production). Tokens rotate; replaying a revoked one revokes the user's sessions. `GET /cards` and `/cards/search` hide obsolete cards unless `include_obsolete=true`.

Security, rate limits and per-endpoint rules live in [`AGENTS.md`](AGENTS.md).

---

## Configuration

Configuration comes from environment variables; the `dev` profile supplies local defaults.

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME` | `jdbc:postgresql://localhost:5433/mtg_db`, `user` | Database connection (pinned by the `dev` profile) |
| `DB_PASSWORD` | `changeme` in `dev` | Database password; required outside `dev` |
| `PORT` | `8080` | HTTP port |
| `JWT_SECRET` | dev-only value in `dev` | HS256 secret, at least 32 bytes; required outside `dev` |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` in `dev` | Exact browser origins; HTTPS in production |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM` | `localhost`, `1025`, local sender in `dev` | SMTP server and sender for auth emails |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_AUTH`, `MAIL_STARTTLS` | empty / disabled in `dev` | SMTP credentials and transport security |
| `APP_PUBLIC_URL` | `http://localhost:3000` in `dev` | Base URL for verification/reset links |
| `BOOTSTRAP_ADMIN_ENABLED` | `false` | Opt-in creation of the first administrator |

Full list: [`application.properties.example`](src/main/resources/application.properties.example) and the `application-*.properties` profiles; Compose variables in [`infra/.env.example`](infra/.env.example).

To provision the first admin, set `BOOTSTRAP_ADMIN_ENABLED=true` plus `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` on an empty database. It only creates an admin if none exists; disable it afterwards. There is no default password.

---

## Project structure

```text
MTGDeckbuilder/
├── infra/                          # Docker Compose, Dockerfile, .env.example
├── frontend/                       # React 19 + Vite app (see frontend/README.md)
├── src/main/java/com/deckbuilder/mtgdeckbuilder/
│   ├── contract/                   # controllers + DTO mappers
│   ├── application/                # services, validation, auth
│   ├── infrastructure/             # JPA entities, repositories, mappers, security
│   ├── importer/                   # Scryfall bulk import CLI
│   └── model/                      # domain
├── src/main/resources/
│   ├── api/openapi.yml             # API contract (source of truth)
│   ├── db/migration/               # Flyway V1-V27
│   └── application*.properties
├── src/test/                       # *Test (no Docker) and *IntegrationTest
├── docs/                           # decisions, data import, validation model
└── .github/workflows/              # CI and build check
```

Never edit `target/generated-sources/` or `frontend/src/api/schema.d.ts`: both are generated. After changing `openapi.yml`, run `./mvnw generate-sources` and `npm run codegen`.

---

## CI

`ci.yml` runs on PRs to `master`/`develop` and pushes to `master`: tracked-path casing check, codegen, compile, unit tests, Flyway smoke test, integration tests and the JaCoCo gate. `build-check.yml` packages the JAR on PRs. The `Frontend` job installs dependencies, regenerates the API types, checks the generated file is committed, runs the Vitest suite with v8 coverage thresholds and typechecks/builds the app. The separate informational `E2E Smoke` job starts PostgreSQL, Mailpit, the backend and the frontend, seeds a Lightning Bolt, and runs the Playwright smoke.

---

## Documentation

- [`AGENTS.md`](AGENTS.md) — canonical developer and agent rules: architecture, contract rules, security model, testing quirks.
- [`docs/DECISION_LOG.md`](docs/DECISION_LOG.md) and [`docs/ARCHITECTURE_DECISIONS.md`](docs/ARCHITECTURE_DECISIONS.md) — product and architecture decisions.
- [`docs/DATA_IMPORT.md`](docs/DATA_IMPORT.md) and [`docs/IMPORTER_PLAN.md`](docs/IMPORTER_PLAN.md) — Scryfall import.
- [`docs/DECK_VALIDATION_MODEL.md`](docs/DECK_VALIDATION_MODEL.md) and [`docs/DB_MIGRATION_STRATEGY.md`](docs/DB_MIGRATION_STRATEGY.md) — deck rules and schema policy.
- [`docs/PRODUCTION_READINESS.md`](docs/PRODUCTION_READINESS.md) — pre-release checklist.
- [`frontend/README.md`](frontend/README.md) — frontend setup, API access and design-system notes.

---

## Troubleshooting

- **`DB_PASSWORD` error on startup** — required outside `dev`, or when your database password differs from `changeme`. Export it in the shell that starts the app.
- **Port 5433 or 8080 already in use** — stop the other process. The `dev` profile pins the database URL, so changing `DB_URL` alone has no effect; update the host mapping in `infra/docker-compose.yml` and the `dev` profile URL together.
- **`Permission denied` running `./mvnw`** — run `chmod +x mvnw` once.
- **Integration tests cannot find Docker** — make sure Docker is running and, on Docker Desktop 29.x, pass `-Dapi.version=<daemon API version>` as described in [Tests](#tests). Avoid exposing the daemon on unauthenticated TCP.
