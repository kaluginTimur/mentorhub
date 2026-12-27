# Claude Code workflow

How this repository is set up for working with Claude Code: who does what, the commands, the guardrails, and what a new developer needs. The process itself, whatever the client, is in `docs/process.md`; this file maps it to Claude Code.

## Roles

The main session is the designer and the coordinator. Code and tests are written by subagents, each with its own context and a fixed job. Their definitions are in `agents/`. Subagents cannot ask you questions directly: they stop with a report, the main session shows it to you and passes your answer back to the same agent. The `permissionMode: acceptEdits` of `backend-dev`, `frontend-dev`, `test-engineer` and `ui-designer` applies only in Manual mode; in `auto` mode the classifier reviews subagent actions like any others and ignores that field.

## Flow

```
/change <request>   every change starts here, and the main session starts it itself: the goal, the approach and the path
                    ── path gate: you confirm all three in one answer ──
                    branch with the path's prefix, and the path's first document; then one of:

explore/  /explore <topic>   notes in docs/explorations/<topic>.md; the idea becomes items in docs/roadmap.md, no requirements
fix/      a bug: test-engineer's red test with the scenario id, the fix, reviewer, verifier ── you accept ──
          led by /change; a brief docs/plans/<change>.md from your first decision or stop on
change/   a small change of behavior, from its brief: the requirement ── you approve it ── then as a bug; led by /change
chore/    /chore <change>    a change outside the requirements, from its brief docs/plans/<change>.md:
                    the work, reviewer, verifier ── you accept ── finish as stage 7
feature/  /spec <change>     main session + you: the plan docs/plans/<change>.md, edits in docs/requirements/
                    reviewer checks the changed requirements
                    ── requirements gate: you read them in full ──
/feature <change>   plan and design; a new screen: sketches on a canvas when the layout is unclear ── you choose ──
                    frontend-dev: its prototype on real components, on a dev-only route ── you approve the look ──
                    backend-dev: contract and migration
                    ── plan gate: you read the plan and the diff ──
  test-engineer     red tests with ids → commit of requirements, contract, plan, prototype and tests, if you agree
  backend-dev       tasks of the plan, tests go green ── you check the backend ──
  frontend-dev      tasks of the plan, after the sample data of their screens, which it looks at itself
  manual-tester     the changed screens as their personas, and the manual checks; for a new screen, or on
                    your word, then the interaction run (Bombadil) → you read its reports ──
                    frontend-dev fixes what you choose → manual-tester re-checks once ── you look at the screens ──
                    frontend-dev fixes your own remarks → you check them (a regression run only on your word)
                    the list of details from both → you decide
  reviewer on the whole change → you decide what to fix → one fix round → re-review
  verifier → summary, proposed commit message → you accept
  finish: durable "how" to decisions and guides; the plan and the roadmap item are deleted
/pr                 description from the changes and the final report → you approve → push, pull request

At any time:
/decision <title>   record or change an architecture decision
/usage-review       compare the recorded token usage of changes
```

The main session starts `/change` itself, and `/explore`, `/spec` and `/chore` once you confirmed the path; `/feature`, `/pr` and the rest only you start. A skill that finds its change on the wrong path stops and returns to `/change`, which proposes what happens to the work already made (**When the path turns out wrong** in `docs/process.md`).

Before every stop for you, `/spec` and `/feature` write a handover into the plan (**Stopping for the owner** in `docs/process.md`) and record the usage, and `/chore` writes one into the brief, as `/change` does for a bug and a small change of behavior, so you can answer in the same session or run `/clear` first and then the command the handover names. Do that rather than `/compact`, and when Claude Code offers to resume an old session from a summary, start fresh from the plan or the brief instead.

You review diffs in your IDE; nothing is committed or pushed unless you agree (a run of `/feature` without the usual gates commits at the usual points without offering first, and the permission prompt still asks). Do not switch branches while agents are running: background agents write to the same working tree.

Nothing is committed on the default branch, so every change ends with `/pr`, an edit of the roadmap too. `/pr` runs `node scripts/check-path.mjs`, which fails when the branch's prefix names no path or the diff holds what that path does not change: a requirement on a `chore/` or `fix/` branch, the contract outside `feature/`, a migration outside `feature/` and `chore/`, a file outside `docs/` on `explore/`.

## Guardrails

Hooks run in the main session and in every subagent. If a blocked action is really needed, run it yourself with the `!` prefix in the prompt: Claude Code runs that line for you, outside the model's tools, and the model has no way to type into your prompt. Inside the model's Bash tool a leading `!` is ordinary shell negation (`! cmd` still runs `cmd`), and hooks and deny rules still apply to it.

An action passes these layers in order:

1. **Hooks and deny/ask rules**, in every permission mode. They are deterministic but check the command text, so they stop mistakes, not a deliberate workaround: a wrapped command (`bash -c '...'`, a subprocess call) is still caught by the hook because the destructive text is in it, an obfuscated one (a decoded script piped into `sh`) is not.
2. **Allow rules** run without a further check, and so do reads; in `auto` mode, also file edits inside the repository except protected paths such as `.git` and `.claude`.
3. **Everything else** is decided by the permission mode:
   - `auto`, the default for interactive sessions since Claude Code 2.1.283: a separate classifier model reviews the action. By default it blocks discarding uncommitted work, force pushes, running downloaded or decoded code and similar actions. After 3 blocks in a row or 20 in a session it pauses and Claude Code asks you instead. This is a model's judgment, not a rule.
   - `default` (Manual): Claude Code asks you.
   - `bypassPermissions`: nothing checks it.

What must hold regardless of mode belongs in a hook or a deny/ask rule.

| Hook | Blocks or reports |
|---|---|
| `guard-files.mjs` | Edits to generated code (`frontend/src/app/core/api/`, `backend/target/`), to migrations in main, and to any committed file while on the default branch |
| `guard-bash.mjs` | What a prefix rule cannot express: `docker compose down -v`, `docker system prune --volumes`, `flyway clean`, destructive SQL in any case, `git reset --hard`, force push, `git clean -f`, discarding all changes, `git pull --rebase`, amend, deleting branches (flags in any position), mutating migrations in main, `git commit` on the default branch, when a command runs `git` directly (not through `bash -c`, `sudo`, `env` or a subshell, and not when the same command runs `git checkout` or `git switch`: the hook cannot see the branch it commits on; `git commit` always asks you anyway); polling loops around `sleep`, and builds, tests or servers in `run_in_background`, each with what to do instead (`scripts/stack.mjs`, the Bash timeout) |
| `guard-designer-files.mjs` | Writes of `ui-designer` outside `.screens/`, and a mockup that loads or navigates to anything: a URL other than `#...`, `data:`, `mailto:` or `tel:`, a frame, a request or navigation from a script (in its definition) |
| `guard-designer-bash.mjs` | Any command of `ui-designer` other than `cd` to `frontend/`, `mkdir -p` of its shots folder, `scripts/mockup-contrast.mjs` on a mockup and the commands of the mockup session, with screenshots only into that folder (in its definition) |
| `dependency-reads.mjs` | Reminds `backend-dev` and `frontend-dev`, once, to ask `api-lookup` after a call that read a dependency's artifacts (in their definitions; Cost and context) |
| `coordinator-context.mjs` | At a stop of the main session above about 200k while a plan or brief exists, gives the session one more turn to tell you the context size and whether `/clear` is safe now, or what must happen first (Cost and context) |

A hook is added only for an error that is silent (build and tests miss it), irreversible, a project policy, or a cost rule from Cost and context. Local machine quirks and compiler errors are not hook material.

Permissions in `settings.json`: the verification commands run without prompts, so the commands in the `bash` blocks of the guides' Verification sections and of `agents/api-lookup.md` must each match an allow rule, and a changed command changes its rule too (`scripts/check-docs.mjs` fails otherwise); `git commit`, `git push` and `docker compose down` always ask; reading `.env` files is denied. Destructive commands with a fixed prefix (`docker volume rm`/`prune`, `dropdb`, `git rebase`, `git filter-branch`, `git stash drop`/`clear`, `git reflog expire`, `git update-ref -d`) are denied there too: they need no code and hold even when a hook cannot run. Prefix rules only match the command as written, so everything that depends on flags or content stays in `guard-bash.mjs`.

## Cost and context

Every tool call re-sends the agent's whole context; prompt caching makes the re-read cheap (0.05× the input price for Opus and Sonnet 5.5 and 5.6, 0.1× for Haiku 5.5) but not free, and an expired cache is written again at full size. The rules below come from measuring the first full `/feature` run (identity foundation), where `backend-dev` took about half of the Opus usage, the coordinator a third and the reviewers the rest. Since the 1-hour cache and fresh agents the coordinator is the largest Opus share: 41–90% in invitation-links, invitation-emails, agents-look-at-screens, observer-role-removed, tracks, enrollment-mentors, track-mentors, track-mentor-students, cohorts, cohort-mentors, enrollment-end, cohort-end, mentor-student-eligible, access-lifecycle, who-has-signed-in, student-before-sign-in and enrollments-list. Not in mentors-leave-track-records: `backend-dev` took 46% (1.58M) and the coordinator 31%, though the coordinator's own usage (1.06M) matched access-lifecycle's (1.08M). Nor in students-before-sign-in, run without the usual gates: `backend-dev` took 48% (2.34M) and the coordinator 37% (1.80M).

**The weights changed on 2026-12-27.** Until then a cache read counted 0.1 for every model, twice its price for Opus and Sonnet. The records, the paragraph above and the baseline below are counted again; the weighted figures (M, k of cost, their shares) in the Why column of the rules older than that are not, since many cover a part of a session no record holds. They overstate the work of agents with a long context: compare them only with each other. Tokens of context and call counts are not affected.

| Rule | Why |
|---|---|
| `backend-dev`, `frontend-dev` and `ui-designer` use the 1-hour cache (`experimental.cacheTtl` in their definitions) | Subagents default to a 5-minute cache, and every review pause (7–38 minutes) expired it: each resume rewrote the agent's whole history, up to about 390k tokens. That was 38% of `backend-dev`'s cost; replayed with the 1-hour cache, it costs 29% less. |
| The other agents keep the 5-minute cache | They run once without pauses; the 1-hour cache only raises their write price (about +20% for `reviewer`). `test-engineer` does rebuild after pauses, but less than the 1-hour price would add: its rebuilds cost 0.13M in tracks and 0.10M in enrollment-mentors, the 1-hour cache would have added 0.43M and 0.29M. Checked again at the prices of 2026-12-27 on the 15 changes with it on Sonnet: 0.05–0.32M added against at most 0.09M saved. |
| An agent is continued only while its cache is warm; small work on a cold one goes to a fresh agent (`/feature`) | Enrollment-mentors: `backend-dev` continued for a three-call review fix after 2h16m rewrote 126k, 0.28M. `agent-usage.mjs` counted no rebuild there until it learned to look at the call before a record's window. |
| The owner approves a look on the components that ship: an existing element is redrawn in place, a new screen gets a prototype on a dev-only route, sketched first when the layout is unclear (**Approving a look** in `docs/process.md`); on trial, and `ui-designer`'s HTML mockups rest meanwhile | Cohorts: 5 mockup rounds, then 4 fix rounds for differences from the mockup, states it did not show and taste on the live screen; `ui-designer` took 0.6–2.3M per change with a mockup. A trial on the rows of two lists (December 2026, not merged): no fix after the approval and no difference from the prototype, but 2.14M for its size. |
| A round on a look is one chained browser call with two to four screenshots; no copy of the current look, no fake `Api`, no stand-in for a component that exists, no second comparison after the connection | The same trial: 54% went into the browser, one step per call at 11–24k each; about 1400 lines of route, made-up data and copies for a restyle; a round of 801k that replaced a stand-in; 275k on comparing the page with the prototype it was built from. |
| Until `ui-prototypes` (December 2026): a screen with a real layout choice gets a mockup by `ui-designer` (Sonnet) at the plan stage, before the tests rely on it | Enrollment-mentors: the mentors of the track page were built in two layouts before a mockup settled the third; `frontend-dev` took 1.89M and `manual-tester` 0.78M, while the mockup cost the coordinator one call. The red tests had fixed the first layout's texts, and its rework led to markup bent to keep a test green. Track-mentor-students: with a mockup, `frontend-dev` took 46 calls and the screen runs 0.64M. |
| The coordinator relays mockup remarks in the owner's words and does not open the mockup during rounds; `ui-designer` keeps the rounds in the mockup's notes, the plan only the approved variant; `ui-designer` measures contrast itself with `scripts/mockup-contrast.mjs`, and every `general-purpose` agent gets an explicit `model` | Track-mentor-students: eight rounds took the coordinator 101 calls in two plan sessions (about 1.6M, a third of the change's Opus), translating remarks, measuring contrast and looking for a change the owner did not see; a review of the mockup started as `general-purpose` without a model ran on Opus (274k). |
| A screen run compares the built screen with the approved mockup, state by state at the same width and theme, and names every difference; it opens the mockup in its own `playwright-cli` session with `file:` allowed, by an allow rule in `settings.json` that covers only that command, and `guard-bash.mjs` refuses any other `file:` access and lets that session only look at the page, with known options and output only into `.screens/` | Track-mentor-students: the first screen run (0.24M) judged plausibility only, and the owner found three differences from the mockup on a screenshot; their fix and re-check took `frontend-dev` and another run (0.2M) and one more stop. `playwright-cli` blocks `file:` by default; the owner did not want to be asked each time a mockup is opened. An allow rule cannot keep that session from a `goto` to any file or site (`playwright-cli *` matches it), which would bypass the `Read` deny rules for `.env` and open a way out. |
| `ui-designer` opens its own mockup in the mockup session and looks at its screenshots before every report; its shell runs only that session, and its mockups load and navigate to nothing | Cohort-mentors: a script error left the mockup without a single screen, and the owner was the first to open it; the fit of rows and widths was estimated. The designer writes the page it opens in a session that can read local files, so a page that navigates or fetches could open a `.env` the `Read` deny rules keep from it; the content check closes the plain ways, not an obfuscated script. |
| Agents bring up the stack only with `scripts/stack.mjs`, never wait in a loop, and never run a build, a test or a server in the background (`guard-bash.mjs`); the coordinator runs one backend build at a time | Enrollment-mentors: `backend-dev` waited about 20 minutes in a `pgrep -f` loop that matched its own shell, and `frontend-dev` waited on a dev server that had failed to compile; two backend builds at once broke each other's tests through the shared `backend/target`. |
| A context budget of about 250k for `backend-dev`, `frontend-dev`, `test-engineer` and `ui-designer`: a `PostToolUse` hook in their definitions (`.claude/hooks/context-budget.mjs`) tells the agent to finish its step and stop with a PARTIAL report and a handover (the designer's goes into its mockup's Rounds block), and a fresh agent continues. Between tasks, a fresh agent above about 150k; one task per brief. Past 150k the same hook tells the agent, once, to say so at the top of its report | About half of a long-running agent's context is earlier reasoning; every call re-reads it. A check between briefs alone did not hold: in the sample center, T4 and T6 in one brief took one agent to 194k. The hook acts within the agent's turn, after each tool result, but cannot interrupt a running tool; agents follow it only because their definitions say it is legitimate, since a message after a tool result otherwise reads as an injection. Track-mentor-students: the handover said the next `frontend-dev` should be fresh at 160k, and the coordinator still continued it; the line in the report puts the size where the coordinator reads. Enrollment-end: one `ui-designer` took three rounds of mockups to 325k, 80 calls at an average 165k (2.26M Sonnet). |
| Contract and migration are one checkpoint | Two small steps, one pause and one resume instead of two. |
| A handover in the plan before every stop for you, `/clear` instead of `/compact`, idle compaction off (`settings.json`) | The coordinator re-read an average 178k context on 143 calls, and a review that outlasts the cache writes the whole history again. The plan restores a new session exactly; a compaction summary is lossy, and idle compaction would compact during a long review. |
| All review findings at once, one fix round, re-reviews on Sonnet limited to the previous findings and the fix diff | Each full review is 70–200k tokens on Opus; the frontend took four. |
| Area guides are not read twice | `backend/CLAUDE.md` and `frontend/CLAUDE.md` already load them. |
| `/spec` proposes splitting large features | A large task's own work, such as identity foundation's step 3 (+140k), is not reduced by any rule above. |
| In a cloud session, `/feature` checks an agent's transcript folder before continuing it, and starts a fresh one otherwise | After a `/clear` there, an agent started meanwhile and later continued ran as `general-purpose`: without its model and 1-hour cache (invitation-emails: `frontend-dev` on Opus, two whole-cache rewrites). |
| Subagents without a tool to start agents (cloud sessions) ask their `api-lookup` questions in the report | The coordinator asks `api-lookup`; probing APIs by compiling costs the implementation agent's context. |
| Manual browser checks run on Haiku (`manual-tester` with `model: haiku`), the keyboard and focus steps among them as one traced script (the skill `browser`), and `/pr` does not watch a green pull request | A clear test case needs no stronger model (invitation-emails AC-19 ran on inherited Opus, 0.42M). Enrollments-list: three focus runs, one `playwright-cli` process per key press, took 56 minutes, 318 calls and 916 commands at about 2 s each; one of them reached 183k, and Haiku costs five times as much on a prompt over 100k. And every pull request event wakes the session and re-reads its whole context. |
| `/spec` records its own `spec` phase | Otherwise its work lands in the next phase's record (invitation-emails: about 1M). |
| Fixes of the owner's own remarks on the screens get no `manual-tester` run; after a substantial round (several screens, a shared component or shared styles) the coordinator offers a regression run, and the owner decides | Cohorts: three re-check runs after the owner's rounds cost about 1M (Sonnet), half the change's tester cost, while the owner re-checks what they named faster themselves. |
| A `Stop` hook (`.claude/hooks/coordinator-context.mjs`) hands the session one more turn at a stop above about 200k, while a plan or brief exists, and the session tells you the context size and whether `/clear` is safe now (the handover current, no agent running) or what must happen first; the handover is overwritten with the state now, not appended to | Enrollment-mentors: the first version showed you a `systemMessage`, which went unnoticed among the session's own messages and skipped stops with agents running; one session went from plan to review at an average 181k in implementation and 276k in review. Tracks: the implementation session went on through about ten stops, 150 calls at an average 235k (3.95M, 35% of the feature's Opus), where the session after `/clear` averaged 68k. Its plan reached 36 KB with a handover line per manual-test batch, and every fresh agent reads the plan. Since the hook: the coordinator averaged 89k in track-mentors, 125k in track-mentor-students and 122k in cohorts, against 162–164k in tracks and enrollment-mentors. One session ended above 202k: in cohorts the owner went on at 205–223k after the session said `/clear` was safe. |
| Every agent pins `effort: medium` in its definition | Without it a subagent on the session's model inherits the session's effort, and one on another model runs at that model's default: tracks ran every agent at `high`; observer-role-removed ran its Opus agents at `medium` with the session and its Sonnet agents at `high`. Effort changes thinking, output, calls and context alike. |
| `test-engineer` runs on Sonnet | On Opus it took 19% of tracks' Opus (2.10M, at `high`) and 14% of observer-role-removed's (0.22M, at `medium`), and its one weak test set (TRK-5.4, which passed without the lock it tested) was written on Opus. On Sonnet, in the seven features from enrollment-mentors to cohort-end: 0.56–1.36M Sonnet, and no usage review of them found a reason to return to Opus; in cohort-end no red test failed on compilation, the tests that passed before the code were reported as guards, and one wrong test (COH-9.6 read as a role without the permission) was fixed under **Tests** in `docs/process.md`. Model and effort changed together, so the result cannot be credited to either alone. `/usage-review` watches the test gaps the review finds (cohort-end: 3 of 5 findings) and the wrong tests: three of the four features from cohort-end to mentors-leave-track-records had a test with an id fixed after the red commit (COH-9.6; ENR-18.1, which called an endpoint IDN-3.2 exempts; COH-9.9, which failed on a `ClassCastException` instead of its assertion). Opus made such errors too (TRK-5.4), so a continuing series calls for a remedy beyond the model. The series went on in who-has-signed-in: ENR-4.7 did not follow its GIVEN, and a time-zone test passed without the fix in the machine's zone. The review also found the slice tests of new operations missing in students-before-sign-in and student-before-sign-in; those are the developer's level, so `backend-dev` now finishes an operation with them. |
| Dependency questions go to `api-lookup`, including how a dependency behaves and the coordinator's own questions | Tracks: `frontend-dev` and the coordinator read installed artifacts 10 times with no `api-lookup` record; what an agent reads stays in its context for the rest of its work. Permission-before-validation: while `api-lookup` answered only signatures for a backend library, an agent assumed a concern about its behavior that turned out to be none. Cohort-mentors: `frontend-dev` read the Spartan overlay source itself (8 such calls, no `api-lookup`) despite its definition, so `dependency-reads.mjs` reminds it after the first such call; it shares its pattern with the `inspections` count. |
| At the plan gate and at the stop where the owner accepts the screens (or the backend, when nothing changes on screen), `/feature` recommends `/clear` when the main session is above about 100k (`agent-usage.mjs --record` prints its size) | The next phase needs only the plan and the diff. In enrollment-mentors, track-mentor-students, cohorts and cohort-mentors the review ran on in the implementation session at an average 273k, 195k, 142k and 175k on every call; review sessions after `/clear` averaged 67–85k. Cohort-mentors: about 0.3M of 6.31M Opus. |
| On acceptance, `/feature` commits the work with the plan and its current handover before stage 7 deletes the plan | `/usage-review` reads the plan's last version in git, and transcripts expire after 30 days. In track-mentors, track-mentor-students and cohort-mentors the plan was deleted in the same commit as the last tasks, so their screen rounds, review findings and decisions never reached git. |

### Measuring a session

```bash
node .claude/scripts/agent-usage.mjs [<session-id>]
```

It prints, per agent: the model, the effort its requests ran at (subagents may differ from the session: identity-foundation ran its Sonnet agents at `medium` in a `high` session), calls, average and last context size, cache reads and writes (5-minute and 1-hour), a weighted total (input-token equivalents at the price ratios of the agent's model, from `scripts/usage-weights.mjs`, so a weighted token of Haiku is not worth one of Opus; a model missing there stops the script) and the rebuilds after expired caches with their share of the cost. Without an id it reads the latest session of this repository, including sessions in its worktrees; a `<session>.jsonl` path works too. Transcripts stay on the machine that ran the session (under `~/.claude/projects/`, or `CLAUDE_CONFIG_DIR`) and Claude Code deletes them after 30 days by default, so what matters is recorded. Subagent transcripts do not record output tokens reliably, so the weighted totals leave output out; the main session's output is printed and recorded on its own (`output`), since effort mostly changes output and thinking. `/usage` shows the main session's cache hit ratio.

### Recording usage

Before every stop for you, `/spec` and `/feature` record the session in the repository. Only changes through the stages are recorded: `/chore`, a bug and a small change of behavior record nothing, so `/usage-review` compares features with features.

```bash
node .claude/scripts/agent-usage.mjs --record <change> <phase>
```

It appends one line per agent and the change's size (inserted lines against the default branch, scenarios added or rewritten under `docs/requirements/`; the old features have acceptance criteria as `acs`) to `usage/<change>.jsonl` and prints one line per session it recorded and the last context size of the main session, which `/feature` reads at the stops between phases, and of each agent, with its id, which it reads before it continues one with another task. Claude Code can continue a conversation in a new session id without a restart; the script follows these continuations and records the whole chain once, so run it without a session id. In a cloud session `/clear` keeps the session id, so one session can hold several phases: a record covers only the API calls after the session's latest record of another phase, and replaces an earlier record of the same phase (as `/pr` does for `review`). The local session files a cloud `/clear` leaves behind, whose calls the cloud transcript repeats, are read with it, since subagents started meanwhile can be only there. `--until <time>` ends the window earlier, to rebuild a missed record. It refuses a chain none of whose agents in the window is in the Agents table of the plan or in an earlier record of the change (rows added after the plan's last commit are lost when stage 7 deletes it, and `/pr` records `review` again after that), one that ended before another recorded session of the feature, or (without `--until`) a phase recorded again after a later phase; `--force` overrides after checking. The phases are `spec` (recorded by `/spec`), `plan`, `implementation` and `review`; the old features have `contract` instead of `plan`. A phase can span sessions, with one record per session. An agent spawned by another agent has its own line with `spawnedBy`, the top-level agent it works for, so its cost can be rolled up to that agent. `inspections` counts an agent's tool calls into dependency artifacts (`javap`, `unzip -l`, `jar tf`, `~/.m2`, `node_modules`, not running `node_modules/.bin` nor loading a file into a page with `addScriptTag`, nor leaving `node_modules` out of a `find`), the work implementation agents leave to `api-lookup`. It reads the Agents table from the plan in the working tree or its history, so it also works after the plan is deleted. The record goes in with the next commit of the change, without asking: `/spec`, `/feature` and `/pr` say so. `/usage-review` compares the records with the baseline; `node .claude/scripts/usage-summary.mjs [<change>...]` prints its figures from the records, with the range of each over the changes given.

### Baseline: identity foundation

One session, before these rules; record in `usage/identity-foundation.jsonl` (phase `all`). 134 files, 6,651 inserted lines, 30 acceptance criteria. Opus agents ran at `high` effort, Sonnet agents at `medium`; the coordinator wrote 123k output tokens (862 per call), not part of the weighted totals.

| Agent | Model | Calls | Avg context | Weighted | Rebuild share |
|---|---|---|---|---|---|
| coordinator | Opus | 143 | 178k | 2.18M | 21% |
| `backend-dev` | Opus | 135 | 239k | 4.16M | 52% |
| `reviewer`, 5 runs | Opus | 162 | 47–120k | 1.36M | 0% |
| `frontend-dev` | Sonnet | 53 | 113k | 1.26M | 65% |
| `verifier`, 2 runs | Sonnet | 10 | 10k | 0.03M | 0% |

Opus 7.70M in total: about 1.2k per inserted line and 257k per acceptance criterion.

## Setup for a new developer

- Enable the git hooks: `git config core.hooksPath .githooks`.
- Start Claude Code in the repository root and accept the workspace trust dialog once. Until the folder is trusted, Claude Code ignores the allow rules in `settings.json`: in `auto` mode the classifier then reviews even the verification commands, and in Manual mode or `-p` runs agents stall on approvals.
- Requirements from `README.md` (JDK 25, Docker, Node via nvm). The hooks need `node` on `PATH`.
- Make the default Node satisfy `frontend/.nvmrc` (`nvm alias default 24`): Claude Code starts the Angular CLI MCP server from `.mcp.json` with the default Node, and it needs ^24.15.
- Personal overrides go into `settings.local.json` (gitignored).

## Changing the workflow

- Agents and skills describe roles, processes, checkpoints and report formats, and point to `docs/` for the stack: when the stack changes, update `docs/development/`. Hooks and `settings.json` enforce what must hold.
- Test a changed agent or skill in a headless run from a clone, for example `claude -p "/verify all"` or `claude -p "<question>" --agent api-lookup`. Keep the clone outside `~/.claude`, which Claude Code treats as protected, and remember that an untrusted clone ignores the allow rules.
- Skills an agent preloads (`skills:` in its definition, such as `browser` in `manual-tester` and `frontend-dev`) load only into a subagent started by the Agent tool, not into a `--agent` run: test such an agent by asking a headless session to start it.
- Test a hook by piping a JSON event into it: `echo '{"tool_name":"Bash","tool_input":{"command":"..."},"cwd":"..."}' | node .claude/hooks/guard-bash.mjs`.
