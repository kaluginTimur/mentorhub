# Shared parts of lists

Branch: `chore/shared-list-parts`
Roadmap item: Next, 1. "Shared parts of lists"

## Scope

**Goal.** The enrollments list is about to get search and filters. It should take ready parts instead of a third copy of the code, so that lists behave alike and a defect is fixed in one place.

**Approach.** Small independent parts in `frontend/src/app/shared/list/`:

1. State in the URL: a parameter, a value from an allowed set, the page number, a write that returns to the first page. The screen gives the parameter names, since the track page has its own.
2. Search: the delay, the field kept in step with the URL, a pending search cancelled when the filters are cleared.
3. The previous rows kept on screen while the next ones load.
4. The search field: a component with the label and the icon.

Clearing the filters is made of parts 1 and 2. A universal list component, a base class or a single list store was weighed and rejected: rows, filters and placement differ between the lists, so the component would take them as templates and settings and share only the same mechanics.

**In.** The lists of users and invitations take all the parts; the list of tracks and "My students" take parts 1 and 3. Two defects of the search field, present in both copies, are fixed in the shared part, each with an ordinary test (both reproduced by failing tests before the fix):

- Search, Back, Forward: the list is filtered but the field is empty, because the URL's value is taken for the one just typed (`pushedSearch`).
- "Clear filters" within 300 ms of typing, while the URL has no search yet: the typed text stays in the field.

**Out.** The enrollments of a track (the next roadmap item); the five picker dialogs, whose search is not in the URL (the item "Frontend audit"); sorting; any other change of behavior or look. A rule about repeated code is a separate `chore/` right after this one.

**Tests.** First the refactoring with the lists' specs untouched and green. Then the tests of the mechanics that have no id move to the shared parts, and their twins in the lists' specs are deleted. Tests with an id do not change.

**Screens.** The look does not change: no approval of a look, no run of the manual tester, no interaction run.

**Requirements.** Searched: platform, user administration, invitations, tracks, enrollments. PLT-9 describes what lists share and does not change. The search delay and keeping the field in step with the URL are in no requirement, and are details that should not be in one.

**Finish.** The roadmap item is deleted; the example that `docs/development/frontend.md` names for list state points to the shared parts.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. The shared parts, and the four lists moved to them, with the lists' specs untouched | frontend-dev | done |
| 2. The two defects of the search field: a failing test for each, then the fix | frontend-dev | done |
| 3. Tests of the mechanics without ids moved to the shared parts, their twins deleted | frontend-dev | done |
| 4. The roadmap item deleted, the reference in the frontend guide updated | coordinator | done |
| 5. The review findings 1 to 5 | frontend-dev | done |

## Partial work

## Decisions

- 2026-12-26: "подтверждаю, оба случая чиним, правило отдельным chore следом" (the goal, the approach with its bounds and the path as in Scope; both defects of the search field are fixed here; the rule about repeated code is a separate chore right after this change)
- 2026-12-26: "да, исправляем все шесть, очистку поля принимаю" (the six review findings, the line on sorting in the roadmap included; "Clear filters" empties the search field at once)
- 2026-12-26: "хорошо, продолжай" (the change is accepted and committed with the proposed message)

## Handover

- Waiting for: the user to start `/pr`; the change is accepted and committed
- To read: `git diff origin/main` and the untracked `frontend/src/app/shared/list/`
- Documents changed: `docs/roadmap.md`, changed: the item "Shared parts of lists" deleted, the rest of Next renumbered; "The enrollments list in full" says that sorting is built as a shared part. `docs/development/frontend.md`, changed: the line on list state names `frontend/src/app/shared/list/` instead of `users-list.ts` as the example; no passage added
- State: tasks 1 to 5 done, all six review findings fixed, committed on the branch. `verifier` passed frontend and docs; after it one test was added to `invitations-list.spec.ts`, and the coordinator reran format:check, lint, test (743) and build: pass. The screens were not opened in a browser
- Open questions: none
- On approval: `/pr` (it takes the decisions from this brief and deletes it); then the separate chore with the rule about repeated code, through `/change`
- On remarks: fix with a frontend-dev, `verifier`, then this stop again

## Agents

| Agent | Model | Id |
|---|---|---|
| frontend-dev (tasks 1 to 3) | default | a1606c86f20f38a63 |
| review (general-purpose, by reviewer.md) | opus | a72207363f358075f |
