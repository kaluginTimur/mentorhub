# Shared backend helpers

Branch: `chore/shared-backend-helpers`
Roadmap item: **Shared backend helpers** (Next, item 1)

## Scope

**Goal.** Helpers copied across backend modules exist once, with a clear rule for where shared code lives, before the enrollments list in full adds another copy of the check of a search text. Nothing changes for users or API clients.

**Approach (confirmed at the path gate).**

- A new open module `com.mentorhub.shared` for shared helpers that are not web: `UuidArray` (now in `users` and `enrollments`), two generic page records, and the check of a search text (now in `EnrollmentRules`, `TrackService`, and `TextInput` plus a length limit in `users`), with the length limit as a parameter, since invitations use `MAX_EMAIL_LENGTH`.
- Two generic page records, one per shape, in place of six: one with `items, page, size, totalItems` (replacing `EnrollmentPage`, `ResultPage`) and one with `items, totalItems` (replacing `DirectoryPage`, `AuditPage`, `UserChangePage`, `TrackChangePage`). The public `users.DirectoryPage` and `audit.AuditPage` are replaced too.
- Problem types used by several modules (`track-archived`, `mentor-not-eligible`, declared in both `TrackProblems` and `EnrollmentProblems`) move to `web.Problems`.
- Decision 0001 is edited in place: the open modules and the rule that `shared` takes only what two or more modules already need, with the rejected alternatives.

**Out.** The audit trail readers (`TrackAuditTrail`, `UserAuditTrail`, `InvitationAuditTrail`) stay as they are: decision 0005 reads the audit log through per-subject views, and merging them would reopen it. Putting everything into `web` was rejected: `web` holds web building blocks, and `UuidArray` is persistence.

**Requirements.** Searched: enrollments, user administration, invitations, tracks, audit. None describes these helpers and none should: the search length limit and the shape of pages are details of the code; no contract, migration or behavior changes.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1. Decision 0001 edited in place: the open modules (`api`, `web`, `shared`) and the rule for `shared` | designer | done |
| T2. Open module `com.mentorhub.shared`: `UuidArray` and the check of a search text move there; every copy uses it | backend-dev | done |
| T3. Two generic page records in `shared` replace `EnrollmentPage`, `ResultPage`, `DirectoryPage`, `AuditPage`, `UserChangePage`, `TrackChangePage` | backend-dev | done |
| T4. `track-archived` and `mentor-not-eligible` move to `web.Problems`; `TrackProblems` and `EnrollmentProblems` lose their copies | backend-dev | done |

Every task keeps each API response exactly as it is, the combined violations of `users` (`q` with `page` and `size` in one 400) included.

## Partial work

## Decisions

- 2026-12-17: Change accepted; roadmap item deleted and committed: "Принимаю, удали пункт из roadmap и закоммить".
- 2026-12-17: Review finding 1 (stray javadoc on `EnrollmentRules.trackArchived`) fixed; the agents' details accepted: "Да, исправь javadoc, детали принимаю" (`SearchText.check` with two overloads, `q` fixed inside it, the javadoc wording, the names `ResultPage` and `CountedItems`).
- 2026-12-16: Goal, approach and path `chore/` confirmed: "Подтверждаю, две generic-записи страниц, публичные тоже заменить" (two generic page records; the public ones are replaced too).

## Handover

- Waiting for: the user to start `/pr`.
- To read: this brief; the working-tree diff against `b6a2f14` (nothing committed yet).
- Documents changed: changed `docs/roadmap.md` (item **Shared backend helpers** deleted, list renumbered); changed `docs/architecture/decisions/0001-modular-monolith.md` (open modules `api`, `web`, `shared` and the rule for `shared`; two rejected alternatives); added this brief. No guide passage; `docs/development/backend.md:51` (shared problem types in `web/Problems.java`) stays accurate.
- State: T1 to T4 done, review finding 1 fixed, details accepted. `verifier`: backend PASS (1033 tests, BUILD SUCCESS), docs PASS (check-docs, requirements tests 64/64, trace 351/351).
- Open questions: none.
- On approval: done: roadmap item deleted and the change committed; next `/pr`.
- On remarks: `/chore shared-backend-helpers`.

## Agents

| Agent | Model | Id |
|---|---|---|
| backend-dev (T2, T3, T4) | inherited | ab2551df0f6d95037 |
| reviewer | inherited | a20057c88d2ebe8a0 |
| verifier | inherited | adf4ac50462841fc8 |
