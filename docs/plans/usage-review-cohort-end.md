# Workflow changes from the cohort-end usage review

Branch: `chore/usage-review-cohort-end`
Roadmap item: none

## Scope

Goal: take false signals out of the usage reviews (the per-line figure of small features inflated by fixed costs; tool runs counted as dependency inspections) and settle the conclusions that have held over several changes.

Approach, confirmed at the path gate:

1. **Fixed costs in comparisons:** `.claude/skills/usage-review/SKILL.md` section 2: below about 2k inserted lines the Opus per line is inflated by the fixed part (the coordinator's 166–281 calls, spec about 0.8M, review about 1.3M); compare such features per scenario or without the spec phase. Evidence: invitation-links (1,281 lines, 1.82k per line), track-mentor-students (1,221, 3.78k), cohort-end (1,782, 2.59k), against 1.12–1.84k for the larger features at `medium`.
2. **No inspection for running a dependency as a tool:** `.claude/scripts/agent-usage.mjs` and `.claude/hooks/dependency-reads.mjs` do not count loading a library from `node_modules` into a page (`addScriptTag({path: …node_modules…})`). Both use `inspectsDependency` in `.claude/hooks/lib.mjs`, so the change is there; `ls node_modules | grep …` was never counted (the pattern needs `node_modules/`). Evidence: cohort-end's `manual-tester` had 5 inspections, all running axe-core.
3. **Cost and context figures:** `.claude/README.md`: enrollment-end (54%) and cohort-end (52%) added to the coordinator's Opus share, and the fixed-cost conclusion.
4. **End the `test-engineer` Sonnet trial:** the README row becomes a rule with its evidence from the seven compared features since tracks; the signal `/usage-review` watches is test gaps found by the review (cohort-end: 3 of 5 findings); the `test-engineer` row of section 1 of the skill checks that signal instead of judging a trial.

5. **Figures from a script:** `.claude/scripts/usage-summary.mjs` prints the figures of `/usage-review` from the records, per change, per agent type and as ranges with the change at each end; the skill says every figure is quoted from it. Evidence: the cohort-end review quoted "166–281 coordinator calls" from memory where the records say 94–316, and built a wrong conclusion on it.

Out: the Bombadil update (its own branch, `chore/bombadil-0.8.1`).

No requirement describes what changes, and none should: the process, skills, scripts and hooks.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. Fixed costs in the usage-review skill | coordinator | done |
| 2. Inspections: no count for running a dependency as a tool | coordinator | done |
| 3. Cost and context figures | coordinator | done |
| 4. End the `test-engineer` Sonnet trial | coordinator | done |
| 5. Figures from a script | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-12-13: All quality-neutral proposals of the cohort-end usage review taken, and the `test-engineer` Sonnet trial ended ("давай все рекомендации без риска для качества плюс завершим пробный период test-engineer на Sonnet").
- 2026-12-13: Path chore, two branches: this one and `chore/bombadil-0.8.1`, where the dev server is tried again ("подтверждаю, две ветки, dev-сервер пробуем вернуть").
- 2026-12-13: Usage figures come from the scripts' counts, and that is a project rule, not a memory of the agent ("вызовы считаются детерменировано скриптом? тогда ты должен использовать подсчёты скрипта для выводов"; "зачем ты записываешь это в память? это проектная правка"). Review round 1 fixed as recommended: the fixed-cost conclusion dropped from the README, the skill keeps the rule without figures; `SCRIPT_INJECTION` left as it is.
- 2026-12-13: All five re-review findings of `usage-summary.mjs` fixed, the allow rule in `.claude/settings.json` included ("да, исправляй все пять").

## Handover

- Waiting for: the owner's acceptance.
- To read: this brief; `git diff origin/main` and the untracked `.claude/scripts/usage-summary.mjs`.
- Documents changed: this brief (added). Outside `docs/`: `.claude/README.md` (Cost and context intro: coordinator share with enrollment-end and cohort-end; the `test-engineer` row no longer a trial; Recording usage: `inspections` exclusion of `addScriptTag`, `usage-summary.mjs`), `.claude/skills/usage-review/SKILL.md` (figures quoted from `usage-summary.mjs`; section 1 `test-engineer` row; section 2 small features per line without spec), `.claude/hooks/lib.mjs` (`inspectsDependency` ignores `addScriptTag({path: …})`), `.claude/scripts/usage-summary.mjs` (added), `.claude/settings.json` (allow rules for `usage-summary.mjs`).
- State: tasks 1–5 done; review round 1 fixed and re-reviewed (Sonnet): resolved; the five re-review minors of `usage-summary.mjs` fixed (nested agents rolled up into their type's "with nested" columns, Opus per line without spec, "no record for" instead of a crash, Haiku named, allow rules), no further re-review. The script runs on every record (exit 0); check-docs PASS after the last fix; `verifier` (docs) PASS before it. Uncommitted.
- Open questions: none.
- On approval: commit if the owner asks, then `/pr`; then `chore/bombadil-0.8.1` through `/change`.
- On remarks: `/chore usage-review-cohort-end`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| reviewer | (definition) | a3fea768c75e3b732 | — |
| verifier | (definition) | a8f85ddd977b72838 | — |
| reviewer (re-review) | sonnet | a9ab20dca2c464b4a | — |
| verifier | (definition) | ae508e243373ced36 | — |
