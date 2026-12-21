# Spring Boot 4 Migration Implementation Plan

> **For agentic workers:** execute task-by-task in this session; keep every step checked.

**Goal:** Upgrade the REST API to Spring Boot 4.2.1 / Spring Framework 7.1 and Jackson 3 without changing its public behavior.

**Architecture:** Keep existing application layers and APIs unchanged. Replace obsolete Boot 3 dependencies and test modules, migrate the application and generated OpenAPI integration to Jackson 3, then prove security, persistence, and JSON compatibility through existing unit and PostgreSQL test suites.

**Tech Stack:** Java 21, Maven wrapper, Spring Boot 4.2.1, Jackson 3, PostgreSQL/pgvector, Flyway, Testcontainers 2.x, JUnit 5, JaCoCo.

**Spec:** `docs/superpowers/specs/2026-12-21-spring-boot-4-design.md`

## Global Constraints

- Keep Java 21 and PostgreSQL + pgvector.
- Use Spring Boot 4.2.1 and the Spring Framework 7.1 version managed by Boot.
- Migrate to Jackson 3; do not retain Boot's Jackson 2 compatibility module or classic starters.
- Manage Testcontainers 2.x using its standalone BOM and keep `pgvector/pgvector:pg16`.
- Keep `src/main/resources/api/openapi.yml` as the API source of truth; never edit generated files under `target/`.
- Preserve REST wire behavior, Flyway-only schema lifecycle, and `ddl-auto=validate`.
- Health/probe endpoints stay public with details hidden; all other actuator endpoints stay ADMIN-only.
- Do not merge or delete the branch without explicit approval.

## Review Focus

- Generated OpenAPI DTOs and nullable fields preserve absent-vs-null and JSON field behavior. Test representative controller JSON responses.
- Jackson tree/JSONB mapping and custom error serializers preserve stored data and response shape. Test serialization and deserialization round trips.
- Anonymous Actuator requests cannot read metrics or health details; admin metrics access remains allowed. Test through the HTTP security integration suite.
- Testcontainers 2 still starts pgvector, and the complete Flyway migration set validates against entities. Run Flyway smoke and schema-validation tests.
- All Spring configuration remains valid under Boot 4.2.1. Run context-starting integration tests with dev/testcontainers profiles.

---

### Task 1: Boot 4 and Testcontainers dependency baseline

**Files:**
- Modify: `pom.xml`
- Test: existing build/codegen and focused unit test suite

**Interfaces:**
- Consumes: current Maven dependency management and project test naming conventions.
- Produces: Boot 4.2.1 and Testcontainers 2 dependency graph; focused Boot starters for MVC, JPA, validation, security/resource server, Actuator, mail, Flyway, and their relevant test companions.

- [ ] Update parent to Boot 4.2.1; replace `spring-boot-starter-web` with `spring-boot-starter-webmvc` and `spring-boot-starter-oauth2-resource-server` with `spring-boot-starter-security-oauth2-resource-server`; add `spring-boot-starter-flyway`.
- [ ] Replace the broad test starter with the Boot 4 companions needed by this codebase: `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-security-test`, `spring-boot-starter-validation-test`, and `spring-boot-starter-flyway-test`.
- [ ] Import `org.testcontainers:testcontainers-bom`; replace obsolete Testcontainers 1.x artifact IDs with 2.x module IDs and remove redundant explicit versions of Mockito/AssertJ if Boot manages compatible versions.
- [ ] Remove the now-unneeded Testcontainers JUnit module declaration only if tests do not use its annotations; keep `spring-boot-testcontainers` for Boot integration.
- [ ] Run `.\mvnw.cmd generate-sources`.
- [ ] Run `.\mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false`.
- [ ] Record any Boot 4 compile/configuration incompatibilities as a task ruling; do not weaken JaCoCo thresholds.

### Task 2: Jackson 3 application and generated API compatibility

**Files:**
- Modify: Jackson imports/usages under `src/main/java` and `src/test/java`
- Modify: `pom.xml` OpenAPI generator configuration if generated output needs adjustment
- Test: existing JSON/mapper/controller unit tests; add focused compatibility tests if existing coverage does not pin wire behavior

**Interfaces:**
- Consumes: dependency baseline from Task 1.
- Produces: production and test code using Jackson 3 APIs, including generated DTO integration.

- [ ] Inventory Jackson 2 imports, custom serializers/converters, JSON tree mappings, and generated DTO behavior.
- [ ] Add or adapt tests first for JSON tree round trips, one error envelope, and a representative generated DTO/controller response; assert field names, nullable values, and absent fields.
- [ ] Run focused tests and confirm they fail against the Jackson 3 boundary for the expected incompatibilities.
- [ ] Migrate imports and APIs to Jackson 3; set the SCS generator's `springBootVersion` to `4`, keep generated Lombok builders, upgrade Lombok to at least 1.18.44, and set `lombok.jacksonized.jacksonVersion += 3` in `lombok.config`.
- [ ] Regenerate OpenAPI sources rather than editing generated output.
- [ ] Run the focused JSON/contract tests and the no-Docker unit suite.

### Task 3: Testcontainers 2, Spring integration, and Actuator security

**Files:**
- Modify: `src/test/java/com/deckbuilder/mtgdeckbuilder/support/SharedPostgresContainer.java`
- Modify: direct Testcontainers imports and container setup under `src/test/java`
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/security/SecurityConfig.java` and related properties only if Boot 4 requires it
- Modify: `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/SecurityIntegrationTest.java` and Actuator tests

**Interfaces:**
- Consumes: Boot 4 and Testcontainers 2 baseline from Tasks 1–2.
- Produces: Boot 4-compatible test containers, servlet security configuration, and protected Actuator routes.

- [ ] Add/adjust HTTP tests proving anonymous health and readiness/liveness access, hidden health details, anonymous metrics denial, and ADMIN metrics access.
- [ ] Run the focused security integration test and verify failures are behavioral assertions, not environment/bootstrap errors.
- [ ] Update Testcontainers 2 imports, module use, and configuration without changing shared-container lifecycle or image.
- [ ] Adapt Boot 4 security/Actuator APIs and properties only as evidenced by compilation or tests; preserve explicit route policy.
- [ ] Run Docker-backed Flyway smoke, schema validation, and security integration tests.

### Task 4: Documentation, full verification, and PR readiness

**Files:**
- Modify: `AGENTS.md`
- Modify: `docs/PRODUCTION_READINESS.md`
- Modify: `docs/IMPLEMENTATION_PLAN.md` §9
- Modify: `docs/PLAN_PAIRS.md`

**Interfaces:**
- Consumes: completed migration and verified behavior from Tasks 1–3.
- Produces: current operational guidance and a complete verification record.

- [ ] Update supported Boot/Framework/Testcontainers versions and any changed commands/configuration in the canonical docs.
- [ ] Mark `UPGRADE-SPRING-BOOT-4` complete and record the explicit lack of a frontend counterpart in `docs/PLAN_PAIRS.md`.
- [ ] Run `.\mvnw.cmd generate-sources`, `.\mvnw.cmd compile`, the no-Docker unit suite, Flyway smoke, schema validation, and the Docker integration suite using the repository's documented filters.
- [ ] Run `.\mvnw.cmd verify` (or the documented JaCoCo check) and retain the existing line/branch floors.
- [ ] Review the final diff for changed API/schema behavior, generated files, secrets, and unrelated work; open a PR to `master`, wait for all required checks, and leave it unmerged.
