# Bombadil 0.8.1, and interaction runs on the dev server

Branch: `chore/bombadil-0.8.1`
Roadmap item: none

## Scope

Goal: faster and simpler interaction runs (`npm run bombadil`, run by `manual-tester` on the screens a change reaches). With Bombadil 0.8.0 every call builds the development configuration and serves it on :4300, because the dev server's modules broke Bombadil's instrumentation (antithesishq/bombadil#500). 0.8.1 (2026-12-04) closes #500 (fix #503, "globalThis in the prelude") and fixes about twenty browser issues.

Approach, confirmed at the path gate:

1. Update `@antithesishq/bombadil` from 0.8.0 to 0.8.1.
2. Check that #500 no longer reproduces on MentorHub: run Bombadil against the dev server that `scripts/stack.mjs` brings up, on a few screens.
3. If it works: `frontend/scripts/bombadil.mjs` drops its own build and the server on :4300 and runs against the stack's dev server; `README.md` (Interaction runs), `.claude/agents/manual-tester.md` and the runner's time estimate follow. Removing :4300 from `infra/keycloak/mentorhub-realm.json` and `docs/development/frontend.md` is decided separately after the check.
4. If it does not: only the version is updated, and the runner's comment records why the separate build stays.

Out: the usage-review changes (`chore/usage-review-cohort-end`, PR #81).

No requirement describes what changes, and none should: test tooling.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. Update Bombadil to 0.8.1 | coordinator | done |
| 2. Check the dev server under 0.8.1 (checkpoint) | coordinator | done |
| 3. The runner's header: #500 fixed, why the build stays | coordinator | done |
| 4. A short interaction run as a check of 0.8.1 | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-12-13: Path chore on `chore/bombadil-0.8.1`: update to 0.8.1 and try the dev server again, falling back to the version update alone if #500 still reproduces ("подтверждаю"). Removing :4300 from the Keycloak realm is decided after the check.
- 2026-12-13: The runner keeps its own build (module graph, coverage, API error log); the change is the version update, the header's correction and a check run; the :4300 question falls away ("давай, как рекомендуешь").
- 2026-12-13: Both review minors fixed, the header naming the module graph as the reason the build stays (the dev server's source maps and proxy could be used with rework, but the build is made anyway); the account menu violation goes to a GitHub issue, outside this branch (#82); commit ("да").

## Handover

- Waiting for: `/pr`.
- To read: this brief; `git log origin/main..HEAD`.
- Documents changed: this brief (added). Outside `docs/`: `frontend/package.json`, `frontend/package-lock.json` (Bombadil 0.8.1), `frontend/scripts/bombadil.mjs` (header: why the runner keeps its own build; #500 fixed in 0.8.1).
- State: tasks 1–4 done; review non-blocking, both minors fixed; `verifier` frontend and docs PASS before the comment-only fix (Prettier and `node --check` pass after it). Check run on 0.8.1: 2 runs on `/profile`, one violation in code outside this branch, issue #82. Committed.
- Open questions: none.
- On approval: `/pr`.
- On remarks: `/chore bombadil-0.8.1`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| reviewer | (definition) | a7afa2c428a859e11 | — |
| verifier | (definition) | a73a42eb66c31f7ba | — |
