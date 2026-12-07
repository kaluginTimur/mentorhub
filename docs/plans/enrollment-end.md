# End of an enrollment

Branch: `feature/enrollment-end`
Roadmap item: Next 2, "End of an enrollment: an enrollment ends with its outcome, and stays in the student's and the track's history. Decides whether a student reads their own enrollment by a permission of the student role, as a mentor reads their students, which depends on whether there is a grace period (Access lifecycle). An ended enrollment keeps its mentors, so that it stays known who led the student, but the relation gives the mentor no access to the student after the end. A mentor is not assigned to the enrollment of a student who is disabled or no longer holds the student role. Out of scope: the result of the job interview, what happens to the student's access. Touches enrollments and audit."
Requirements approved: none
<!-- Only the user's explicit approval of the requirements as they stand: replace "none" with <YYYY-MM-DD> "<their words>". -->

## Scope

**Goal.** Today a student's study never ends: an enrollment stays `ACTIVE` for good, its mentors lead the student indefinitely, and the student cannot be enrolled again. A coordinator needs to record that the study has ended and with which outcome, while the track's and the student's history keep who studied, with whom, and how it ended. It is also the ground of the next item, Access lifecycle, which revokes access on the end of an enrollment.

**Approach, confirmed at the path gate (2026-12-07):**

- A coordinator of the track or an administrator ends one enrollment, with an end date not before its start date and an outcome: `GRADUATED`, `EXPELLED` or `WITHDRAWN`. The enrollment becomes `ENDED`; the end is audited and shows in the track's and the student's history.
- An ended enrollment keeps its mentors and its cohort, but they grant nothing: it is not among a mentor's students, it does not count in a mentor's load, its mentors are not assigned or removed and it is not moved between cohorts. The student may be enrolled again.
- A coordinator of the track or an administrator returns an ended enrollment to `ACTIVE`: the outcome and the end date are cleared, its mentors and cohort act again; 409 when the student already has another active enrollment. The return is audited.
- A student reads their own enrollments in any status, the ended ones with the outcome, as any active user does today (ENR-5).

**In:** ending one enrollment and returning it, their effects on the lists, the mentors and the cohorts, the history and the audit, the track page and My enrollment.

**Out, as separate changes after this one (the split the user confirmed):**

- Ending all active enrollments of a cohort at once, with one date and one outcome: `feature/cohort-end`.
- A mentor is not assigned to the enrollment of a student who is disabled or no longer holds the student role (ENR-9): `change/mentor-student-eligible`, or the stages if it needs a new problem type in the contract.
- Also out: the result of the job interview, what happens to the student's access (Access lifecycle), search, sorting and filters of the enrollments list (The enrollments list in full).

## Requirements

<From /spec. Expected to touch ENR-2, ENR-4, ENR-5, ENR-6, ENR-7, ENR-8, ENR-9, ENR-11, ENR-15, COH-9, AUD-7, and add a block for ending and returning an enrollment.>

## Design

<From the plan stage.>

## What the tests rely on

<From the plan stage.>

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

<!-- Written by an agent stopped by the context budget, under a heading with its task; a fresh agent continues from it. Deleted when the task is done. -->

## Notes for later tasks

<!-- From the developers' reports ("Notes for the next task"): what a fresh agent must know and cannot see in the plan or the diff. One line each, with the task it comes from. -->

## Red tests

Commit: <the commit holding the requirements, the contract, this plan and the red tests>

## Decisions

<!-- One line per decision of the user, in their words. What is the agent's own stays out of this list. -->

- 2026-12-07: Path: the stages, `feature/enrollment-end`; the split into this change, `feature/cohort-end` and `change/mentor-student-eligible` ("подтверждаю, разбиение подходит").
- 2026-12-07: A student reads their enrollments in any status: "пусть читают энроллменты в любом статусе - если в дальнейшем студенты всё-таки смогут заходить в систему после окончания энроллмента, то они будут видеть завершённый энроллмент, а если grace period не будет вовсе, то и скрывать ничего не нужно". No permission of the student role is added.
- 2026-12-07: The outcomes are `GRADUATED`, `EXPELLED`, `WITHDRAWN`: "на данный момент этого набора хватит".
- 2026-12-07: An enrollment is ended (and returned) by a coordinator of the track and an administrator: "завершает координатор и админ".
- 2026-12-07: Ending a cohort at once and returning an ended enrollment are in scope of the tracking core, not ideas: "не вижу смысла выносить балковые завершения и возврат завершённого вне scope". The return is in this change; ending a cohort is the next one.

## Handover

<!-- Overwritten before every stop for the user, not appended to: it holds the state now. -->

- Waiting for: nothing; `/spec enrollment-end` starts next.
- To read: this plan, the roadmap item, `docs/requirements/enrollments.md`, `docs/requirements/cohorts.md` (COH-9), `docs/requirements/audit.md` (AUD-7).
- Documents changed: `docs/roadmap.md` changed: the two split-off changes added to Next after this item.
- State: path confirmed, branch created from `origin/main` (84bdd13); no requirement edited yet.
- Open questions: none.
- On approval: `/spec enrollment-end`.
- On remarks: `/spec enrollment-end`.

## Agents

<!-- Agents can be continued only within the session that started them; a new session starts fresh ones from this plan. Context is the size from the agent's last completion notification. Model is the `model` parameter of the call, or else the `model:` line of the agent's definition. -->

| Agent | Model | Id | Phase | Context |
|---|---|---|---|---|
