# Workflow fixes from the usage review of 2026-12-20

Branch: `chore/usage-review-fixes`
Roadmap item: none

## Scope

**Goal.** The owner keeps running changes without the usual gates while their context stays cheap: with no stop before the review, the coordinator ran implementation and review at an average 136–167k (who-has-signed-in, student-before-sign-in, students-before-sign-in), against 78–79k after `/clear`, and who-has-signed-in got no `implementation` record. Agents are sent back less often: a plan put a requirement without scenarios in the Scenarios column (who-has-signed-in, ENR-7), which cost an owner's stop, and the review found missing `@WebMvcTest` slice tests of new operations in two changes in a row (students-before-sign-in, student-before-sign-in).

**Approach.**
1. The run without the usual gates is described once instead of in each plan's Decisions: a short paragraph in `docs/process.md` (the owner may lift the gates for one change; which stops stay), naming no client, and the mechanics in `.claude/skills/feature/SKILL.md`, with one stop before the review that records the phase, makes the handover current and recommends `/clear` above about 100k. The mode is the owner's word for one change, not a default.
2. `.claude/skills/change/plan-template.md`: the Scenarios column names scenario ids only; a requirement covered by detail tests is written as "ENR-7, no scenario: detail tests"; the same line in the `test-engineer` brief of `/feature`.
3. `.claude/agents/backend-dev.md`: a task that adds or changes an operation is done only with its slice test, by the levels of `docs/development/backend.md`. The guide does not change.

Out: the mockup's shared markup (measured: styles and inline SVG are about a quarter of the file, about 0.007M a mockup; dropped).

Capabilities searched: none describes the process or should; this is tooling and process documents.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 `docs/process.md`: the run without the usual gates, under Stopping for the owner | coordinator | done |
| T2 `.claude/skills/feature/SKILL.md`: the mode, with the stop before the review and a record per phase | coordinator | done |
| T3 `plan-template.md` and the `/feature` plan and test brief: Scenarios column ids only | coordinator | done |
| T4 `.claude/agents/backend-dev.md`: an operation done only with its slice test | coordinator | done |

## Partial work

## Decisions

- 2026-12-20: goal, approach, path `chore/usage-review-fixes`, and the paragraph in `docs/process.md` with the mechanics in the `/feature` skill: "Подтверждаю".
- 2026-12-20: the stops carried over from the earlier plans (an agent that stops twice without a result, a task not converging after two fix rounds, a main session above about 200k at a record) and commits at the usual points without offering first stay in the mode: "Оставляем эти точки"; the nine review findings fixed as recommended: "остальные 9 пунктов по рекомендации".
- 2026-12-20: re-review findings as recommended ("По рекомендации"): the `test-engineer` brief only says a "no scenario" requirement gets no test with an id, its detail tests stay the developer's; the other-checkout stop added to the process paragraph; the "Why" in `backend-dev.md` kept.
- 2026-12-20: the usage review's conclusions go into Cost and context of `.claude/README.md` on this branch: "Зачем целый запуск процесса для строки в ридми? Делаем тут".

## Handover

- Waiting for: the owner's acceptance of the final report (in the conversation)
- To read: `git diff origin/main`, this brief
- Documents changed: `docs/process.md` changed: Developer row of Roles widened; paragraph "A run without the usual gates" at the end of Stopping for the owner; `docs/plans/usage-review-fixes.md` added (this brief). Outside `docs/`: `.claude/README.md` (commit note), `.claude/skills/feature/SKILL.md` (the mode; Scenarios column; test brief), `.claude/skills/change/plan-template.md` (Scenarios column), `.claude/agents/backend-dev.md` (slice tests). No guide changed.
- State: T1–T4 done; review and re-review fixes applied, uncommitted; `verifier` docs PASS (check-docs, requirements tests 64/64, trace 388 of 388).
- Open questions: none.
- On approval: stage 7 (no guide passage, no decision, no roadmap item); commit on the owner's word; then `/pr`.
- On remarks: fix as the owner says, re-verify.

## Agents

| Agent | Model | Id |
|---|---|---|
