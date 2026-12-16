# Drop the public API lists from module javadocs

Branch: `chore/module-javadoc-api-lists`
Roadmap item: none

## Scope

Goal: the module `package-info.java` javadocs stop listing the module's public classes by hand. Everything outside `<module>.internal` is the public API, and `ModularityTests` checks the boundaries; the list is a copy that goes stale (the one in `users` already misses `StudentAccess` and `StudyEnd`, added on `feature/access-lifecycle`).

Approach: comment-only edits in the `package-info.java` of `users`, `audit`, `mail` and `tracks`: remove the "Public API: ..." enumerations, keep each module's purpose and the facts the code does not show (dependencies between modules, who implements an interface another module declares, configuration conditions). No code, contract or behavior changes.

Requirements: none describes what changes, and none should: these are code comments.

## Tasks

| Task | Who | Status |
|---|---|---|
| Rewrite the module javadocs (users, audit, mail, tracks, enrollments, web) | backend-dev | done |

## Partial work

## Decisions

- 2026-12-16: Remove the hand-kept "Public API" lists from the module javadocs, keeping purpose and non-obvious facts; on a separate chore branch, not in PR #86.
- 2026-12-16: Fix all three review findings: the tracks and enrollments sentences about `ActiveEnrollments`, and the exceptions list in `web`.

## Handover

- Waiting for: the owner to run `/pr`.
- To read: `git diff origin/main`; this brief.
- Documents changed: added `docs/plans/module-javadoc-api-lists.md` (this brief). Code comments changed: `package-info.java` of `users`, `audit`, `mail`, `tracks`, `enrollments`, `web`.
- State: done and committed; review findings fixed; verification green (backend `verify` 1033 tests before the comment-only fix round, which passed Spotless and compile; docs checks).
- Open questions: none.
- On approval: `/pr`.
- On remarks: `/chore module-javadoc-api-lists`.

## Agents

| Agent | Model | Id |
|---|---|---|
| backend-dev | default | adb1302955c4b8d90 |
