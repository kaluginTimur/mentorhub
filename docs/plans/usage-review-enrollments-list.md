# Workflow fixes from the usage review of enrollments-list

Branch: `chore/usage-review-enrollments-list`
Roadmap item: none

## Scope

**Goal.** Usage reviews rest on the real prices. Browser checks take less time, and their result can be trusted.

**Evidence.**
- `agent-usage.mjs` weighs a cache read at 0.1 of the input price for every model since its first version (578411e, 2026-10-17). The published price is 0.05 for Opus and Sonnet 5.5 and 5.6, and 0.1 for Haiku 5.5 (https://platform.claude.com/docs/en/about-claude/pricing, read 2026-12-27). A Haiku 5.5 request over 100k tokens costs five times as much per token.
- `enrollments-list`: three keyboard and focus runs of `manual-tester` took 56 minutes, 318 calls and 916 `playwright-cli` commands at about 2 s each. In the second, 60 of 130 requests were over 100k.
- Lost focus was fixed in parts there, in four `frontend-dev` runs, while GitHub issue #78 had described it since 2026-12-10; neither the plan nor the pull request names it.
- The interaction run found no confirmed defect of the change itself in the last six changes; the condition in `docs/process.md` for removing it is met.

**Approach.**
1. **Prices:** one table of weights per model, with the date it was checked; a model outside the table stops the script. `weighted` in the existing records is recomputed from their stored tokens. Figures in `.claude/README.md` are updated where the records allow it, the others marked as counted at the old weight. New records count Haiku requests over 100k at their price; old records lack that data. The `usage-review` skill says to check the table against the price page.
2. **Keyboard and focus steps in one script,** thrown away with the change: `playwright-cli run-code --filename`, kept in `.screens/<change>/<run>/` with its trace and output. Its evidence:
   - steps numbered as in the brief; each asserts that its state was reached (the dialog did open) before it judges, and gives `NOT RUN` otherwise; the output holds the expected and the actual focused element;
   - a control step in every run drops the focus to `body` on purpose and must give `FAIL`, or the whole run is void;
   - a Playwright trace (`tracing-start`, `tracing-stop`) records the presses and clicks independently of the script; the tester compares it with the steps.
3. **A defect that repeats:** search the open issues and list every place first, then one fix and one browser run.
4. **The interaction run** only for a new screen or a new way to present information (**Approving a look** in `docs/process.md`), otherwise on the owner's word. "On trial" goes.

Tried 2026-12-27 on a throwaway page: a traced `run-code --filename` script returned its results as JSON, and the `.trace` file, one JSON object per line, listed each `Page.keyboardPress` and focus read.

**Out:** a default of moving finds outside the goal to an issue (Decisions); the 150k threshold for a fresh agent, looked at again once the weights are right.

**Requirements.** Tooling and process documents only; the capabilities describe the product's behavior, none describes this and none should.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 Weights per model in `agent-usage.mjs` and `usage-summary.mjs`; the records recomputed | main session | done |
| T2 `.claude/README.md`: the figures of Cost and context; `usage-review` skill: the price check | main session | done |
| T3 Skill `browser`, `manual-tester.md`: the script and its evidence | main session | done |
| T4 `/feature` skill: a repeating defect; the numbered run as a script | main session | done |
| T5 The interaction run: `docs/process.md`, `/feature`, `/chore`, `.claude/README.md`, `README.md` where they say when it runs | main session | done |

## Partial work

## Decisions

- 2026-12-27: "да, начинай chore, interaction run только для новых экранов. скрипт для playwright должен иметь трассировку или ещё что-то, по чему можно будет понять, что скрипт был написан правильно и отработал правильно".
- 2026-12-27: the goal, the approach and the path: "подтверждаю". Finds outside the goal stay as they are: the coordinator proposes moving them, the owner usually has them fixed at once, as in `enrollments-list`: "это я настоял фиксить все находки сразу".
- 2026-12-27, on the nine review findings, with the issue variant of finding 8, and the `test-engineer` figure in `.claude/README.md`: "да, исправляй все девять и неточность в README".
- 2026-12-27, on the final report: "да, принимаю, коммить с этим сообщением".

## Handover

- Waiting for: `/pr`; the change is accepted and committed
- To read: this brief; `git diff origin/main` without `.claude/usage/` (only `weighted` changed there, and `surcharge` was added to two records of `enrollments-list.jsonl` from their transcripts)
- Documents changed: `docs/process.md` changed: the Manual tester row, the `chore/` path and **Interaction run** of stage 5 (a new screen or the owner's word; no longer on trial). No guide changed. Outside `docs/`: `.claude/README.md`, the skills `browser` (with the new template `focus-steps.js`), `feature`, `chore`, `usage-review`, `.claude/agents/manual-tester.md`, `.claude/scripts/usage-weights.mjs` (added), `agent-usage.mjs`, `usage-summary.mjs`
- State: T1 to T5 made, the stack stopped. `check-docs` and `check-path` pass. `usage-summary.mjs` agrees with an independent recount; an unknown model and a record that mixes weights stop the scripts
- Trial of T3, `manual-tester` on Haiku, 8 steps (`.screens/usage-review-enrollments-list/20261227-2014/`): 5 minutes, 35 calls, 0.24M, last context 68k, with the script run twice since its output was lost (fixed: the output goes to a file). Step 7 had a wrong expected element on purpose, and the tester reported FAIL and repeated it by hand; the control gave FAIL with `body`; the trace was compared. Weak spot: step 3 confirmed with a mouse click and the tester did not name it (the skill now does). Per step, 4.4 calls and 0.6 minutes, against 4.6 to 8 calls and 0.75 to 1.8 minutes in the three focus runs of enrollments-list: the gain is real but small on a short list, since looking at the screen first costs the same
- For the final report: the template `focus-steps.js` stays in the repository, though the owner was told that only a paragraph would; reason: the checks in it must not be written anew by each run. The Antigravity copy of `/feature` in `.agents/` was not changed; it has no interaction run. GitHub issue #78 is probably fixed by pull request #103, but the dialogs that close themselves after a refusal (its comment) were not checked. `guard-bash.mjs` also refuses a shell command that only writes text naming `playwright-cli` with a `$` or a backtick
- Open questions: none
- Verified: the re-review on Sonnet is clean, all nine fixed; `verifier` with scope `docs` passes
- Next: `/pr`; there is no roadmap item and no guide passage
- Recheck of the changed template, by the main session (`.screens/usage-review-enrollments-list/recheck/`): on a throwaway page one step per failure mode, all verdicts as expected; on the track page as the coordinator, steps 1, 2, 6 (one page) and 8 of the trial PASS, a dead key NOT RUN, a wrong expected element FAIL, the control FAIL with `body`
- Finding 1 was fixed on the key, not on the step as proposed: `press` takes the state its key leads to, which must not hold before it. Reason: a state that already held would still let a dead key pass
- On remarks: `/chore usage-review-enrollments-list`

### Review findings

`reviewer`, 2026-12-27: no blockers, 2 majors, 7 minors; each place was then read by the main session and is as described. The records were checked by a script: only `weighted` changed, plus the two `surcharge`. The owner had all nine fixed (Decisions).

1. [major] `focus-steps.js`, skill `browser`: a step that waits for no state gives `PASS` even when its key did nothing (step 6 of the trial). Fix: a required `reached` argument of `step`, awaited after `act`, without it `NOT RUN`; `waitForSelector` added to the `grep` of the trace.
2. [major] `usage-weights.mjs`, `weighRecord`: throws on a record that mixes models of different weights, or has an empty model, both of which `agent-usage.mjs` can write; one such record stops the whole summary. Fix: keep the stored `weighted` of a mixed record, with a printed note; 0 for a record with no model and no tokens.
3. [minor] `focus-steps.js`, `focused()`: compares the text only, so a menu item and a dialog button both named `End enrollment` are the same. Fix: compare the role too.
4. [minor] `focus-steps.js`: the `STEP` mark and `judge` are outside the `try`; an error there loses the verdicts of all steps. Fix: move them inside, `NOT RUN`.
5. [minor] skill `browser`: the `grep` misses `locator.press`, `mouse.click`, `dispatchEvent` and actions inside `evaluate`. Fix: add them; forbid acting through `evaluate`.
6. [minor] skill `usage-review`, lines 37 and 38: two figures at the old weight (0.6–2.3M of `ui-designer`, 0.78M of enrollment-mentors). Fix: recount from the records.
7. [minor] `usage-summary.mjs`: does not say that old Haiku records with long prompts are undercounted. Fix: a printed note; the comment about recounting says that `surcharge` is a stored amount.
8. [minor] `/feature`, A defect that repeats: conflicts with `docs/process.md` line 35 (a bug found during other work becomes an issue and is not fixed in that change). Fix: places the change does not touch go to the issue unless the owner decides otherwise.
9. [minor] `docs/process.md` line 37: names only a new screen; line 88 and `/chore` also a new way to present information. Fix: the same condition.

Also to settle in the fix round: the `test-engineer` range in `.claude/README.md` leaves out enrollments (0.32M) without saying so.

## Agents

| Agent | Model | Id |
|---|---|---|
| manual-tester | haiku | a36cf83426d507966 (trial of T3, done) |
| reviewer | default | a19b58e4826e75806 (review, done) |
| reviewer | sonnet | a2cf723f4abac824f (re-review, done) |
| verifier | default | ae0b4ec2fea252f54 (done) |
