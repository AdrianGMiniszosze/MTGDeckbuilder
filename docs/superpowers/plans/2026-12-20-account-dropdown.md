# Account Dropdown Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let signed-in users open Profile or Sign out from the username control in the header.

**Architecture:** Replace the profile chip's direct link with a button-controlled disclosure in `AppShell`. Reuse `useSession().signOut`, close on Escape/outside click/selection, and preserve the account page's existing sign-out flow.

**Tech Stack:** React, TypeScript, React Router, CSS, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-20-account-dropdown-design.md`

## Global Constraints

- Keep the feature frontend-only; do not change backend behavior.
- Do not add dependencies or extra account actions.
- Preserve bilingual ES/EN UI and current navigation permissions.
- Keep the account page's existing sign-out action.

## Review Focus

- Keyboard dismissal: Escape closes an open dropdown and returns focus to the username trigger; moving focus outside closes it.
- Outside pointer interaction: clicking elsewhere closes the dropdown without activating an item.
- Action behavior: Profile navigates to `/account`; Sign out invokes the existing session action and navigates to `/`.
- Anonymous and loading states: no account dropdown is rendered.
- Localization: trigger, Profile, and Sign out have translated labels in both locales.

---

### Task 1: Header account dropdown

**Files:**
- Modify: `frontend/src/components/AppShell.tsx`
- Modify: `frontend/src/components/AppShell.test.tsx`
- Modify: `frontend/src/styles/global.css`
- Modify: `frontend/src/i18n/locales/en.json`
- Modify: `frontend/src/i18n/locales/es.json`

**Interfaces:**
- Consumes: `useSession().signOut`, `useNavigate`, existing username and translations.
- Produces: An authenticated header control that toggles a disclosure containing a Profile link and Sign out button.

- [x] **Step 1: Add failing interaction tests**

Add tests that assert:
- Authenticated user sees a button named with the username and an initially closed state.
- Activating it reveals Profile (`/account`) and Sign out.
- Escape and outside pointer interaction close the disclosure; Escape restores focus to the username button.
- Moving keyboard focus outside the disclosure closes it.
- Selecting Sign out calls the session `signOut` action and navigates to `/`.
- Anonymous/loading states do not render the account button.
- English and Spanish labels are present after changing locale.

- [x] **Step 2: Run the focused tests and verify they fail**

Run from `frontend/`: `npm test -- src/components/AppShell.test.tsx`
Expected: new dropdown behavior assertions fail against the existing direct profile link.

- [x] **Step 3: Implement the disclosure**

In `AppShell.tsx`, use local open state and a ref for outside-pointer handling. Use `useNavigate` and `signOut` from the existing session context; close before navigation and after sign-out. Give the trigger `aria-expanded` and a localized accessible label. Keep the menu items as native link/button controls rather than claiming ARIA menu semantics.

Add the minimal styling to `global.css` for the anchored dropdown, open trigger, and narrow viewports. Add `session.profile` and `session.accountMenu` labels in both locale files; keep `session.signOut`.

- [x] **Step 4: Run focused tests and verify they pass**

Run from `frontend/`: `npm test -- src/components/AppShell.test.tsx`
Expected: all AppShell tests pass, including the new keyboard, outside-click, routing, sign-out, and localization cases.

- [x] **Step 5: Run frontend verification**

Run from `frontend/`: `npm run typecheck`, `npm run test:coverage`, and `npm run build`.
Expected: all commands pass and coverage remains above the configured thresholds.
