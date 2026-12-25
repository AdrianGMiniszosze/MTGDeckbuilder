# MTG Deckbuilder AI Instructions

This document guides AI agents working in the MTG Deckbuilder codebase. It provides a short orientation; the canonical sources are `AGENTS.md`, `docs/DECISION_LOG.md`, `docs/DATA_IMPORT.md`, `docs/DECK_VALIDATION_MODEL.md` and `docs/PRODUCTION_READINESS.md`. If this file disagrees with them, they win.

## Project Overview

MTG Deckbuilder is a Spring Boot application for managing Magic: The Gathering card collections and decks. The system uses:

- Java 21 with Spring Boot 4.2.1 / Spring Framework 7.1 and Jackson 3
- PostgreSQL with pgvector enabled; card embeddings and similarity search are deferred (no column or endpoint yet)
- OpenAPI-driven API design with automatic code generation
- Docker Compose for local development

## Key Architecture Components

### Database Schema

The database uses PostgreSQL; the `vector` extension is created but embeddings are not implemented. Key tables include:
- `cards` - Card information (no embedding column yet)
- `sets` - MTG card sets
- `users` - User accounts
- `decks` - User-created decks
- `formats` - Game formats (e.g., Standard, Commander)
- `tags` - Card tagging system

Important relationships:
- `card_deck` - Links cards to decks with quantity
- `card_legality` - Defines card legality in different formats
- `card_tag` - Associates tags with cards, includes ML confidence scores

### API Design

The API is defined in `src/main/resources/api/openapi.yml` and follows a REST pattern:
- `/cards` - Read-only card catalogue (imported data; no write routes)
- `/decks` - Deck CRUD operations
- `/users` - User management
- `/formats` - Format definitions
- `/sets` - Read-only set catalogue
- `/tags` - Card tagging system
- `/auth` - Registration, JWT login/refresh, email verification and password recovery

Models are auto-generated using the scs-multiapi-maven-plugin with DTO suffix.

## Development Workflows

### Local Development Setup

1. Start the database and application:
```bash
cd infra
docker compose up -d
```

2. Application runs at http://localhost:8080 (routes are root-level, e.g. `/cards`)

### Build and Test

Build the project:
```bash
./mvnw clean install
```

Run tests:
```bash
./mvnw test
```

### Code Generation

API models are generated from OpenAPI spec:
```bash
./mvnw generate-sources
```

## Project-Specific Conventions

### Database Conventions

1. All tables use explicit foreign key constraints with `ON DELETE CASCADE` where the relationship requires it
2. Flyway migrations are the only schema source; see `AGENTS.md` and `docs/DB_MIGRATION_STRATEGY.md`
3. Tables use timestamps with timezone (`TIMESTAMP WITH TIME ZONE`)
4. Deck policy (copy limits, deck size, legality) lives in Java (`DeckValidationService`, `CompanionRules`, `CommanderRules`); the database enforces only data shape (FKs, `UNIQUE`, `CHECK`). There is no `check_card_quantity` trigger.

### API Conventions

1. Pagination is deliberately split: `/sets` uses `pageSize`/`pageNumber`; every other endpoint uses `pagesize`/`pagenumber`. Both default to 20 items and page 0.
2. Card-Tag relationships include ML metadata (confidence, source, model version)
3. Deck modifications automatically update `last_modification` timestamp
4. Deck sections are `main`, `sideboard` and `maybeboard`; format rules are exposed by `Format` and enforced by `DeckValidationService`

## Integration Points

1. Database: Connects via JDBC to PostgreSQL (see `application.properties`)
2. Card data: imported with the CLI described in `docs/DATA_IMPORT.md`; the HTTP API is read-only for cards and sets
3. Authentication: stateless 15-minute HS256 access JWT plus 7-day rotating opaque refresh token. New registrations must verify email before login; reset/verification tokens are single-use and stored as hashes. PostgreSQL-backed per-peer auth limits are shared across replicas. Configure the JWT secret and generic SMTP through environment/properties.

## Common Operations

1. Adding cards to deck:
   - Check format legality
   - Verify quantity limits
   - Update deck modification time

2. Managing card legality:
   - Format-specific rules
   - Restricted/banned list handling
   - Basic land exceptions

## Agent Workflow Guardrails (Mandatory)

These rules apply to all agent sessions in this repository:

1. All repository changes go through a Pull Request to `master` from a short-lived branch (trunk-based). Never push directly to `master`.
2. If GitHub Actions fails on a PR, inspect the failing logs, fix the cause, commit and push to the same PR branch, and repeat until all required checks pass (`Build & Test`, `Frontend`, `Package JAR`) and CodeQL is clean.
3. Once the PR is green, report the outcome and its test steps, then wait for the user's explicit instruction before merging. Never squash-merge a PR or delete its branch without that explicit approval in the current session.
4. Never use admin overrides (`--admin`) or bypass protections/policies unless the user explicitly asks for that exact emergency action.
5. If branch protection or repository rules block an operation, stop and present options; do not continue automatically.
6. Opening the initial PR and pushing its branch are part of the requested task; still avoid unrelated pushes.
7. Whenever a branch with changes is created, open a pull request automatically without waiting for the user to ask explicitly.
8. PR descriptions must explain what was done in plain language without technical detail and include concrete steps to test the change in the running application (account, screen, action, expected result).
9. Never finish a task while a PR's checks are pending: after pushing, run `gh pr checks <n> --watch --interval 15` until all required checks are terminal, inspect failures with `gh run view <run-id> --log-failed`, fix and repeat; once green, stop and wait for merge approval. Open PR states can be listed with `gh pr list --state open --json number,title,statusCheckRollup,mergeStateStatus`.
10. Do not add unsolicited documentation to a PR: no new files under `docs/`, plans, playbooks, specs, audits, design notes, `docs/superpowers/` artifacts, summary `.md` files or README rewrites unless the user explicitly requested them or they are strictly required to keep an existing canonical contract/plan accurate. For code changes, limit doc edits to the minimal status update of an existing canonical doc/plan; keep temporary notes/reports outside the repo or in gitignored local files.

## PR Body Formatting Guardrail

When using GitHub CLI from PowerShell, do not pass multiline PR descriptions with literal `\n` inside `--body`.
Use a here-string written to a file and pass it with `--body-file` (for both `gh pr create` and `gh pr edit`) so markdown formatting is preserved.

