# Cross-session prompt template

Use this file whenever you are asked to prepare a prompt, plan, or brief for another
agent/session. It is the de facto format of `plan-scryfallBulkImport.prompt.md`.

Do not invent a different structure. Fill the skeleton below and delete sections that
truly do not apply.

## Delivery rules

- **Default: answer inline in the chat.** Create a file only when the user asks for one.
- If a file is requested, name it `plan-<topic>.prompt.md` in the repo root. That pattern
  is gitignored.
- Do not commit or push the prompt file.
- Match the user's language. Keep code identifiers, paths, API field names and commands
  in their original form.
- Do not include secrets, tokens, personal data or local-only credentials.
- Do not paste implementation code (Java, TypeScript, SQL, CSS). The receiving session
  owns the implementation. Describe behaviour, contract and acceptance instead.
- Exception: when an API contract is the shared boundary, a compact schema or JSON
  example is allowed. Do not dictate internal classes, queries or mappers.
- State which decisions belong to the receiving side and which are fixed constraints.
- Read `AGENTS.md` and the relevant `docs/*.md` first so the prompt reflects the repo,
  not assumptions.

## Skeleton

```markdown
# <Topic> plan

## 0) Objective and scope

<One paragraph: what must exist when this is done and why.>

In scope:
- ...

Out of scope:
- ...

Constraints:
- ...

## 1) Phase: <name>

<Why this phase exists and what it unlocks.>

### 1.1 <work item>

Tasks:
1. ...
2. ...

Acceptance criteria:
- ...
- ...

Deliverables:
- ...

### 1.2 <work item>

Tasks:
1. ...

Acceptance criteria:
- ...

Deliverables:
- ...

## 2) Phase: <name>

### 2.1 <work item>

Tasks:
1. ...

Acceptance criteria:
- ...

Deliverables:
- ...

## 3) Phase: Verification

### 3.1 <tests / checks>

Tasks:
1. State what must be proven, not which exact test methods to write.
2. Include repo commands only when they are known and current.

Acceptance criteria:
- ...

## 4) Documentation

- Which decision log / plan / README entry is required, if any.
- What must be recorded and why.

## 5) Risks and mitigations

1. <Risk>
   - Mitigation: ...
2. <Risk>
   - Mitigation: ...

## 6) Definition of Done

The work is complete when:
1. ...
2. ...

## 7) Optional: issue-ready backlog

Only when the user asks for sprint or issue breakdown. One block per item:

### <ID> - <title>

Type: <Backend | Frontend | Database | Test | Docs | Ops>
Priority: <P0 | P1 | P2>
Estimate: <range>

Description:
- ...

Tasks:
1. ...

Acceptance criteria:
- ...

Dependencies:
- ...
```

## Author checklist

Before delivering a prompt, confirm:

- [ ] Objective and explicit out-of-scope.
- [ ] Ownership boundary: what the receiving side decides, what is fixed.
- [ ] Every phase has tasks, acceptance criteria and deliverables.
- [ ] Acceptance criteria are observable, not "implement X".
- [ ] No implementation code; contract semantics only.
- [ ] Verification describes what must be proven.
- [ ] Risks have mitigations.
- [ ] Definition of Done exists.
- [ ] Delivered inline unless a file was requested.
- [ ] No secrets or local-only artifacts.
