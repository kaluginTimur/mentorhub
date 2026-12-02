# Roadmap: guards of the agent workflow

Branch: `chore/roadmap-agent-guards`
Roadmap item: none

## Scope

Goal: record three gaps of the agent workflow as roadmap ideas, so that they are not lost. Nothing notices an agent that circles within its context budget; only the briefs keep agents that run in parallel out of each other's files; and the coordinator's context is checked only when the main session stops, not during one long turn.

Approach: three lines in **Ideas** of `docs/roadmap.md`, where the items about `.claude/hooks/` already are:

- a no-progress detector for agents;
- write boundaries per role, enforced by a hook as `ui-designer` is held to `.screens/`;
- a reminder to the coordinator during a turn, as `context-budget.mjs` does for subagents, rather than a hard stop at a threshold: a stop in the middle of a turn loses the handover and any delegation under way, and the threshold is the cost of going on, not a lack of room.

In: the roadmap lines. Out: implementing any of them; each becomes a change of its own.

Requirements: none describes what changes and none should. The items are about the development workflow (`.claude/`), not the behavior of the system; no capability of `docs/requirements/` is touched.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 Add the three ideas to `docs/roadmap.md` | main session | done |

## Partial work

## Decisions

- 2026-12-02: the no-progress detector and write boundaries per role go to the roadmap, not into a change now.
- 2026-12-02: a third idea, the in-turn reminder to the coordinator, is added; a hard stop at a threshold is not.
- 2026-12-02: a separate branch from `origin/main`, not `chore/roadmap-mentor-filter`; the proposed wording of the items is accepted.
- 2026-12-02: review findings 1-3: "по рекомендациям" (fix all three as recommended).

## Handover

- Waiting for: the owner's acceptance of the change.
- To read: this brief, `docs/roadmap.md` (Ideas, the last three items).
- Documents changed: `docs/roadmap.md` changed: three ideas added to Ideas (no-progress detector, write boundaries per role, the coordinator's context during a turn). `docs/plans/roadmap-agent-guards.md` added (this brief).
- State: T1 done, review findings 1-3 fixed as recommended, uncommitted. `assessment.xlsx` and its `Zone.Identifier` are unrelated untracked files, kept out of the commit.
- Open questions: none.
- On approval: commit if the owner asks, then `/pr`.
- On remarks: `/chore roadmap-agent-guards`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
