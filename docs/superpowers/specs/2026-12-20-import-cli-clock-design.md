# Import CLI clock bean design

## Intent

Allow the existing non-web `import` profile to start the application context needed by the local Tagger import runner.

## Scope

- Provide the existing UTC `Clock` bean in both web and non-web contexts.
- Register HTTP controllers and advice only in web contexts, so the non-web CLI does not instantiate controllers whose services are intentionally web-only.
- Add regression coverage for the shared clock and for excluding HTTP controllers in non-web contexts.
- Retry the downloaded Oracle Tags bulk import against the confirmed local development database.

No HTTP download logic, public Tagger API, canonical-tag assignment, or frontend behavior is added.

## Approach

Remove the web-only condition from `AuthRateLimitClockConfiguration`, keeping one shared UTC `Clock` bean. Add `@ConditionalOnWebApplication(SERVLET)` to HTTP controllers and advice so they remain available to web deployments but are skipped by the headless import profile. This keeps the existing CLI server-free and avoids starting an embedded server or duplicating the application context.

## Verification

Run the non-web context regression test, then import the downloaded official bulk using `import,dev`. Confirm the CLI summary and query the local database for the completed snapshot and its tag/evidence counts. The importer remains idempotent and keeps Tagger data separate from canonical assignments and public responses.
