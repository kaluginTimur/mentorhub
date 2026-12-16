# Changes from the access-lifecycle and mentors-leave-track-records usage review

Branch: `chore/usage-review-access-lifecycle`
Roadmap item: none

## Scope

Goal: the coordinator, the reviewer and `docs/process.md` decide alike who approves the fix of a wrong test with an id, and the conclusions of the usage review of access-lifecycle and mentors-leave-track-records are recorded, so that the next review starts from them.

Approach, as confirmed at the path gate:

1. `.claude/README.md`, **Cost and context**: access-lifecycle (46%) and mentors-leave-track-records (32%) join the coordinator-share list; with the stops waived the largest Opus share can be `backend-dev`'s (mentors-leave-track-records: 46% against the coordinator's 32%). The `test-engineer` row gains the series of wrong tests with ids changed after the red commit (COH-9.6, ENR-18.1, COH-9.9) as a thing to watch; Opus made such errors too (TRK-5.4), so a continuing series needs a remedy beyond the model.
2. `.claude/skills/feature/SKILL.md`: a changed test with an id is a stop only when its requirement is ambiguous; when it is unambiguous `test-engineer` fixes it and the coordinator names it in its report, as **Tests** in `docs/process.md` says.
3. `.claude/agents/reviewer.md`: a test with an id changed after the red commit is a blocker unless the plan records the owner's decision (ambiguous requirement) or the fix by `test-engineer` against an unambiguous requirement.
4. `.claude/skills/usage-review/SKILL.md`: tests with ids fixed after the red commit, over several features, are a reason to look for a remedy, not only the model.

Out: waiving the stops in the process (the owner runs a few more features that way by hand first), changing the `test-engineer` model.

Requirements: none describes the workflow tooling, and none should; `docs/process.md` is unchanged, the skill and the agent follow it.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. The four edits above, and review findings 1 to 4 | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-12-16: "да, перенеси выводы в документацию. скилл и агента выровнять в соответсвии с process.md."
- 2026-12-16: "Opus тоже делал ошибки в тестах, поэтому давай пока понаблюдаем. если тренд продолжится, то надо подумать о решении, которое заключается не просто в смене модели."
- 2026-12-16: "снятие гейтов пока вносить в процесс не будем. я сделаю ещё пару фич в таком стиле вручную"
- 2026-12-16: path `chore/usage-review-access-lifecycle` confirmed: "подтверждаю, поехали".
- 2026-12-16: review findings 1 to 4 fixed: "да, исправляй все четыре и коммить".

## Handover

- Waiting for: the owner runs `/pr`.
- To read: `git diff origin/main`.
- Documents changed: none in `docs/` besides this brief; changed `.claude/README.md` (Cost and context: coordinator-share list with mentors-leave-track-records as an observation, the wrong-test series in the `test-engineer` row), `.claude/skills/feature/SKILL.md` (a reported wrong test and a changed id test follow **Tests**), `.claude/agents/reviewer.md` (item 9 the same, and the reviewer checks the unambiguous reading), `.claude/skills/usage-review/SKILL.md` (the `test-engineer` row).
- State: all done and committed; review findings 1 to 4 fixed, 5 (this brief) too; no re-review, the fixes are small; docs checks PASS after the fixes (check-docs, requirements tests, trace).
- Open questions: none.
- On approval: `/pr`.
- On remarks: `/chore usage-review-access-lifecycle`.

## Agents

| Agent | Model | Id |
|---|---|---|
| reviewer | definition | a806f5f96001e5a1f |
| verifier | definition | ad92f8948a40cf596 |
