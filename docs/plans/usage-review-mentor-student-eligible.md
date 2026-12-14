# Workflow changes from the mentor-student-eligible usage review

Branch: `chore/usage-review-mentor-student-eligible`
Roadmap item: none

## Scope

Confirmed by the owner at the path gate on 2026-12-15.

**Goal.** Decisions in the process and later usage reviews rest on right numbers, not on false hits and "not recorded".

**Approach.**

1. `.claude/hooks/lib.mjs`: excluding `node_modules` from a search (`-not -path '*/node_modules/*'`) is not a dependency inspection. One place serves the `inspections` count and the reminder to the developers. Found in 8 of 471 counted calls.
2. `agent-usage.mjs --record` prints each agent's id and last context size, `/feature` takes the size from there, and the Context column leaves the templates of the plan and the brief. The size comes in a notification that can arrive after the plan is written, and the plan of mentor-student-eligible said "not recorded" for all six agents of its first session; an agent is continued only in its own session, so the plan need not keep it.
3. `.claude/README.md`, Cost and context: mentor-student-eligible joins the changes where the coordinator takes 42–91% of the Opus (65%), and the average context of a review session after `/clear` becomes 67–85k.

**Out.** The claude.ai connectors, the rule about `/clear`, and what `reviewer` reads stay as they are.

**Requirements.** None describes the workflow's tooling, and none should: the system's behavior does not change.

**Order.** Pull request #84 is merged first: it holds the record the new figures come from.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 Exclusions are not inspections | coordinator | done |
| T2 Sizes from the record, no Context column | coordinator | done |
| T3 Figures in Cost and context | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-12-15: The claude.ai connectors stay: "оставляем как есть, оформи нейтральные предложения через /chore".
- 2026-12-15: The goal, the approach and the path, with the Context column removed: "подтверждаю, колонку Context убираем".
- 2026-12-15: Both minors of the review fixed, and the commit: "да, исправь оба замечания и коммить".

## Handover

- Waiting for: the owner's word to open the pull request, after #84 is merged.
- To read: this brief.
- Documents changed: none in `docs/` except this brief, and no guide passage.
- State: T1 to T3 done and committed, with both minors of the review fixed (no blockers, no majors; no re-review, the fixes are one line each). `verifier`, scope docs, passed before the fixes; after them the examples of the pattern and `check-docs` passed again.
- Open questions: none.
- On approval: `/pr`, which takes the decisions from here and deletes this brief.
- On remarks: `/chore usage-review-mentor-student-eligible`.

## Agents

| Agent | Model | Id |
|---|---|---|
| reviewer | as defined | aa90dd0f15c03cc64 |
| verifier | as defined | a588edab92647e566 |
