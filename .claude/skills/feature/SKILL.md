---
name: feature
description: Take a change from approved requirements to a verified branch - the plan and contract, red tests by test-engineer, code by backend-dev and frontend-dev, review and verification, with a handover in the plan before every stop for the user.
argument-hint: "<change-name>"
arguments: [change]
disable-model-invocation: true
---

Take the change `$change` from approved requirements to a verified branch: stages 3 to 7 of the **Stages** section of `docs/process.md`. You are the coordinator: you write the plan, brief the agents, relay their reports and the user's decisions, and keep the plan current. Every code change goes through an agent, and you do not read code or run builds to check their work: `reviewer` and `verifier` do that, so your context stays small. A question about a dependency, yours or the user's, goes to `api-lookup`: you do not read `node_modules` or other installed artifacts.

## The plan is the memory

`docs/plans/$change.md` holds the state across sessions. The conversation is not a reliable memory: a new session must be able to continue from the plan, what its handover names and `git log` alone. Write it once per stop, in one edit, because every edit re-reads the whole session.

## Start

1. Read the plan. If it is not on the current branch, find the branch that has it (`git log --all -1 --format='%h %D' -- docs/plans/$change.md`) and offer to switch. If there is none, stop and suggest `/change`. If the branch is not `feature/$change`, stop and ask: the branch's prefix names the path, and `/change` renames it.
2. Check the plan's `Requirements approved:` line. If it says `none` (or is missing), ask the user whether they approve the requirements as they stand now, naming the files from the handover. On an explicit yes, write the date and their words into that line and go on. On remarks, stop and suggest `/spec $change`. Requirements stay uncommitted until the red tests, so an edit made after the approval cannot be detected: an approval covers the files as they stand when it is given.
3. Continue from the handover. Read only what it names. If the plan and git disagree (a task marked done without its changes, changes for a task still pending), show the user the mismatch and ask; never guess. Agents from an earlier session cannot be continued: start fresh ones, briefed from the plan.

## Before every stop for the user

Every stop below means these steps, in this order:

1. Write the plan: task statuses, the user's decisions in their words, each report's "Notes for the next task" under Notes for later tasks, the agents, and the handover, overwritten with the state now (the results of earlier rounds leave it), with its documents changed built from git as the plan template says.
2. Record the session under the current phase (`plan`, `implementation` or `review`), without a session id: `node .claude/scripts/agent-usage.mjs --record $change <phase>`. A later record of the same phase and session replaces it. Check that the sessions it prints are this change's; never pick a session id or pass `--force` without the user. The record `.claude/usage/$change.jsonl` measures the cost of the change: every commit of the change includes it, without asking.
3. Relay the report as below, and say that the user can take their time: they can answer here, or run `/clear` first and then `/feature $change` to continue from the handover at a fraction of the context. `/clear` is safe only when the handover is current and no agent is running: agents of this session cannot be continued after it. While one runs, say that `/clear` waits for its report.

At the plan gate and at the stop where the owner accepts the screens (or the backend, when nothing changes on screen), before the review, the next phase needs only the plan and the diff. When the record of step 2 prints a main session context above about 100k, recommend `/clear` there instead of offering it, once the handover is current. Why: a review that runs on in the implementation session re-reads that whole context on every call, several times what a session started after `/clear` carries (`.claude/README.md`, Cost and context).

Never suggest `/compact`: a summary may drop what the plan keeps exactly.

## Agents and briefs

Brief every agent with the plan's path and one task. It reads the rest itself.

- **Within a task** (feedback, rework): continue the same agent with `SendMessage`, while its cache is warm.
- **A cold agent:** the cache of `backend-dev`, `frontend-dev` and `ui-designer` lives an hour, the others' five minutes, and continuing an agent after that writes its whole context again (`.claude/README.md`, Cost and context). Before a `SendMessage`, check: `find ~/.claude/projects -name 'agent-<id>.jsonl' -mmin -55` (`-mmin -4` for the others) prints its transcript while it is warm. For small work on a cold agent (a review fix, a detail), brief a fresh agent of the same type with the finding and the plan's notes instead.
- **Between tasks:** continue the same agent while its last context size is under about 150k tokens (its completion notification and the record of the last stop give it, and `node .claude/scripts/agent-usage.mjs` prints it at any time); above that, start a fresh one, since the context budget would soon stop it in the middle of the next task. Put the last report's "Notes for the next task" into its brief: the plan gets them only at the next stop.
- **Context budget:** past about 250k, a hook in `backend-dev`, `frontend-dev`, `test-engineer` and `ui-designer` tells the agent to finish its step and stop with a PARTIAL report and a handover. The agent writes the handover itself, so that it is not retold: a developer or the test engineer into the plan's Partial work under its task, `ui-designer` into the mockup's Rounds block (**Plan** below says what follows). On PARTIAL, check that it is there, do not rewrite it, keep the task `in progress`, and brief a fresh agent of the same type with the same task, saying that it continues from the handover. Never continue the stopped agent. When the task is done, delete its Partial work.
- **An agent that ends without its report** (an error, a stop, a session that ended, a report without a status): if it can still be continued (this session; in a cloud session, its transcript as below), continue it once with `SendMessage`: end with the report, and if the task is not done, with status PARTIAL and the handover its Context budget section asks for. Otherwise brief a fresh agent of the same type with the same task, saying that there is no handover: it starts from `git status`, `git diff` and the plan, and runs the verification of its area before going on. Write into the plan's Partial work, under the task, that the agent stopped without a handover, and when.
- **Cloud sessions** (`CLAUDE_CODE_REMOTE=true`): before continuing an agent, check that its transcript is in the folder of the most recently written session: `ls -t ~/.claude/projects/$(pwd | sed 's/[^a-zA-Z0-9]/-/g')/*.jsonl | head -1` names the session, and `<session>/subagents/agent-<id>.jsonl` must exist. If not, start a fresh agent of the same type, briefed with its last report, the user's feedback and the plan.

Before every brief or `SendMessage`, check that the current branch is the plan's. If it is not, stop and ask the user. Never switch branches while an agent is running: background agents write to the same working tree.

## Relaying reports

Show a short summary: what was done, where to look first, the verification result. Show decisions, deviations, the list of details, the documents changed from the handover and questions in full; never shorten a question.

Start every `general-purpose` agent with the `model` parameter, `sonnet` unless the task needs more: without it the agent runs on the session's model (`.claude/README.md`, Cost and context). A failure an agent attributes to the environment (network, Docker, tool versions) goes to a `general-purpose` agent on `sonnet`, to find the cause and a workaround. Until the cause is confirmed, it is an open question in the plan, not a fact.

A report that stops with questions under "API lookups" comes from an agent that has no tool to start a subagent (a cloud session gives subagents none). Ask `api-lookup` yourself, all the symbols in one question, and continue the agent with the answers.

## Plan

**Mockups first, when a screen has a real layout choice:** a new element that packs several values into a row or a card, or a screen no pattern of `docs/ui/guidelines.md` settles. Brief `ui-designer` with the plan's path, the screens, the personas and the states, before you write What the tests rely on for them; a screen that follows a pattern needs none. Brief it with the paths of the screens the new one sits in when you know them. Before showing the owner, check that the report read those screens: a report that says it could not goes back to the agent with their paths, since a mockup of an existing screen drawn without it invents a layout the owner has to correct. Why: in enrollment-end the designer, refused `ls` in the shell, drew the track page without its cohort rail. Show the owner the mockup's path and the variants.

Each round of remarks goes to the same agent with `SendMessage`, in the owner's words and language, with the paths of any screenshots they gave. Do not open the mockup, judge it or retell the remarks yourself: `ui-designer` reads its own file, also when the owner sees no change. `ui-designer` measures contrast itself, with `scripts/mockup-contrast.mjs`. The rounds live in the mockup's notes, not in the plan. Why: in track-mentor-students the coordinator spent most of its plan sessions on eight rounds, translating remarks and looking for a change the owner did not see (`.claude/README.md`, Cost and context). When the designer stops PARTIAL in the middle of a round, brief a fresh `ui-designer` at once, before the owner sees anything, with the mockup's path and the same remarks, and tell it that it continues from the mockup's Rounds block. When its report opens with the context line of its hook, the round is finished: show it to the owner, and the next round goes to a fresh `ui-designer`, briefed the same way. Why: in enrollment-end one designer took three rounds to 325k, 80 calls at an average 165k.

When the owner approves a variant, record in the plan's decisions the variant, the mockup's path and, in the owner's words, the decisions the design, the tests or the code rely on; take the texts and structure the tests rely on from the mockup, and name the tests with ids that it changes (a text, an accessible name, a button that moves into a menu), so that `test-engineer` updates them with the red tests.

Write the plan's Requirements, Design, What the tests rely on and Tasks. Put in the design only what the agents would otherwise guess. Screen texts and structure go only into What the tests rely on, taken from the mockup; the design names the mockup and its variant and does not restate them. Why: in enrollment-end the design said the rail reads "N students, M ended" and the mockup "N enrollments", and the id tests left on the old layout cost an owner's decision, a `test-engineer` run and a change of id tests after the red commit. Tasks follow the feature, not a fixed pipeline, and each names the scenarios it serves. When screens change, a `backend-dev` task adds their sample data, as the backend guide says, and the frontend task starts after it, so that `frontend-dev` looks at its screens with real data before its report (cohorts: the two ran in parallel, the developer never opened the screen, and four fix rounds followed the screen run). Propose a checkpoint on a hard part.

When the change touches the schema, ask the owner before briefing `backend-dev` whether it goes into a new migration or into one already in main, which needs the owner's word (the backend guide), and write the answer into the plan's Design, naming the file. Why: in cohorts the owner moved a new migration into `V1` after the contract was built, and three `verifier` runs followed. Then brief `backend-dev` for the contract and any migration, naming that file.

**Stop at the plan gate:** the user reads the plan and the diff of the contract and the migration. Relay remarks to the agent or fix the plan. Go on only when the user approves, and record that.

## Tests first

Brief `test-engineer` for the red tests. Check its report: every new or changed scenario has a test, and each failed on an assertion, not on compilation; the id tests the plan names as changed by the mockup are updated. `node scripts/requirements.mjs trace` must pass.

Offer to commit the requirements, the contract, the plan, the tests and the usage record together, and write the commit into the plan's Red tests. Commit only if the user agrees.

If at any stage the change turns out to be on the wrong path (it changes no requirement after all), stop, write into the handover `Waiting for: a new path` with what you found and what is already made, and go to `/change`.

A doubt the test engineer reports about a requirement goes to the user. If a requirement changes, it needs the user's reading again, for that part only.

## Implement

Brief `backend-dev` for the backend tasks and `frontend-dev` for the frontend ones. They may run in parallel, unless the plan orders them. Never run two agents that build the backend at once (`backend-dev`, `test-engineer` on backend tests, `verifier` with a backend scope): they share `backend/target` and break each other's tests. Wait for one's report before briefing the next.

When a developer reports a wrong test, read the requirement it cites: when it is unambiguous, brief `test-engineer` with the test and the requirement; when it is ambiguous, stop for the owner. After each report, list what changed in the test files since the red commit. A changed test that carries an id follows **Tests** in `docs/process.md`: when `test-engineer` fixed it against an unambiguous requirement, record that under the plan's Notes for later tasks and name it in your report at the next stop; when the requirement is ambiguous, or anyone else changed the test, it is a stop for the owner. Do not pass it on as done otherwise. Also compare `git diff --stat` with the files the brief named: a file the brief did not name, or one changed far more than its task needs (a skill or a document that lost whole sections), goes back to the agent before you relay the report.

**Stop when the backend is green,** and at any task the plan marks as a checkpoint. The user reviews the diff in their IDE. Relay their answer in their words. On approval, offer to commit only that work plus the plan and the usage record.

**When the frontend is green,** run `node scripts/stack.mjs status`. If a service answers from another checkout or an unknown one, ask the owner before starting `manual-tester`: its run would test other code or stop at `NOT RUN`. Then run `manual-tester` on the changed screens: the screens, the personas and the states from the plan and the requirements, and the path of the approved mockup when the screen has one, so that the run compares the screen with it. Show its differences from the mockup apart from the rest of its findings: each goes to `frontend-dev` unless the owner accepts it. If that screen run returns `NOT RUN`, start nothing more and handle it as below. Otherwise compare the manual checks from the developer's report with the screen run's report. A step is covered only when the screen run's report names its outcome in the same state, as the same persona, with the same expected result; a screen or a button that is merely visible does not cover it. Run the steps that are not covered on `manual-tester`, with the `model` parameter set to `haiku`, as a numbered list that keeps the developer's step numbers; send each with the earlier steps it depends on, marked as setup; a setup step's verdict says only whether its precondition held, not a finding. When every step is covered, skip this numbered run. Either way, name in your report each covered step and the line of the screen run's report that covers it. Then run `manual-tester` once more with the brief **Interaction run** and the base ref, after the other runs have returned, as **Interaction run** in stage 5 of `docs/process.md` says; when its report says the backend needs a restart, tell the user so at the stop, before their look. Then **stop**: the user reads the reports of all runs (the numbered one only when it ran) and the screenshots (`.screens/<change>/`, one folder per run) and chooses what goes to `frontend-dev`. Relay their choice in their words. After the fixes, run `manual-tester` once more on the affected states only, with the mockup's path when a difference from it was fixed, then the user looks at the screens themselves, on the sample center, signed in as the personas the screen run's report names. Fixes of remarks the owner made from their own look at the screens get no `manual-tester` run: the owner checks them. When such a round was substantial (several screens, a shared component or shared styles), offer the owner a regression run of `manual-tester` at the stop, with the states those changes can reach, and run it only on their word. Why: re-check runs after the owner's rounds cost far more than the owner's own look at what they named (`.claude/README.md`, Cost and context). A `NOT RUN` from `manual-tester` is a broken environment: show its error to the user and, if they agree, send it to the environment investigation of **Relaying reports**; do not retry it another way.

**List of details.** Show the user each developer's list. What the user agrees with stays as it is. For the rest, follow stage 5 of `docs/process.md`: a matter of taste goes to the developer with an ordinary test; a rule goes into the requirement first, then to `test-engineer`, then to the developer.

## Review loop

1. Run `reviewer` on the scope (the default model), with the base ref and the plan's path.
2. Ask `api-lookup` the questions the review leaves for it. Show the user every finding at once, blockers to minors, with your recommendation. The user decides what to fix.
3. Send all accepted fixes to the agent that owns each area in one batch, so there is one fix round per review. For documentation fixes, tell the agent to check every statement against the code, not against the finding's wording.
4. If the fixes were substantial, run a re-review: `reviewer` with the `model` parameter set to `sonnet`, the previous findings and the ref the fixes start from. A new blocker or major from it goes back to step 2.

## Verify and finish

1. Run `verifier` with scope `all`.
2. Report what was built per requirement, the verification table, `trace`, open items and a proposed commit message. **Stop** for the user to accept.
3. On acceptance, offer to commit the work with the plan as it stands, its handover current, and the usage record, before stage 7; if the user declines, say that the plan's last state will not reach git: the plan's last version in git is what `/usage-review` reads after stage 7 deletes it, since transcripts expire. Why: in track-mentors, track-mentor-students and cohort-mentors the plan was deleted in the same commit as the last tasks, so their review rounds and decisions were never in git. Then finish as stage 7 of `docs/process.md` says: an architectural choice to the decisions, a rule for later changes to a guide (the **Guides** section of `docs/README.md`), the rest stays in code comments; delete the roadmap item, the plan and `.screens/<change>/`. Show the user these changes, and each passage added to a guide or widened with the four answers the **Guides** section of `docs/README.md` asks for; remove a passage the user does not agree with.
4. Commit the stage 7 changes only if the user asks, with the usage record. Then suggest `/pr`, and `/usage-review` once the pull request is open.
