# B-CARD-TAGS Phase 3.1 Product Review Prep Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prepare clearly unapproved, reviewable playbook and golden-set drafts for B-CARD-TAGS Phase 3.1 and make the live plans reflect the completed phases accurately.

**Architecture:** Keep product guidance in a versioned Markdown playbook with a proposed taxonomy and rubric; keep representative real-card examples in a separate Markdown golden set. Synchronize only the card-tag phase status across its canonical plan pair; do not make product decisions or touch runtime systems.

**Tech Stack:** Markdown documentation; existing Scryfall card records/references only. No database or model execution.

**Spec:** `docs/superpowers/specs/2026-12-21-card-tags-phase3-prep-design.md`

## Global Constraints

- Backend phases 1–2 are done; backend phases 3 and 6 remain pending.
- `F-CARD-TAGS` is done (#25); there is no new frontend implementation in this task.
- The atomic initial vocabulary, rubric, and each expected golden-set label remain drafts pending product approval.
- Provider/model and budget remain open gates; do not select or imply a choice.
- Do not query or modify any database; do not seed vocabulary, assignments, or mappings.
- Do not call an LLM, perform automatic tagging, or implement pipeline 3.2 or pilot 3.3.
- Do not change API, schema, frontend code, or accepted decisions.
- Use only real card data and cite a verifiable public/catalog reference; do not use database access.
- Do not convert Tagger weights/annotations into canonical labels or canonical intensity/confidence.

## Review Focus

- The existing canonical vocabulary may be empty: candidate keys in drafts must not imply UUIDs, seeded tags, or approved vocabulary.
- Oracle text and rulings may contain instruction-like text: docs must treat them as untrusted card data, not prompt instructions.
- Multi-face text can split or transform effects: examples must identify which face supports each proposed expected label.
- Old text, missing Oracle identity, and absent/ambiguous text can lead to fabricated rules: show when to use current Oracle text, fallback identity, no-tags, or abstention.
- Tagger evidence and card-quality judgments can be mistaken for canonical tags/intensity: explicitly distinguish evidence, centrality, confidence, and quality.

---

### Task 1: Draft the versioned playbook and product rubric

**Files:**
- Create: `docs/card-tags-playbook-v0.1.md`
- Read: `docs/CARD_TAGGING_PLAN.md`, `docs/DECISION_LOG.md`, V26/V27 migrations, tag admin OpenAPI schemas

**Interfaces:**
- Consumes: approved structural design in `docs/superpowers/specs/2026-12-21-card-tags-phase3-prep-design.md`.
- Produces: draft candidate vocabulary and rubric vocabulary used by Task 2; no canonical IDs or database seed.

- [x] Include purpose, audience, atomic tagging principles, existing family names, exclusions, proposal status, and explicit non-goals.
- [x] Explain how to weigh current Oracle text, all faces, keywords, rulings, and Tagger evidence without treating any source as automatic truth.
- [x] Cover old cards, multi-face cards, missing `oracle_id` (fallback to `card_id`), missing/empty text, no applicable tag, ambiguity, and abstention.
- [x] Define draft intensity and confidence rubrics with concrete comparison examples; separate effect centrality from power, efficiency, price, and deck-context synergy.
- [x] Define prompt-injection handling and a proposed closed JSON output shape that permits only existing approved tag UUIDs; label the shape as a proposal, not an API contract.
- [x] State proposed per-card/response bounds and mark provider-dependent limits as open pending provider/model and budget choice.
- [x] Mark all candidate vocabulary and rubric content `BORRADOR PENDIENTE DE APROBACIÓN`; do not add a decision-log entry.

### Task 2: Draft the representative golden set

**Files:**
- Create: `docs/card-tags-golden-set-v0.1.md`
- Read: `docs/card-tags-playbook-v0.1.md`

**Interfaces:**
- Consumes: candidate keys, definitions, and rubric from Task 1.
- Produces: a small review-only golden set with real-card references; no executable CI fixture and no approved ground truth.

- [x] Include old and modern cards, multi-face behavior, clear and ambiguous readings, and at least one abstention/no-applicable-tag case.
- [x] Select real catalogue cards and record a verifiable public/catalog reference for each; do not query the local database.
- [x] For each entry include only the relevant card text/face/ruling/evidence context, the proposed decision, candidate keys, intensity/confidence, and a short rationale.
- [x] Put `BORRADOR PENDIENTE DE APROBACIÓN` beside every expected label/decision and repeat that this is not approved ground truth.
- [x] Include a prompt-injection-shaped card-text example as untrusted input and show that it cannot change the closed output contract.
- [x] Ensure candidate labels are keys from Task 1 only; no invented UUIDs and no implication of existing canonical tags.

### Task 3: Synchronize card-tag status across live plans

**Files:**
- Modify: `docs/CARD_TAGGING_PLAN.md`
- Modify: `docs/backend-plan.md`
- Modify: `frontend/PLAN.md`
- Modify: `docs/PLAN_PAIRS.md`

**Interfaces:**
- Consumes: the agreed B-CARD-TAGS / F-CARD-TAGS status in the user request and the two draft documents.
- Produces: consistent status: B phases 1–2 done; B phases 3 and 6 pending; F-CARD-TAGS done (#25); phase 3.1 prepared as draft for product review only.

- [x] Correct stale references that still list backend phase 2 as pending.
- [x] Link the playbook and golden set from the card-tag plan and backend plan; state that phase 3 as a whole remains pending.
- [x] Keep both product gates open and do not alter unrelated plans or `DECISION_LOG.md`.
- [x] Confirm frontend `F-CARD-TAGS` is `Hecho` and no frontend work is implied.

### Task 4: Review scope and verify documentation

**Files:**
- Review all changed Markdown files.

**Interfaces:**
- Consumes: outputs from Tasks 1–3.
- Produces: a review-ready documentary PR with no runtime changes.

- [x] Search changed docs for statements that imply approved vocabulary, approved labels, chosen model/provider, or completed phase 3; correct any found.
- [x] Verify all expected labels carry the exact pending-approval status and all card references are traceable.
- [x] Verify no API, migration, frontend code, database, or LLM-provider files changed.
- [x] Run `git diff --check` and inspect the final status/plan matrix for consistency.
