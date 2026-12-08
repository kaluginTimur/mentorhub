# Workflow changes from the enrollment-end usage review

Branch: `chore/usage-review-enrollment-end`
Roadmap item: none

## Scope

Goal: cut the cost of the frontend and test stages where the enrollment-end usage review found it largest and unjustified: the designer's context grew past 300k, screen texts diverged between the plan and the mockup, and the second test pass found no real bug for the fourth change in a row.

Approach, confirmed at the path gate:

1. **Context budget for `ui-designer`:** the `context-budget.mjs` hook in `.claude/agents/ui-designer.md`, checked for fit (its thresholds, its PARTIAL report); `/feature`: a round of remarks past about 150k goes to a fresh `ui-designer`, which reads the rounds from the mockup's notes. Evidence: enrollment-end, 80 calls at an average 165k, 2.26M Sonnet, the first designer at 325k.
2. **One source of screen texts:** in `/feature`, the plan's Design does not restate screen texts; they live only in "What the tests rely on", taken from the mockup. `test-engineer`'s first pass updates the existing tests with ids whose texts or interaction the approved mockup changes. Evidence: enrollment-end's Design said the rail reads "N students, M ended", the mockup "N enrollments"; two id specs were left for the layout the mockup replaced, which cost an owner decision, a `test-engineer` run and a change of id tests after the red commit.
3. **Remove the second test pass (tests of details):** `docs/process.md` stage 6 and the role table, `/feature` "Tests of details", `test-engineer`'s second pass and its report section, `.claude/README.md`; the client copies in `.agents/plugins/mentorhub/skills/` the same. Stages renumbered (7 and 8 become 6 and 7) and every reference fixed. Evidence: no real bug in tracks, enrollment-mentors, cohorts and enrollment-end; the condition of stage 6 itself ("no real bugs on Tracking core and the next feature") is met; in enrollment-end the one real bug was found by the review, and two of the pass's tests sat at the wrong level.

Out: moving the review's conclusions into the Cost and context section of `.claude/README.md` beyond what these changes need.

No requirement describes what changes, and none should: the process, agents, skills and hooks.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. Context budget for `ui-designer` | coordinator | done |
| 2. One source of screen texts | coordinator | done |
| 3. Remove the second test pass, renumber the stages | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-12-09: Proposals 1 and 2 of the usage review taken, the second test pass removed, through `/change` ("1 и 2 берём, второй проход убираем, через /change").
- 2026-12-09: Path chore, stages renumbered, the branch made after PR #75 merged ("подтверждаю, перенумеровать, вариант а. PR 75 я влил").
- 2026-12-09: All five findings of review round 1 fixed, as the coordinator recommended ("исправляй по рекомендации").
- 2026-12-09: Change accepted, commit and push ("принимаю, коммить и пуш").

## Handover

- Waiting for: `/pr`. Accepted, committed and pushed.
- To read: this brief; `git diff origin/main`.
- Documents changed: `docs/process.md` (changed: stage 6 Tests of details removed, stages 7 and 8 renumbered 6 and 7, test engineer role without tests of details, "stages 2 to 7", stage 4 says the test engineer updates the id tests the approved mockup changes); `docs/README.md` (changed: "stage 7"); `docs/roadmap.md` (changed: the workflow check about the second test pass removed); this brief (added). No guide under `docs/development/` changed.
- State: all three tasks made and the five findings of review round 1 fixed, uncommitted (also `.claude/README.md`, `.claude/agents/test-engineer.md`, `.claude/agents/ui-designer.md`, `.claude/hooks/context-budget.mjs`, `.claude/skills/change/plan-template.md`, the `SKILL.md` of `.claude/skills/feature`, `.claude/skills/chore`, `.claude/skills/pr`, `.claude/skills/usage-review`, and of `.agents/plugins/mentorhub/skills/feature`, `.agents/plugins/mentorhub/skills/chore`, `.agents/plugins/mentorhub/skills/pr`). No re-review: the fixes are wording only. `verifier` (docs): requirements tests and trace pass; check-docs failed only on brace-expanded paths in this handover, now written out. The check-docs reminder about `context-budget.mjs` in `backend-dev.md` and `frontend-dev.md` needs no change: their Context budget sections still say where the handover goes.
- Open questions: none.
- On approval: finish as stage 6 of `docs/process.md` says (no guide rule, no decision, no roadmap item to delete); commit if the owner asks; then `/pr`.
- On remarks: `/chore usage-review-enrollment-end`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| reviewer | (definition) | afa6635564894e57f | — |
