# The mentor of an eligible student

Branch: `feature/mentor-student-eligible`
Roadmap item: Next 2, "**The mentor of an eligible student:** a mentor is not assigned to the enrollment of a student who is disabled or no longer holds the student role (ENR-9), as it is not to an ended one. Touches enrollments."
Requirements approved: 2026-12-14 "утверждаю требования, запускай /feature mentor-student-eligible"
<!-- Only the user's explicit approval of the requirements as they stand: replace "none" with <YYYY-MM-DD> "<their words>". -->

## Scope

Confirmed by the owner at the path gate on 2026-12-14.

**Goal.** A coordinator does not assign a mentor to a student who no longer studies: one who is disabled or no longer holds the student role. Otherwise the mentor gets in "My students" someone they cannot work with, and the coordinator does not notice that the enrollment should be ended. Enrolling such a student is refused already (ENR-2), while ENR-9 allows the assignment "whatever the student's status or roles".

**Approach.**

- Assigning a mentor to the enrollment of such a student is 409 `student-not-eligible`, a problem type the contract already has.
- Listing the candidates for the mentors of that enrollment is refused the same way, as for an ended enrollment.
- The client does not offer "Assign mentor" on an enrollment marked "Disabled" or "No student role". When the student stops being eligible while the dialog is open, the message says that the reason is the student, not the mentor.
- Assigning again a mentor the enrollment already has stays a success that changes and records nothing.

**Not changed.** The mentors already assigned stay and can be removed. Returning an enrollment (ENR-17) works whatever the student's status or roles.

**Out.** The mentors of a cohort (COH-9): they lead every active enrollment of the cohort, that of such a student included, and assigning them is not refused because of one student.

**Accepted cost.** While a student is disabled for a time, their mentor cannot be replaced until they are enabled again.

**Set aside.** Only hiding the action in the client: the API would go on accepting such assignments.

**Added on 2026-12-14, a bug found on the way.** The dialog that assigns a mentor answers 409 `track-archived` and `enrollment-not-active` with "Could not assign the mentor. Try again.", while ENR-7.1 asks for an explanation and the list as it is now. The owner decided to fix it in this change, since it is the same place of the dialog.

No migration and no mockup.

## Requirements

All in enrollments (`docs/requirements/enrollments.md`):

- ENR-9 changes, with the new scenarios ENR-9.7 and ENR-9.8. The refusal of the candidates is there too, as it is for an ended enrollment, so ENR-10 is unchanged.
- ENR-7 changes: the assignment is offered only for a student who is active and holds the student role. ENR-7.1 is unchanged and already covers `student-not-eligible` and the assignment of a mentor; the assignment refused for the student needs its own test of it.
- Known limitations gain only the race. The line about this change leaves Out of scope.

For the contract, at the plan stage: the conflicts are checked in the order `track-archived`, `enrollment-not-active`, `student-not-eligible`, `mentor-not-eligible`.

## Design

No migration, no new module, no mockup: the only change on screen is a menu item that is absent on some rows, and a message.

**Contract.** In `api/openapi.yaml`:

- `assignEnrollmentMentor`: the description drops "whatever the student's status or roles" and says the new rule; `EnrollmentMentorConflict` gains `student-not-eligible` between `enrollment-not-active` and `mentor-not-eligible`, for a user who is not a mentor of the enrollment.
- `listMentorCandidates`: the description says the rule; its 409 becomes a response of its own, since `EnrollmentNotActive` is shared with operations that do not refuse for the student. Order: `track-archived`, `enrollment-not-active`, `student-not-eligible`.
- `removeEnrollmentMentor` does not change. No new problem type and no change of a schema.

**Backend.** `EnrollmentService.assignMentor` and `mentorCandidates`, with `UserDirectory.isActiveWithRole(studentId, Role.STUDENT)`. In `assignMentor` the check sits inside the branch for a user who is not yet a mentor of the enrollment, before the check of the mentor, so that a repeated assignment stays a success (ENR-9.8). No lock on the student's user: the race is a known limitation.

**Frontend.** `track-enrollments.ts` leaves "Assign mentor" out of the row's menu when the student is marked disabled or without the student role; the other items stay. `assign-mentor-dialog.ts` closes on 409 `student-not-eligible`, from the assignment and from any request for the candidates, and the page says why and reloads as for `mentor-not-eligible`. The text of `explainRefusal` for `student-not-eligible` speaks of enrolling, so it does not fit here. The dialog closes the same way on `track-archived` and `enrollment-not-active`, from the assignment and from the candidates, and the page explains them with the texts `explainRefusal` already has for them (the bug in Scope).

**Sample center.** Nothing to add: Zoe Palmer and Ruby Hughes (disabled) and Helen Park (without the student role) have active enrollments already. T1 checks that no sample assignment of a mentor is dated after its student was disabled or lost the role.

## What the tests rely on

Everything exists already; no new inputs and no new `data-testid`.

- The row's menu: `enrollment-actions-menu`, its item "Assign mentor" `enrollment-menu-assign-mentor`.
- Backend: `student-not-eligible` is `urn:mentorhub:problem:student-not-eligible`.
- The message on 409 `student-not-eligible` from the assignment dialog: "No mentor was assigned: the student is disabled or no longer has the student role. The enrollments are shown as they are now." A test checks that the message names the student's role or status, not the whole text.
- ENR-7.1 for the assignment refused with `student-not-eligible` belongs next to its twin for `mentor-not-eligible`, in "a refused mentor assignment" of `track-enrollments.spec.ts`.
- ENR-7.1 for the assignment refused with `track-archived` and with `enrollment-not-active`: next to the same tests; the messages are those the page already shows for these types.
- No test with an id changes.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| T1 Contract, and the check of the sample center's dates | ENR-9.7, ENR-9.8 | `backend-dev` | done |
| T2 Red tests | ENR-9.7, ENR-9.8, ENR-7.1 (`student-not-eligible`, `track-archived` and `enrollment-not-active` on assigning) | `test-engineer` | done |
| T3 Backend: the refusal of the assignment and of the candidates | ENR-9.7, ENR-9.8 | `backend-dev` | done |
| T4 Frontend: the menu item, the dialog and the message; ordinary tests for the absent item and for the refused candidates | ENR-7, ENR-7.1 | `frontend-dev` | done |

ENR-9.8 describes mostly what the code does today, so its test passes at once: `test-engineer` shows that it fails when the rule is broken.

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

<!-- Written by an agent stopped by the context budget, under a heading with its task; a fresh agent continues from it. Deleted when the task is done. -->

## Notes for later tasks

<!-- From the developers' reports ("Notes for the next task"): what a fresh agent must know and cannot see in the plan or the diff. One line each, with the task it comes from. -->

- T1: the 409 of `listMentorCandidates` is the response `EnrollmentMentorCandidatesConflict`. Both 409 responses use the plain `Problem` schema, so the generated types do not tell the new case apart: tests and code check the `type`.
- T1: every mentor of a sample enrollment was assigned before its student stopped being eligible (read from the scripts, mentors of cohorts not checked): no change of the sample data.

- T2: ENR-9.7 fails on the first request for candidates (200 instead of 409). ENR-9.8 passes on the code as it was; it was shown to fail when a repeated assignment is refused, its removal half was not broken on purpose. The three new refusals of ENR-7.1 are rows of one `it.each` and match /archived/i, /ended/i and /disabled/i: the message for the student must say "disabled".

- T3: the backend answers 409 `student-not-eligible` from the assignment and from the candidates, so the dialog can get it as soon as it opens or on any search.
- T3: no test fixes that `student-not-eligible` comes before `mentor-not-eligible`; only the contract says it.

## Red tests

Commit: 397032a

## Decisions

<!-- One line per decision of the user, in their words. What is the agent's own stays out of this list. -->

- 2026-12-14: The goal, the approach and the path `feature/`, as in Scope: "подтверждаю, по обоим вопросам согласен".
- 2026-12-14: The mentors of a cohort are left as they are (the same answer, agreeing with the recommendation).
- 2026-12-14: Assigning again a mentor the enrollment already has stays a success without changes (the same answer, agreeing with the recommendation).
- 2026-12-14: No lines in Known limitations about the student disabled for a time and about the cohort, since ENR-9 and the requirements of cohorts say it already: "эта правка буквально про это", "про это говорят требования когорт".
- 2026-12-14: Findings 1 and 3 of the requirements review applied: "да, вноси обе правки".
- 2026-12-14: The refusals `track-archived` and `enrollment-not-active` in the dialog that assigns a mentor, a bug against ENR-7.1, are fixed here and not in an issue of their own: "исправляем баг в этом изменении".
- 2026-12-14: The plan and the diff of the contract approved: "утверждаю план и дифф контракта".
- 2026-12-14: The backend accepted as it is, with the `detail` the agent chose and without a test of the order of the refusals: "принимаю, коммить".
- 2026-12-15: The frontend goes in without the owner's own look at the screen, with the texts as they are: "правка маленькая, экран всё равно в планах полностью переделать, поэтому смотреть сам не буду. коммить".
- 2026-12-15: Of the three minors of the review, 1 (the load error behind a closing dialog) and 3 (the problem type mapped back and forth) are fixed here; 2 (the focus after the dialog closes itself) goes to issue #78 as a comment: "да, исправляй оба замечания и добавь комментарий в #78".
- 2026-12-15: The whole change accepted: "принимаю, коммить и переходи к этапу 7".

## Handover

<!-- Overwritten before every stop for the user, not appended to: it holds the state now. The results of earlier rounds leave it; what lasts is in Decisions, the notes or the commits. A new session reads the plan and what this names, and nothing else, so keep it short and exact. -->

- Waiting for: the owner's reading of the stage 7 changes.
- To read: this plan.
- Documents changed: none since 397032a, which holds the approved `api/openapi.yaml` and `docs/requirements/enrollments.md`.
- State: T1 to T4 done and committed. The review of `origin/main...48392d9` found no blockers and no majors; the fixes of its minors 1 and 3 are in the commit that holds this handover: `assign-mentor-dialog.ts` and `track-enrollments.ts`. No re-review: the fixes are small. Minor 2 is a comment in issue #78.
- `verifier`, scope `all`, on 48392d9 with those fixes: PASS. Backend 1019 tests, frontend 655 tests with format, lint and build, docs, trace 346 of 346.
- No test for minor 1: the one written passed without the fix too and was deleted. The fixes were not looked at in a browser.
- Open questions: none.
- Next: stage 7 of `docs/process.md` (delete the roadmap item, this plan and `.screens/mentor-student-eligible/`; nothing found so far for the decisions or a guide), then `/pr`.

## Agents

<!-- Agents can be continued only within the session that started them; a new session starts fresh ones from this plan. Context is the size from the agent's last completion notification. Model is the `model` parameter of the call, or else the `model:` line of the agent's definition. -->

| Agent | Model | Id | Phase | Context |
|---|---|---|---|---|
| reviewer | as defined | a1c043f9d6c29f312 | requirements review | not recorded |
| backend-dev | as defined | a57007a0525a35622 | T1, T3 | not recorded |
| test-engineer | as defined | a598afd22abedf13b | T2 | not recorded |
| frontend-dev | as defined | a31d3631f954f9329 | T4 | not recorded |
| manual-tester | as defined | ab895854cd22e883d | screen run | not recorded |
| manual-tester | as defined | a8e105981d66ad0cc | interaction run | not recorded |
| reviewer | as defined | a6d97ae2679c7aa05 | review | 143k |
| frontend-dev | as defined | a26b5ed8aef37f804 | review fixes | 52k |
| verifier | as defined | a80e0a0469e18bacd | verify | 27k |
