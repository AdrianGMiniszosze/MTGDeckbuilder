# Import CLI Clock Fix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable the existing non-web import CLI to start, then import the downloaded Oracle Tags snapshot into the local development database.

**Architecture:** Make the existing UTC `Clock` bean available to both web and non-web application contexts, and register HTTP controllers/advice only for web contexts. Prove those boundaries in focused tests, then run the unchanged Tagger importer against the local PostgreSQL profile.

**Tech Stack:** Java 21, Spring Boot 3.5.6, JUnit 5, PostgreSQL, Flyway.

**Spec:** `docs/superpowers/specs/2026-12-20-import-cli-clock-design.md`

## Global Constraints

- Import from a local file only; do not add HTTP fetching to the application.
- Use `import,dev` profiles and the confirmed local target `localhost:5433/mtg_db`; never production.
- Preserve Tagger weights and annotations; do not create canonical assignments or public Tagger output.
- Re-import the same bytes idempotently and report the importer summary.
- Do not delete, truncate, or reset database data.

## Review Focus

- Non-web contexts lack the shared `Clock`: regression test must fail before the fix and pass after.
- Existing web contexts still receive exactly one UTC `Clock`: verify bean cardinality in the focused context test.
- Controllers depend on web-only services: verify the non-web context omits controllers while existing web endpoint tests still pass.
- Official bulk source is gzip JSONL while the importer accepts a JSON array: use only the already downloaded, deterministically wrapped local copy.
- Wrong database/profile could write elsewhere: pass `import,dev` explicitly and verify local database identity before and after.
- Repeated import could duplicate data or affect canonical tags: run the same file twice and compare completed-run, evidence, and canonical-assignment counts.

---

### Task 1: Separate the headless import context from HTTP components

**Files:**
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/security/AuthRateLimitClockConfiguration.java`
- Modify: all HTTP controller/advice types under `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/` and `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/exception/GlobalExceptionHandler.java`
- Test: `src/test/java/com/deckbuilder/mtgdeckbuilder/infrastructure/security/AuthRateLimitClockConfigurationTest.java`
- Test: `src/test/java/com/deckbuilder/mtgdeckbuilder/infrastructure/security/ImportCliWebComponentsTest.java`

**Interfaces:**
- Produces: one `Clock.systemUTC()` bean in both web and non-web contexts; HTTP controllers/advice are not beans in non-web contexts.

- [x] **Step 1: Write the failing controller-context test** using `ApplicationContextRunner` with `AuthController.class`; assert the non-web context starts without registering `AuthController`.
- [x] **Step 2: Run the focused test** with `.\mvnw.cmd test -Dtest=ImportCliWebComponentsTest -DfailIfNoTests=false`; it failed because `AuthController` required a missing web-only service.
- [x] **Step 3: Make HTTP components web-only** by adding `@ConditionalOnWebApplication(type = SERVLET)` to the REST controllers and controller advice; remove the web-only condition from `AuthRateLimitClockConfiguration`.
- [x] **Step 4: Run both focused tests** and the no-Docker unit suite; confirm non-web contexts omit HTTP components and both context types receive one UTC clock.

### Task 2: Import the official bulk into local development PostgreSQL

**Files:**
- No source-data files added to the repository; use `C:\Users\youtu\AppData\Local\Temp\opencode\oracle-tags-20261220.json`.

**Interfaces:**
- Consumes: Task 1's non-web context support and the existing Tagger CLI.
- Produces: one completed immutable Tagger snapshot and its evidence rows in local `mtg_db`.

- [x] **Step 1: Build the runnable JAR** with `.\mvnw.cmd package -DskipTests`.
- [x] **Step 2: Verify the target** via the local Docker PostgreSQL container and explicit `import,dev` profiles; pre-import state was Flyway V27, zero Tagger rows, and 12 canonical assignments.
- [x] **Step 3: Run the importer** on the downloaded JSON array; summary: version 1, 4,612 tags, 242,875 evidence rows, 6,284 unknown Oracle references, zero duplicates/errors.
- [x] **Step 4: Re-run the exact same file**; summary reported `skipped=true`, with zero new rows.
- [x] **Step 5: Query the local database**; one completed run, 4,612 tag rows, 242,875 evidence rows, zero failed runs/mappings, and the canonical assignment count remained 12.
- [x] **Step 6: Run `git diff --check`, commit the fix and plan, push a short-lived branch, open a PR to `master`, and wait until all checks are terminal. PR #31 is green (8 checks); left open and not merged.**
