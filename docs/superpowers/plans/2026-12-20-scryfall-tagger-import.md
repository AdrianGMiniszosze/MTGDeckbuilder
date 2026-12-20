# Scryfall Tagger Import Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ingest local Scryfall `oracle_tags` files as immutable, versioned evidence and let administrators map external Tagger IDs to canonical tags without exposing Tagger publicly.

**Architecture:** Extend the existing `import` CLI with an independent Tagger input. Parse the JSON array as a stream, stage data in JDBC batches, and mark a snapshot complete only after full validation; SHA-256 makes completed imports idempotent. Add read/mapping-only admin endpoints to the existing `AdminApi`; preserve source weights as evidence and never write canonical assignments from the importer.

**Tech Stack:** Java 21, Spring Boot 3.5.6, Jackson streaming parser, PostgreSQL/Flyway, JDBC batch persistence, generated OpenAPI interfaces, JUnit/Testcontainers.

**Spec:** `docs/CARD_TAGGING_PLAN.md` §2.1 and approved CLI-local design from this session.

## Global Constraints

- Keep all work within backend B-CARD-TAGS Phase 2; do not implement Phase 3/6, add frontend work, or choose an LLM/provider/budget.
- Use a local file only; no external HTTP calls or upload endpoint.
- Preserve Tagger UUID as identity; associate evidence by `oracle_id`, not printing/card ID.
- Keep Tagger evidence separate from canonical tags/assignments; no automatic canonical tag creation or assignment.
- Preserve raw Tagger weights and annotations; do not convert weights into canonical intensity without an approved rule.
- Missing/retired evidence must not delete canonical tags, mappings, or reviewed assignments.
- Add a new immutable Flyway migration after V26; align persisted shape and test smoke/schema gates.
- Keep Tagger evidence internal and expose it only through admin-only endpoints; public card-tag responses remain unchanged.

## Review Focus

- Malformed or truncated JSON must leave no active partial snapshot; test importer atomic publication and reported validation errors.
- Repeated identical file must not create another completed version; test SHA-256 idempotency.
- New version omitting a former tag/evidence row must retain older snapshots and canonical data; test version history and latest-only queries.
- Multiple printings sharing one Oracle ID must yield one evidence row; test against the cards table without per-card lookups.
- Invalid, merged, or missing canonical tag IDs must not create mappings; test admin mapping validation and authorization.

---

### Task 1: Versioned Tagger evidence schema and streaming parser

**Files:**
- Create: `src/main/resources/db/migration/V27__scryfall_tagger_evidence.sql`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/model/ScryfallTaggerTag.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/model/ScryfallTaggerEvidence.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/importer/ScryfallTaggerBulkReader.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/TaggerImportRunEntity.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/TaggerImportTagEntity.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/TaggerImportEvidenceEntity.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/TaggerCanonicalTagMappingEntity.java`
- Create: `src/test/java/com/deckbuilder/mtgdeckbuilder/infrastructure/importer/ScryfallTaggerBulkReaderTest.java`

**Interfaces:**
- `ScryfallTaggerBulkReader.read(Path file, int maxErrors, Consumer<ScryfallTaggerTag> onTag)` streams the root JSON array and reports bounded row errors through its result.
- `ScryfallTaggerTag` carries external UUID, slug, label, URI, description, `parent_ids`, `child_ids`, aliases, and taggings. Validate `object=tag` and `type=oracle`.
- `ScryfallTaggerEvidence` carries `oracle_id`, original weight string, and nullable annotation string.
- V27 stores import-run metadata, per-version tag metadata, per-version Oracle evidence, and revocable external-to-canonical mappings. Store hierarchy/aliases as JSONB arrays; annotation as nullable text. Use composite identities for snapshot rows and a partial unique index for active mappings. JSONB fields use Hibernate JSON mappings in entities; bulk writes still use JDBC.

- [x] **Step 1: Write failing parser tests** for a valid multi-tag oracle-tag array, aliases/multiple parents and children/evidence preservation, illustration-tag rejection, malformed rows, invalid UUID/weight, and bounded errors.
- [x] **Step 2: Run** `.\mvnw.cmd test -Dtest=ScryfallTaggerBulkReaderTest -DfailIfNoTests=false`; confirm expected failures.
- [x] **Step 3: Add V27 and implement the streaming reader** using Jackson's token parser; accept only the documented top-level array and required fields, preserve annotation text, and reject malformed rows.
- [x] **Step 4: Re-run parser tests** and confirm they pass.

### Task 2: Idempotent, versioned CLI import

**Files:**
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/importer/TaggerImportDao.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/importing/TaggerImportService.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/importing/TaggerImportSummary.java`
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/importer/ImportOptions.java`
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/importer/ScryfallImportRunner.java`
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/importing/CardImportService.java`
- Test: `src/test/java/com/deckbuilder/mtgdeckbuilder/importer/ImportOptionsTest.java`
- Create: `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/TaggerImportIntegrationTest.java`

**Interfaces:**
- `ImportOptions.getOracleTags(): Path`, `getOracleTagsMaxBytes(): long` (default 536870912), and `getOracleTagsMaxErrors(): int` (default 100); validate file readability and configured bounds.
- `TaggerImportService.importFile(Path file, int batchSize, long maxBytes, int maxErrors): TaggerImportSummary`.
- Summary reports checksum/version, rows read, evidence accepted, duplicate/unknown Oracle IDs, errors, and whether import was skipped as identical.
- Cards, rulings, and Tagger remain independently runnable; `--import.oracle-tags` alone must not require `--import.file`.
- Unknown Oracle IDs remain stored as source evidence and are counted, so a later card import does not require Tagger re-ingestion. Identical duplicate evidence rows are counted once; conflicting duplicates invalidate the snapshot.

- [x] **Step 1: Write failing tests** for standalone option validation, same-checksum no-op, complete new version, malformed file non-publication, unknown Oracle IDs, and row counts across duplicate printings.
- [x] **Step 2: Run** `.\mvnw.cmd test -Dtest=ImportOptionsTest,ScryfallImportRunnerTest,TaggerImportIntegrationTest -DfailIfNoTests=false`; confirm expected failures.
- [x] **Step 3: Implement file-size/checksum validation, advisory locking, bounded error reporting, batch staging, duplicate/unknown Oracle accounting, and completed-snapshot publication.** Count unknown Oracle IDs with one query per batch, not per evidence row. On any validation/write failure, remove staged snapshot rows while retaining failed-run summary metadata. Queries must select only completed snapshots.
- [x] **Step 4: Wire `ScryfallImportRunner`** so card/rulings behavior stays unchanged and Tagger can run alone or alongside existing inputs; print one concise Tagger summary and use exit code 1 for row failures, 2 for configuration/IO/lock failures.
- [x] **Step 5: Keep existing card import validation source-specific** by making `CardImportService.importAll` require `--import.file` even though `ImportOptions` now also permits Tagger-only runs.
- [x] **Step 6: Run focused unit tests** and confirm they pass.
- [x] **Step 7: Run** `.\mvnw.cmd test -Dtest=TaggerImportIntegrationTest -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true`; verify database idempotency, version visibility, unknown-ID retention, and no canonical assignment changes.

### Task 3: Admin-only evidence and many-to-many mapping API

**Files:**
- Modify: `src/main/resources/api/openapi.yml`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/TaggerEvidenceService.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/implement/TaggerEvidenceServiceImpl.java`
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/CanonicalCardTagAdminController.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/TaggerEvidenceRepository.java`
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/model/TaggerMapping.java`
- Create: `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/TaggerAdminHttpIntegrationTest.java`

**Interfaces:**
- Add generated `AdminApi` operations: `GET /admin/card-tags/tagger-tags` pages tags from the latest completed snapshot; `GET /admin/card-tags/tagger-tags/{tagger_tag_id}/evidence` pages evidence with optional `oracle_id` and `version`; mapping list/create/revoke use `/admin/card-tags/tagger-tags/{tagger_tag_id}/mappings` and its `/{canonical_tag_id}` child.
- Mapping identity is `(tagger_tag_id, canonical_tag_id)`; allow many-to-many, validate canonical tags exist and are active, and retain revocation actor/time.
- A mapping can only reference an external UUID present in a completed snapshot; retained mappings for tags absent from the latest snapshot remain unchanged.
- Every operation is explicitly implemented and guarded with `@PreAuthorize("hasRole('ADMIN')")`; endpoints return internal evidence only and are not added to public card routes.

- [x] **Step 1: Add OpenAPI schemas/operations and write failing HTTP tests** for anonymous 401, non-admin 403, admin evidence read, N:M mapping, revocation, and invalid/merged canonical tag rejection.
- [x] **Step 2: Run** `.\mvnw.cmd generate-sources` then the focused admin test; confirm behavior fails before implementation.
- [x] **Step 3: Implement repository/service/controller** using bounded pagination and batch SQL; never query cards one Oracle ID at a time and never write `canonical_card_tag_assignments`.
- [x] **Step 4: Run focused admin tests and `ContractConformanceTest`**; confirm generated API operations have explicit controller overrides.

### Task 4: Migration gates, operator docs, and final verification

**Files:**
- Modify: `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/FlywayMigrationSmokeIntegrationTest.java`
- Modify: `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/SchemaValidationIntegrationTest.java` only if entity mapping requires it
- Modify: `docs/DATA_IMPORT.md`
- Modify: `docs/CARD_TAGGING_PLAN.md`
- Modify: `docs/backend-plan.md` only to mark Phase 2 complete after all acceptance criteria pass

- [x] **Step 1: Extend Flyway smoke assertions** for V27 tables, constraints, indexes, active mapping uniqueness, and JSON evidence columns.
- [x] **Step 2: Document the CLI invocation, file limits/options, summary and failure semantics, retained versions, weight interpretation, and Scryfall/Tagger attribution/terms caveat.** Do not edit `frontend/PLAN.md` or `docs/PLAN_PAIRS.md`.
- [x] **Step 3: Run** `.\mvnw.cmd generate-sources`, `.\mvnw.cmd compile`, the no-Docker unit-test command from `AGENTS.md`, and the Docker-backed smoke/schema/import/admin integration tests when Docker is available.
- [x] **Step 4: Review diff and git status** to confirm scope excludes Phase 3/6, frontend, and unrelated work; commit focused changes and open a PR to `master` per repository policy. Wait for all PR checks to finish; leave PR/branch open and do not merge.
