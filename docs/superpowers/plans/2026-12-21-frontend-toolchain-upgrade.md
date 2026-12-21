# Frontend Toolchain Upgrade Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Upgrade the frontend to Vite 8, `@vitejs/plugin-react` 6, and TypeScript 7 without changing generated API types or application behavior.

**Architecture:** Keep `openapi-typescript` 7.13 with TypeScript 5.9 as its compiler peer. Install TypeScript 7 under an npm alias and call that compiler explicitly from frontend typecheck/build scripts. Keep the existing Vitest 5 setup unless Vite 8 reveals a concrete compatibility issue.

**Tech Stack:** npm, Vite 8.4.5, `@vitejs/plugin-react` 6.3.1, TypeScript 5.9.3 + 7.1.2, `openapi-typescript` 7.13.0, Vitest 5.1.2.

**Spec:** `docs/superpowers/specs/2026-12-21-frontend-toolchain-upgrade-design.md`

## Global Constraints

- `openapi-typescript` 7.13.0 must resolve its `typescript: ^5.x` peer to TypeScript 5.9.3.
- Frontend typecheck and build must invoke the aliased TypeScript 7.1.2 compiler, not the TypeScript 5 codegen peer.
- Keep Vite 8.4.5, `@vitejs/plugin-react` 6.3.1, and Vitest 5.1.2 mutually compatible.
- Preserve `frontend/src/api/schema.d.ts` unless codegen produces a justified contract-driven change; this task changes no API contract.
- CI currently uses Node 22; Vite 8 requires Node `^20.19.0 || >=22.12.0`.
- Do not change backend code, API behavior, or unrelated dependencies.
- Keep the coverage thresholds at statements 76%, branches 70%, functions 67%, and lines 79%.

## Review Focus

- **Compiler selection:** `typecheck` and `build` must execute TypeScript 7.1.2 while codegen retains TypeScript 5.9.3. Verify with both compiler version commands and the scripts.
- **Peer resolution:** a clean `npm ci` must satisfy Vite/plugin/Vitest and generator/compiler peers without legacy-peer-deps.
- **Generated contract drift:** codegen must leave `src/api/schema.d.ts` unchanged; run codegen then compare the file.
- **Test and coverage parity:** Vitest and its V8 provider must run on Vite 8 and preserve the existing floors; run tests and coverage separately.
- **CI runtime floor:** Node 22 in GitHub Actions must meet Vite 8's `>=22.12.0` floor; run the E2E smoke through CI and adjust the workflow only if its configured runtime does not meet the floor.

---

### Task 1: Upgrade dependencies and select the project compiler

**Files:**
- Modify: `frontend/package.json`
- Modify: `frontend/package-lock.json`
- Modify: `frontend/vite.config.ts` only if Vite 8 or plugin 6 requires a concrete config change
- Modify: `frontend/vitest.config.ts` and related frontend tests only if Vitest/Vite 8 expose a concrete incompatibility
- Modify: `.github/workflows/ci.yml` only if Node 22 does not meet Vite 8's engine floor

**Interfaces:**
- Produces: `npm run typecheck` and the TypeScript phase of `npm run build` invoke the TypeScript 7.1.2 alias.
- Produces: `npm run codegen` continues to use `openapi-typescript` 7.13 with TypeScript 5.9.3.

- [x] Update `frontend/package.json` to Vite `^8.4.5`, `@vitejs/plugin-react` `^6.3.1`, `openapi-typescript` `^7.13.0`, and TypeScript `^5.9.3`; add the `typescript7` npm alias for TypeScript `^7.1.2`.
- [x] Change `typecheck` and `build` scripts to invoke `node_modules/typescript7/bin/tsc --noEmit`; keep the production bundling command as `vite build`.
- [x] Run `npm install` in `frontend/` and inspect the lockfile for both compiler packages and the intended Vite/plugin graph.
- [x] Run `npm ci` in `frontend/`; expected: clean install succeeds without peer-resolution overrides.
- [x] Run `node node_modules/typescript/bin/tsc --version` and `node node_modules/typescript7/bin/tsc --version`; expected: TypeScript 5.9.3 and 7.1.2 respectively.
- [x] Run `npm run typecheck`; expected: pass using the TypeScript 7 script.
- [x] Run `npm run build`; expected: typecheck and Vite 8 production bundling pass.
- [x] Make only the config or test changes demonstrated necessary by those checks, and rerun the failing check after each change. No compatibility edits were required.
- [x] Run `git diff --check`, stage the design/plan and frontend manifest/lock changes, and commit Task 1 as `chore(frontend): upgrade vite and typescript toolchain`.

### Task 2: Verify generated types, tests, coverage, and release tracking

**Files:**
- Verify: `frontend/src/api/schema.d.ts`
- Modify: `frontend/vitest.config.ts` if Vite 8 reports an incompatible config-loader import
- Modify: `docs/IMPLEMENTATION_PLAN.md` §9
- Modify: `docs/PLAN_PAIRS.md`

**Interfaces:**
- Consumes: Task 1's clean install and compiler-specific scripts.
- Produces: verified frontend toolchain and completed `UPGRADE-FRONTEND-TOOLCHAIN` plan status; no backend/frontend pair.

- [x] Run `npm run codegen` in `frontend/`; expected: generation succeeds using the TypeScript 5 peer.
- [x] Run `git diff --exit-code -- frontend/src/api/schema.d.ts`; expected: generated API types remain unchanged.
- [x] When Vitest's first run warned that the extensionless Vite config import is unsupported by the upcoming native loader, change it to `./vite.config.ts` and rerun `npm test`; expected: warning gone and suite passes.
- [x] Run `npm test`; expected: all existing Vitest tests pass.
- [x] Run `npm run test:coverage`; expected: tests pass and coverage remains at or above 76% statements, 70% branches, 67% functions, and 79% lines.
- [x] Run the real-stack Playwright smoke if its local dependencies are available; otherwise rely on and observe the CI E2E Smoke job. Local smoke skipped to avoid using shared Docker app/database services; the informational CI E2E Smoke job completed successfully.
- [x] Mark `UPGRADE-FRONTEND-TOOLCHAIN` complete in `docs/IMPLEMENTATION_PLAN.md` §9 and `docs/PLAN_PAIRS.md`; state that it has no backend/frontend pair.
- [x] Run `git diff --check` and review `git status`; only scoped toolchain, compatibility config, and plan files should be changed.
- [x] Commit Task 2 as `chore(frontend): verify upgraded toolchain`.

## Branch closeout

- [x] After final review, push `feat/upgrade-frontend-toolchain` and open a PR to `master` with a plain-language description and concrete app test steps.
- [x] Wait using `gh pr checks <n> --watch --interval 15`; if a required check fails, inspect it with `gh run view <run-id> --log-failed`, fix on this branch, push, and repeat until terminal. Do not merge or delete the branch.
