# Spring Boot 4.2.1 Migration Design

## Intent

Move the API from Spring Boot 3.5.6 to 4.2.1 / Spring Framework 7.1 while keeping the current REST contract, authentication rules, database schema, and production safeguards intact. This is a dedicated major-version migration, not a feature release.

## Goals

- Use Spring Boot 4.2.1's focused runtime and test modules.
- Migrate application and generated-DTO integration to Jackson 3; do not retain the deprecated Boot Jackson 2 compatibility module.
- Move Testcontainers to 2.x with its own BOM and renamed module artifacts/packages, independent of Spring Boot's dependency management.
- Adapt security, Actuator, configuration binding, tests, and generated OpenAPI code where Boot 4 requires it.
- Keep health/probe reads public with details hidden; keep every other actuator endpoint admin-only.
- Keep public JSON shapes and behavior unchanged. No Flyway schema migration is expected.
- Update production readiness and the canonical task/status documents.
- Verify code generation, compilation, unit tests, Flyway smoke, PostgreSQL integration tests, and JaCoCo.

## Non-goals

- Change product behavior, endpoint routes, API fields, authentication policy, database schema, container image, or Java baseline.
- Keep Boot 3 compatibility in the same artifact.
- Leave classic starters or Jackson 2 compatibility dependencies as a transition layer.
- Edit generated files under `target/`.

## Constraints

- Java 21 remains the build/runtime baseline.
- Target versions: Spring Boot 4.2.1 and Spring Framework 7.1.x as managed by Boot.
- Testcontainers 2.x is managed with a standalone Testcontainers BOM; the PostgreSQL image remains `pgvector/pgvector:pg16`.
- The OpenAPI specification remains the source of truth; regenerate sources after generator/configuration changes.
- Preserve `ddl-auto=validate` and the existing Flyway-only schema lifecycle.

## Approaches

1. **Direct Boot 4 and Jackson 3 migration (selected).** Replace legacy starters with focused Boot 4 starters and test companions, migrate Jackson APIs/converters and generated-source integration, and use Testcontainers 2 with its own BOM. This completes the planned major upgrade and avoids carrying deprecated bridges; JSON contract tests guard against wire changes.
2. **Boot 4 with Jackson 2 compatibility.** Use `spring-boot-jackson2` to reduce the immediate Jackson diff. This lowers short-term risk but keeps a deprecated runtime dependency and postpones the migration the task intends to complete.
3. **Classic starter bridge.** Temporarily restore the broad Boot 3-era classpath, then migrate modules later. Rejected because it adds a second migration and leaves deprecated transitional dependencies in the dedicated upgrade PR.

## Proposed implementation

- Update the parent and dependencies in `pom.xml`; use Boot 4 MVC, security/resource-server, JPA, validation, mail, Actuator, and Flyway starters as needed. Replace the broad test starter with focused test starters required by MVC, JPA, security, and Actuator tests.
- Import `org.testcontainers:testcontainers-bom` and rename the JUnit/PostgreSQL artifacts and PostgreSQL container imports for Testcontainers 2.
- Move Jackson 2 databind/core usages, JSON tree types, custom serializers, HTTP converters, and tests to Jackson 3 APIs. Check the OpenAPI generator's Boot 4/Jackson 3 output and update its configuration/plugin if required; generated output remains disposable.
- Preserve explicit request matchers and actuator exposure. Add or adapt integration assertions for anonymous health/liveness/readiness, hidden health details, denied anonymous metrics, and admin metrics access.
- Review every Spring Boot property in profile files and production docs against the Boot 4.2.1 migration/configuration references; remove obsolete settings and retain deliberate security settings.
- Update `AGENTS.md`, `docs/PRODUCTION_READINESS.md`, `docs/IMPLEMENTATION_PLAN.md` §9, and `docs/PLAN_PAIRS.md` when the migration and verification are complete.

## Review focus

- Generated OpenAPI DTO annotations and nullable fields must work with Jackson 3 without changing absent-vs-null or JSON field behavior.
- Custom JSON tree persistence, serializers, and error responses must retain their current wire shape.
- Health and readiness/liveness endpoints remain public without exposing details; metrics remain admin-only.
- Test slices and `@WithMockUser` keep the correct Boot 4 test modules and package imports.
- Testcontainers 2 starts the existing pgvector image in local Docker and CI, and all Flyway/schema checks still run.

## Approval boundary

This design proposes a complete Jackson 3 migration and an explicit Testcontainers BOM. No implementation or dependency installation should begin until the user approves this design.
