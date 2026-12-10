# End of a cohort

Branch: `feature/cohort-end`
Roadmap item: **End of a cohort:** all active enrollments of a cohort end at once, with one date and one outcome, as QA ends its lectures; enrollments ended before keep their own end. Builds on the end of an enrollment. Touches enrollments, cohorts and audit.
Requirements approved: 2026-12-10, "одобряю" (the owner approved the six files of the handover as they stood)

## Scope

The goal and the approach the owner confirmed at the path gate on 2026-12-10.

**Goal:** a coordinator ends a whole intake in one action, and a mentor of a finished cohort may leave the track, as a mentor of an ended enrollment already may (ENR-13.10).

**The owner's model:** a cohort is in essence a union of several enrollments, and actions on a cohort are bulk operations on its enrollments: ending a cohort is ending all its active enrollments, a homework for a cohort reaches every active student of the cohort, and so on. So a cohort needs no state of its own, such as a status.

**Approach:**

- Ending a cohort ends all its active enrollments with one end date and one outcome, as ENR-16 does for one, at once; each end is audited as the end of an enrollment (ENR-6.4). Enrollments ended before keep their own end date and outcome.
- A cohort has no status, and there is no audit entry of the cohort's end itself. A cohort is finished when it has no active enrollment and has ended ones, as COH-5 already counts.
- Ended enrollments stay in their cohort (COH-3.4), and a cohort with any enrollment, ended included, is not deleted (COH-4.1); unchanged.
- The known limitation "a mentor of a cohort whose enrollments have all ended … cannot be removed from the track" goes in this change (the owner's choice): a mentor of a cohort with no active enrollment may be removed from the track and stays recorded as a mentor of the cohort, who led its ended enrollments; when the cohort gets an active enrollment again (an addition, an enrollment into it, a return), its mentors who are no longer mentors of the track are removed from it, audited, as ENR-17 does for the mentors of an enrollment.
- UI: the minimum. The owner will reorganize and redraw the track page as a whole after the tracking core, its cohorts and enrollments included.

**In:** the operation in the contract, the rules in cohorts and enrollments, the minimal UI, the roadmap item on reorganizing the track page.

**Out:** a status of a cohort; finished cohorts shown apart on the track page; any redesign of the track page; ending a selection of enrollments outside a cohort.

**Size:** about 12 to 14 scenarios, past the split threshold; the owner chose not to split, since the mentors' rule is the limitation this item was to settle.

## Requirements

- Cohorts: added COH-11 (COH-11.1 to COH-11.5), COH-8.3, COH-8.4, COH-9.6, COH-9.7; changed COH-1 with COH-1.2, COH-1.3, COH-2.4 (ending a cohort), COH-3, COH-7, COH-8 with COH-8.2 (`cohort-not-active`), COH-9 (a mentor of a finished cohort; mentors from outside the track removed when it has an active enrollment again; serialized with a removal from the track), COH-10 with COH-10.2 (finished cohorts not counted), Purpose, Known limitations, Out of scope.
- Enrollments: changed ENR-2, ENR-10 with ENR-10.2 (finished cohorts not counted), ENR-13 with ENR-13.8 (a third mentor, of a cohort with an ended and an active enrollment), added ENR-13.11; ENR-17 (a finished cohort loses mentors from outside the track); Known limitations (one removed, one added), Out of scope.
- Audit: AUD-7, the triggers and actors of `TRACK_COHORT_MENTOR_REMOVED` and `USER_COHORT_MENTOR_REMOVED`.
- Tracks: TRK-5 names COH-11 among the changes serialized with archiving.
- New problem type: `cohort-not-active`. The contract's description of `mentor-leads-cohorts` ("with enrollments or without") changes at stage 3.

## Design

**No mockup:** the UI is one more item in the cohort's actions menu and a dialog that follows the dialog ending one enrollment (`end-enrollment-dialog.ts`): a pattern, not a layout choice.

**No schema change, no migration:** a cohort has no state of its own; its end writes the existing end date and outcome of its enrollments. If `backend-dev` finds that a migration is needed after all, it stops and reports before writing one.

**The operation.** `POST /api/v1/tracks/{id}/cohorts/{cohortId}/end`, operationId `endCohort`, body the existing `EnrollmentEnd`, answers 200 with the `Cohort` after the end. Checked as `endEnrollment` is: an invalid body (a missing or unknown field, a missing or invalid outcome) is 400 whoever sends it, before the permission; then the permission (403), the parameters (400), the track and the cohort (404), the relation (403 `forbidden`), the conflicts in the order `track-archived`, `cohort-not-active` (a new response `CohortEndConflict`), and last the end date against every active enrollment of the cohort and the current date (400 naming `endDate`).

**Ending.** The enrollments are ended by the same code that ends one enrollment, so each end is stored and audited exactly as ENR-16 and ENR-6.4 say, with the same actor; there is no entry for the cohort. All or nothing: the date is checked against every active enrollment before any is ended, in one transaction.

**Serialization.** The end takes the lock that the other changes of the track's cohorts and enrollments already take (COH-3, ENR-2, ENR-9, ENR-16, ENR-17, TRK-5), so it is serialized with them and with the archiving of the track; the active enrollments are read after the lock is held (COH-11.4, COH-11.5).

**Mentors of a finished cohort.** A cohort is finished when it has an ended enrollment and no active one (COH-5 counts both).
- Removing a mentor from the track (ENR-13): `mentor-leads-cohorts` only for a cohort with an active enrollment or with no enrollment at all; a mentor of finished cohorts only is removed and stays a mentor of those cohorts.
- An addition (COH-3), an enrollment into a cohort (ENR-2) and a return (ENR-17) that give a finished cohort an active enrollment remove from it, in the same transaction, its mentors who are no longer mentors of the track, each audited as `TRACK_COHORT_MENTOR_REMOVED` and `USER_COHORT_MENTOR_REMOVED` with the caller as the actor. These three and the removal from the track take one lock in one order, so that COH-9.7 holds.
- The candidates for mentors of a cohort and of an enrollment (COH-10, ENR-10) count only the cohorts of the track that have not finished.
- The enrollments of a track narrowed to a mentor (ENR-15) keep listing the ended enrollments the user led through a finished cohort after the user leaves the track (ENR-13.11).

**Contract text to change:** the description of `mentor-leads-cohorts` (the track mentor removal operation and the problem types list) and of `cohorts` in the candidate schema ("with enrollments or without" becomes "that have not finished"); `cohort-not-active` added to the problem types list.

**Frontend.** The cohort actions menu gets "End cohort" on a cohort with an active enrollment (`enrollmentCount > 0`), on an active track, for a user who may change its cohorts. The dialog asks for the end date, today unless changed, and the outcome, says how many active enrollments it ends, and on 400 naming `endDate` stays open with what the user gave and shows its own message under the date; the client cannot check the date against the enrollments' start dates, which it does not have (no new contract field, the owner's decision), and checks only that a date and an outcome are chosen. Every other refusal follows COH-8.2: a message and the track reloaded. After a success the cohorts and the enrollments of the track are reloaded.

**Sample center.** A cohort with active enrollments and one ended before, to end; a finished cohort with a mentor who has left the track, so that the finished state and the mentor listed without the track show.

## What the tests rely on

API:
- `POST /api/v1/tracks/{id}/cohorts/{cohortId}/end`, operationId `endCohort`, body `EnrollmentEnd` (`endDate`, `outcome`), 200 with `Cohort` (`enrollmentCount` 0 and `endedEnrollmentCount` the total after the end).
- 409 `urn:mentorhub:problem:cohort-not-active`; 409 `track-archived` comes first; 400 `validation-failed` naming `endDate` after the 409s.
- The removal of a mentor of a finished cohort from the track is 200 with the track, as any removal (`removeTrackMentor`); the cohorts of the track keep listing the user among the cohort's `mentors`.

Frontend (track page, cohort actions menu `cohort-actions-menu`):
- Menu item "End cohort", `data-testid="cohort-menu-end"`, present only on a cohort with `enrollmentCount > 0`, on an active track, when the user may change the cohorts.
- Dialog title "End cohort {name}?"; its description contains "2 active enrollments will be ended" ("1 active enrollment will be ended" for one).
- Date input id `end-cohort-date`, today by default; outcome select trigger id `end-cohort-outcome`; buttons "Cancel" and "End cohort" (submit). Nothing is sent before "End cohort" is pressed with a date and an outcome.
- On 400 naming `endDate`: the dialog stays open with the date and the outcome given, and `#end-cohort-date-error` (`role="alert"`) reads "This date does not suit every active enrollment of the cohort."
- On another refusal (COH-8.2, `cohort-not-active` included): as the existing COH-8.2 tests check the other refusals.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| T1. Contract: `endCohort`, `CohortEndConflict`, `cohort-not-active`, the descriptions above; a stub of the endpoint that keeps the build green; the generated frontend client | (contract for all below) | backend-dev | done |
| T2. Red tests | every scenario in Requirements | test-engineer | done |
| T3. Ending a cohort | COH-1.2, COH-1.3, COH-2.4, COH-11.1 to COH-11.5, TRK-5 | backend-dev | done |
| T4. Mentors of a finished cohort and the counts of candidates. Checkpoint: the backend is green | ENR-13.8, ENR-13.11, COH-9.6, COH-9.7, COH-10.2, ENR-10.2, ENR-2, ENR-17, COH-3, AUD-7 | backend-dev | done |
| T5. Sample center data for the screens | (sample data) | backend-dev | done |
| T6. "End cohort" and its dialog, after T5 | COH-8.2, COH-8.3, COH-8.4 | frontend-dev | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

<!-- Written by an agent stopped by the context budget, under a heading with its task; a fresh agent continues from it. Deleted when the task is done. -->

## Notes for later tasks

<!-- From the developers' reports ("Notes for the next task"): what a fresh agent must know and cannot see in the plan or the diff. One line each, with the task it comes from. -->

- T1: `endCohort` in `CohortsController` is a NOT_IMPLEMENTED stub, the only one; T3 replaces it.
- T1: body binding and validation of `EnrollmentEnd` (400 before the permission) and the permission check (403) already work through the stub; tests of those cases pass now, only the service behaviour is red.
- T1: no `cohort-not-active` problem type constant exists in the backend yet; T3 adds it next to the module's other problem types.
- T2: the tests that call `endCohort` fail now because the contract validator in the test setup rejects the stub's 501; they reach their own assertions only once T3 answers.
- T2: COH-9.7, ENR-13.8 and the frontend test "End cohort only on a cohort with an active enrollment" pass before the code (every outcome they allow already happens): guards for T4 and T6, not proof of the code.
- T3: a cohort's end reuses `EnrollmentService.checkEndDate` and `storeEnd`, the code of one enrollment's end; `EnrollmentProblems.COHORT_NOT_ACTIVE` exists.
- T4: `CohortMentorRemovals` is the shared helper for removals of a cohort's mentors; `CohortService` depends on `EnrollmentService` and it, `EnrollmentService` only on it (no cycle).
- T4: whether a cohort has finished is derived in SQL (`CohortRepository.NOT_FINISHED`); no state is stored.
- T4, for T5: a mentor who left the track may stay in `cohort_mentors` only for a finished cohort (ended enrollments, no active one); the application never produces one on another cohort.
- T5: on SWE, Intake A (15 active, 1 ended) and Intake B (9 active) can be ended; the finished Evening Intake has Mark Mentor (on the track) and Milo Mentor-Coordinator (removed from the track 65 days ago, track-mentor period 16 in `tracks.sql`).
- T6: the cohort's dialog is `end-enrollment-dialog.ts` with an optional `cohort` setting (own title, texts, `end-cohort-*` ids); the menu item and `endCohortDialog` live in `track-enrollments.ts`; `cohortNotActive` added to `core/problem.ts`.
- T2: the frontend tests work through the DOM only (`track-cohort-end.spec.ts`); no dialog component exists yet, T6 names it.

## Red tests

Commit: `00bb894` (requirements, roadmap, contract, stub, plan, red tests, usage record), 2026-12-10, the owner's "да, коммить".

## Decisions

- 2026-12-10: Path gate confirmed: the goal, the approach above and the stages on `feature/cohort-end`.
- 2026-12-10: "Cohort is in essence a union of several enrollments; actions on cohorts are bulk operations on enrollments … so a cohort really needs no status."
- 2026-12-10: "I want to get rid of the footnote about not being able to remove a mentor of a cohort in this same change."
- 2026-12-10: Ended enrollments stay in their cohort and a cohort with them is not deleted, as the requirements already say.
- 2026-12-10: "I plan to reorganize and redraw the track page as a whole after we finish the tracking core, the table of cohorts and enrollments included, so we do with minimal visuals in this change."
- 2026-12-10: No audit entry of the cohort's end itself (the recommendation, accepted with the approach).
- 2026-12-10: Add a roadmap item on reorganizing the track page, "described as a reorganization of the track page, without concrete proposals".
- 2026-12-10: Ending a cohort with no active enrollment is 409 `cohort-not-active` ("ok, 409 cohort-not-active"), so that a caller whose date and outcome were not applied learns it.
- 2026-12-10: An end date that does not suit every active enrollment ends none (all or nothing); any of the three outcomes is allowed; no return of a whole cohort at once: a mistaken end is undone enrollment by enrollment, a known limitation ("agree with 2-4").
- 2026-12-10: No mention of a cohort status in the requirements, not even as out of scope: "why write about a cohort status in out of scope if we decided at design that a cohort needs no status? It suggests the status was just postponed."
- 2026-12-10: A mentor of a cohort with no enrollment at all is still not removed from the track; when a finished cohort has an active enrollment again, its mentors no longer on the track are removed from it automatically, audited; a mentor who left the track stays listed with the finished cohort without a mark of its own ("agree").
- 2026-12-10: UI minimal: "End cohort" on each cohort with an active enrollment; the number of enrollments it ends in the dialog is a rule with a scenario ("a rule, add COH-8.3").
- 2026-12-10: Review of the requirements, findings applied as recommended ("agree, apply"): a refused end date is explained in the dialog without closing (COH-8.4), no new contract field for the latest start date; the number of cohorts of a candidate mentor counts only cohorts that have not finished (COH-10, ENR-10); roadmap items refer to the tracking core without item numbers, and the new item does not cite the idea of mentors as a filter.
- 2026-12-10: Plan gate: "оставляем, одобряю план и контракт, вариант (a)": the mentors of a finished cohort stay after leaving the track (the rule as approved), the plan and the contract approved, and the descriptions of `addCohortEnrollments`, `enrollStudent` and `returnEnrollment` each get one sentence on the removal of the cohort's mentors from outside the track.
- 2026-12-10: "запиши в роадмапу пункт пересмотреть то, что менторы остаются на когортах и энроллментах после снятия с трека. не уверен, что это нужно": added as an idea in `docs/roadmap.md`, "Mentors kept after leaving the track, reconsidered".
- 2026-12-10: COH-9.6 read the removed user's history as a coordinator without `USERS_READ` (403); USR-10 is unambiguous, so per **Tests** in `docs/process.md` the test engineer changed that read to an administrator, every assertion kept (no owner decision needed).
- 2026-12-11: Backend checkpoint (T3, T4): asked why `CohortMentorRemovals` and not `CohortService` (answer: `CohortService` already depends on `EnrollmentService`, which needs the removal too, so a shared component avoids a cycle); "одобряю, коммить".
- 2026-12-11: Interaction run findings and T6 details: "согласен, 5 исправь, остальное в issues, детали ок": the stray space in "15 students , 1 ended" fixed in this change; the rest went to GitHub issues: #77 (target size in the enrollments table), #78 (focus to `body` after Cancel on a dialog opened from a menu or popover, the "End cohort" dialog included), #79 (the Bombadil properties `noHttpErrorCodes` and `target-size`); the label-in-name finding was already #67 and #73 (a comment added to #67), the tooltip already #68. The list of details of T6 accepted as it is.
- 2026-12-11: Review findings: "согласен, исправляй все пять": all five minors fixed (wrong-role test under COH-1.2, `CohortsControllerTest` for the binding of `endCohort`, a finished cohort in the menu test, the dialog's data a union by `kind`, the Javadoc wrap).
- 2026-12-11: The contract's "An invalid body is answered 400 whoever sends it, before the permission is checked" contradicted PLT-10.1: "согласен, исправляй во всех трёх и строку 25": fixed in `enrollStudent`, `endCohort` and `endEnrollment` (the body folded into the order of checks after the permission), and `ActiveEnrollments.java:25` wrapped.
- 2026-12-11: Verification accepted: "принимаю, коммить".
- 2026-12-11: Screens: "экраны сам смотреть в этот раз не буду, правка маленькая. находки interaction рана давай проверим, надо понять, приносит ли bombadil пользу": the owner does not look at the screens this time; `manual-tester` checked every finding of the interaction run by hand.

## Handover

- Waiting for: stage 7 (the owner accepted the work and the commit of the review fixes: "принимаю, коммить").
- To read: nothing more.
- Documents changed (since `8088245`): `api/openapi.yaml` (the order of checks in `enrollStudent`, `endCohort`, `endEnrollment`); `backend/.../tracks/ActiveEnrollments.java`; tests `CohortsEndpointTests.java`, new `CohortsControllerTest.java`, `frontend/.../track-cohort-end.spec.ts`; `frontend/.../end-enrollment-dialog.ts`, `track-enrollments.ts`. Committed with the review fixes.
- State: every review fix done; no re-review (small fixes). `verifier` scope `all`: backend 1017 tests PASS, frontend format, lint, 649 tests, build PASS, check-docs, requirements tests and trace (344 of 344, 4 manual) PASS.
- Stage 7, after the commit: no new decision expected (no architectural choice beyond the existing lock and the derived "finished"); no guide passage proposed; delete the roadmap item "End of a cohort" (`docs/roadmap.md:21`), this plan and `.screens/cohort-end/`.

## Agents

| Agent | Model | Id | Phase | Context |
|---|---|---|---|---|
| reviewer | opus | a1037c8e9eb57941b | spec review | 95k |
| backend-dev | default | a739cc1ddd1f30ae4 | T1 | 89k |
| test-engineer | default | a715f7e27c1b9890c | T2 | 154k |
| backend-dev | default | a084282f3568f996b | T3, T4, T5 | 170k |
| test-engineer | default | af18f99e629366961 | COH-9.6 fix | 25k |
| verifier | default | af4053d324183edfe | backend | 14k |
| frontend-dev | default | a1283a8b1a000c1a1 | T6 | 69k |
| manual-tester | default | af79dbe7d89c1b667 | screen run | 65k |
| manual-tester | default | a26e618b29cbe666d | interaction run | 56k |
| manual-tester | default | aa3701ded0c865dea | interaction findings by hand | — |
| frontend-dev | default | a48768c2c8ac85353 | T6 subtitle fix | 49k |
| reviewer | default | ab13b0987b983f754 | review | 163k |
| test-engineer | default | a3a47b14cfd830714 | review fixes 1-3 | 69k |
| frontend-dev | default | afc624067edb52234 | review fix 4 | 46k |
| backend-dev | default | a90d07761e5005877 | review fix 5, contract text | 44k |
| verifier | default | abfd0a45b5d110972 | all | — |
