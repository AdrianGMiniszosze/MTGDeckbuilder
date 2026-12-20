# SDD ledger — plan: docs/superpowers/plans/2026-12-20-import-cli-clock-fix.md

Base: f234eb7 from `origin/master`; branch `fix/import-cli-clock`.

Pre-flight: Task 1 produces a UTC `Clock` bean in non-web context; Task 2 consumes the full CLI context. Shared interface is the Spring `Clock` bean; no conflict found.

Ruling: PR #30 was already merged upstream before this follow-up; create a short-lived fix branch from the updated `master` rather than push to the merged branch — keeps the fix reviewable — cost is a separate follow-up PR.

Ruling: The current official `oracle_tags` download is gzipped JSONL while the importer accepts a JSON array; wrap the same JSON objects as an array in approved temp storage — preserves each record and allows the existing validator to gate the snapshot — checksum represents the deterministic import-ready file, not the compressed archive.

Ruling: The first approved Clock-only fix exposed `AuthController` requiring a service intentionally disabled in non-web mode; extend the design to make HTTP controllers/advice servlet-only — preserves the documented headless import profile without opening a server — cost is annotation changes across the contract layer.

Ruling: The first non-web startup attempt applied Flyway V27 before context creation failed; V27 only created the Tagger evidence schema, and all four Tagger tables were verified empty before import — retained the required migration — cost is the local dev DB is now at V27.

Task 1: complete (focused tests RED→GREEN; no-Docker suite 915 passed; final `verify` 1318 tests, 0 failures/errors/skips; JaCoCo 99.239% lines / 97.327% branches).

Task 2: complete (official bulk downloaded and locally wrapped; first import version 1: tags=4612, evidence=242875, unknownOracleEvidence=6284, duplicateEvidence=0, errors=0, skipped=false; repeat same SHA skipped; DB confirms one complete run, no failed runs, no mappings, canonical assignments unchanged at 12).

Final review: independent review found no Critical or Important issues; one Minor test-coverage gap deferred (the non-web regression test covers AuthController rather than every controller/advice). Reviewer confirmed all HTTP components currently carry the servlet condition and the Clock change is web-independent.

Final: minor (deferred): ImportCliWebComponentsTest checks AuthController only, so it would not catch a missing condition on another HTTP component; all current controllers/advice were independently confirmed conditional, and full verify passed.

Task 2, Step 6: complete (commit `cd6e26b`; pushed `fix/import-cli-clock`; opened PR #31 to `master`; all 8 remote checks passed; PR left open and not merged).
