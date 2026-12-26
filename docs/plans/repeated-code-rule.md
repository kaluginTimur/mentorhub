# A rule about repeated code

Branch: `chore/repeated-code-rule`
Roadmap item: none

## Scope

**Goal.** A developer who needs logic that already exists finds it and does not copy it silently, so that a defect is fixed in one place and the owner learns of a repeat before the review. The shared parts of lists (pull request 100) and the shared backend helpers (pull request 92) removed copies, but nothing says how to recognize a shared piece in later changes.

**Approach.** The principle once, in the constitution; the guides say only where to look and where the shared piece goes.

- `docs/constitution.md`: a new rule C-11. The criterion: a defect fixed in one copy would have to be fixed in the other. Shared at the second use; code that only looks alike stays apart.
- `docs/development/frontend.md` and `docs/development/backend.md`: where to look and where to put it (decision 0001 for the backend).
- `backend-dev` and `frontend-dev`: a question when sharing reaches code outside the task, and a section on repeats in the report.
- `reviewer`: checks both areas and names the existing code. A repeat the owner decided to keep is not raised again while the reason holds.

Weighed and rejected: `jscpd` in the verification (it also reports imports and similar markup, and would push towards needless abstractions); the principle written in each guide (two copies would drift).

**Out.** Existing copies: the five picker dialogs stay with the roadmap item "Frontend audit"; the common mechanics of `TrackAuditTrail` and `UserAuditTrail` are a separate `chore/` right after this one.

**Requirements.** None describes how code is written, and none should. No screen changes.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. The rule in the constitution, a passage in each guide, the three agents | coordinator | done |
| 2. Review and verification (docs) | reviewer, verifier | done |

## Partial work

## Decisions

- 2026-12-26: "в бэкенде тоже нужно правило, т.к. аудит бэкенда и вынос общих элементов мы недавно сделали, а принцип определения общего компонента в будущем сделать забыли"
- 2026-12-26: "подтверждаю, AuditTrail отдельным chore следом" (the goal, the approach as in Scope with the new rule C-11, and the path; the common mechanics of the audit trails move to `audit` in a separate chore right after this one, although pull request 92 left them apart)
- 2026-12-26: "да, исправляем все восемь, с дополнениями в гайды согласен" (all eight review findings, the phrase in `docs/process.md` on runs without the usual gates and the five picker dialogs named in the roadmap item "Frontend audit" included; both guide passages, in the wording shown)
- 2026-12-26: "принимаю, закоммить с этим сообщением" (the change is accepted and committed with the proposed message)

## Handover

- Waiting for: the user to start `/pr`; the change is accepted and committed
- To read: `git diff origin/main`
- Documents changed:
  - `docs/constitution.md`, changed: rule C-11 added under Engineering
  - `docs/process.md`, changed: in a run without the usual gates the agent running the change decides whether repeated code is shared at once
  - `docs/roadmap.md`, changed: "Frontend audit" names the five picker dialogs
  - `docs/development/frontend.md`, changed: the line on `shared/` in Structure widened (look in the feature itself and the other features too; a piece a second feature needs moves to `shared/`)
    1. Which later change runs into it: any screen that needs logic another feature has, such as the search of the enrollments list.
    2. The mistake it prevents: copying from a neighbouring feature because `shared/` holds nothing.
    3. Why not elsewhere: C-11 holds the principle but not the places of one area; the code of a feature does not tell the author of another one that it exists.
    4. Who stumbled: five picker dialogs written from 16 to 26 November 2026 each have their own delayed search; the lists of users and invitations carried the same three defects until pull request 100.
  - `docs/development/backend.md`, changed: a line added at the top of Code (look in the module itself, `shared`, `web` and the other modules; what moves where)
    1. Which later change runs into it: any module that needs a helper or a mechanism another one has, such as the history of an enrollment.
    2. The mistake it prevents: a copy in the module's `internal`, or a domain rule moved to `shared`.
    3. Why not elsewhere: decision 0001 says what may move, but a developer opens only the decisions a plan names, and it does not say to search first.
    4. Who stumbled: the search check, the UUID array and the page records were copied between modules until pull request 92; the audit trails of tracks and users still repeat their reading.
- State: done, committed on the branch. All eight review findings fixed, the re-review found nothing to fix, docs verification passed
- Open questions: none
- On approval: `/pr` (it takes the decisions and the guide answers from this brief and deletes it); then `/change` for the mechanics of the audit trails
- On remarks: edit, `verifier` for docs, this stop again

## Agents

| Agent | Model | Id |
|---|---|---|
