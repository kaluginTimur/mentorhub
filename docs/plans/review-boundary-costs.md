# Review boundary costs

Branch: `chore/review-boundary-costs`
Roadmap item: none

## Scope

**Goal.** The quality-neutral proposals of the cohort-mentors usage review (2026-11-28): the coordinator does not re-read the whole implementation history during review, the plan's last state survives in git for `/usage-review`, `frontend-dev` does not read dependency sources itself, and the check "custom UI where Spartan or `shared/` has one" comes with the final review instead of the owner's question and a separate agent.

**Approach (confirmed).**

1. `.claude/skills/feature/SKILL.md`: at the plan gate and at the acceptance of the screens before review, the coordinator writes the handover and recommends `/clear` when its context is above about 100k. Not a lower threshold of `coordinator-context.mjs`: the hook does not know the phase.
2. The same skill, at acceptance: the work is committed with the plan and its current handover first; deleting the plan and the rest of stage 8 come in the next commit.
3. A hook in `frontend-dev` and `backend-dev`: a read of `node_modules`, `~/.m2`, `javap`, `jar tf`, `unzip -l` reminds the agent, once, to ask `api-lookup`. Running `node_modules/.bin` is not caught. A reminder, not a block: built as `PostToolUse`, like `context-budget.mjs`, so the first read still reaches the agent's context.
4. `.claude/agents/reviewer.md`: an explicit check of a frontend diff for a new component or markup where Spartan Helm or `shared/` already has one (`docs/development/frontend.md`, Map).
5. `.claude/README.md` Cost and context: the rows with this review's evidence.

**In:** `.claude/` (skill, agents, a hook, README). **Out:** `docs/process.md` unless a rule there needs it; the quality-risking proposals.

**Requirements:** none describes the workflow's tooling, and none should (searched: `docs/process.md` stages 7 and 8, `.claude/`).

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. The four edits and the README rows | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-11-28: "давай в работу все qulity-neutral предложения" (take all the quality-neutral proposals into work).
- 2026-11-28: "подтверждаю, по твоим рекомендациям, запускай /chore" (confirmed as recommended: path `chore/review-boundary-costs`, the hook reminds and does not block, `/clear` recommended above about 100k).
- 2026-11-28: "принимаю, коммить" (accepted; commit).

## Handover

- Waiting for: `/pr`. The owner accepted the change and it is committed; stage 8 adds nothing (no guide rule, no decision, no roadmap item).
- To read: this brief; `git diff origin/main`.
- Documents changed: added this brief. Changed `.claude/README.md` (hook row, Cost and context rows, `--record` and `inspections` wording), `.claude/agents/backend-dev.md`, `.claude/agents/frontend-dev.md` (the hook and the line that its message is legitimate), `.claude/agents/reviewer.md` (the Spartan and `shared/` check), `.claude/hooks/lib.mjs` (the shared detector), `.claude/scripts/agent-usage.mjs` (uses it; prints the main session's context on `--record`), `.claude/skills/feature/SKILL.md` (`/clear` at the two phase stops, the plan commit before stage 8); added `.claude/hooks/dependency-reads.mjs`. No guide changed.
- State: review NON-BLOCKING (1 major, 6 minor), all seven fixed in one round; re-review on Sonnet CLEAN; verification docs PASS (check-docs, requirements tests 64/64, trace 312/312).
- Open questions: none.
- Next: `/pr`.
- On remarks: `/chore review-boundary-costs`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| reviewer | opus | acb594b4eb4ea5bf8 | n/a |
| verifier | sonnet | ae7b344bba1577b97 | n/a |
| reviewer (re-review) | sonnet | a63f9cafd82d2a061 | n/a |
| verifier | sonnet | aa7b9c5860e787139 | n/a |
