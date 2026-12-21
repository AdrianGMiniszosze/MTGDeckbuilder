# Frontend toolchain upgrade — design

**Status:** approved and implemented; PR checks pending.

## Intent

Complete `UPGRADE-FRONTEND-TOOLCHAIN` from `docs/IMPLEMENTATION_PLAN.md` §9 in one focused PR: move the frontend build and typecheck to Vite 8, `@vitejs/plugin-react` 6, and TypeScript 7 while preserving generated API types and the current application behavior.

## Scope and constraints

- Upgrade Vite, its React plugin, TypeScript, and compatible Vitest/coverage packages and config.
- Keep `openapi-typescript` on its latest stable 7.x release for now. It still uses the classic TypeScript compiler API and requires TypeScript 5; no TS7-compatible release is published.
- Keep TypeScript 5.9 as the generator's `typescript` peer. Add TypeScript 7 under an npm alias and invoke its `tsc` explicitly for frontend typecheck/build.
- Preserve `src/api/schema.d.ts` output; run codegen and ensure CI's generated-types check remains clean.
- Verify typecheck, production build, unit tests, coverage thresholds, and the real-stack smoke where available. CI's E2E Smoke job is informational (`continue-on-error`), so report its result without treating it as a blocking gate.
- No backend, API contract, feature, or dependency changes outside this frontend toolchain migration.
- Update the planned task status in `docs/IMPLEMENTATION_PLAN.md` §9 and `docs/PLAN_PAIRS.md` when complete; it has no backend/frontend pair.

## Approaches considered

### A. Keep the stable generator; isolate compiler versions — selected

Use TypeScript 5.9 only for `openapi-typescript` codegen and TypeScript 7 explicitly for project typechecking/build. This preserves the supported generator, CLI, generated schema shape, and API client integration. Tradeoff: both compiler packages remain in frontend development dependencies.

### B. Replace the generator now

Move to another generator or a prerelease compiler-free build. This avoids two compilers but changes the codegen tool and risks output/API migration. Current stable alternatives either still rely on the removed compiler API or produce a different generated shape.

### C. Defer TypeScript 7

Wait for an upstream compatible generator release. This is lowest risk short-term but leaves the planned upgrade incomplete.

The user selected A.

## Success criteria

- Clean npm install and codegen succeed on the selected dependency graph.
- TypeScript 7 typecheck, Vite 8 production build, Vitest tests, and configured coverage thresholds pass.
- Generated OpenAPI types have no unintended diff.
- CI frontend and package checks pass; E2E smoke is observed and reported.
