# Mentors kept after leaving the track, reconsidered

Branch: `feature/mentors-leave-track-records`
Roadmap item: Next, 1. **Mentors kept after leaving the track, reconsidered:** today a mentor removed from a track stays recorded as a mentor of its ended enrollments and its finished cohorts, who led them (ENR-13, COH-9), and a finished cohort that has an active enrollment again loses such mentors then, audited. The owner is not sure this is needed.
Requirements approved: 2026-12-16, with the start of `/feature`: "Двигайся без привычных гейтов для меня, я буду смотреть только финальный результат. Спрашивай меня если потребуется изменение требований, обнаружится нерешаемая проблема с окружением или нарушение процесса." Taken as approval of the requirements as they stand, the audit of the end (one entry naming the mentors, an entry per mentor removed from a finishing cohort) included.

## Scope

**Goal:** after leaving a track, a mentor is recorded nowhere on it, and what belongs to the past does not depend on the current state.

**Approach** (the owner's choice of 2026-12-16, replacing the cascade at leaving the track confirmed at the path gate): mentor assignments describe only the present. An enrollment loses its mentors when it ends; a cohort loses its mentors when it finishes (the end of its last active enrollment, its end, or taking out or moving away its last active enrollment while it has ended ones). A finished cohort and an ended enrollment get no mentor (409). A returned enrollment comes back without mentors of its own. So leaving the track needs no special rule: a mentor whose enrollments and cohorts have all finished no longer has any. Who led whom is kept only in the histories: the entry of an enrollment's end names the mentors who led it, and the removal of each mentor of a finishing cohort is an entry of its own.

In:
- Enrollments (ENR-4, 5, 6, 7, 9, 13, 15, 16, 17), cohorts (COH-3, 7, 8, 9, 11) and the AUD-7 catalog.
- One line in decision 0005: the audit log is not a source of data for the system's behavior; a history the product needs is a model of its domain.
- The roadmap: "Former students of a mentor" rests on a domain history of mentorship; the item "Mentors kept after leaving the track, reconsidered" leaves the roadmap.

Out:
- A domain history of mentorship and showing who led an ended enrollment: deferred to "Former students of a mentor".

## Requirements

- Enrollments: ENR-16 (the end removes the enrollment's mentors and, when the cohort finishes, the cohort's; an ended enrollment has none), ENR-16.1, 16.7; ENR-9 and ENR-9.6 (an ended enrollment gets no mentor); ENR-4, ENR-5 and ENR-5.5, ENR-15 and ENR-15.5 (ended enrollments have no mentors, are not listed under a mentor); ENR-6 and ENR-6.4 (the end's entry names the mentors); ENR-7 (the mentor's enrollments on the track page are active only); ENR-13 and ENR-13.10 (no special rule for leaving), ENR-13.11 removed; ENR-17 and ENR-17.1 (a return comes back without mentors of its own), ENR-17.5 removed; ENR-2, the purpose and the known limitations follow.
- Cohorts: COH-9 (a cohort that finishes loses its mentors; a finished cohort gets none, 409 `cohort-not-active`), COH-9.6 and COH-9.7 rewritten, COH-9.8 added (the race of an end with an assignment); COH-11 and COH-11.1; COH-3, COH-7, COH-8 and the purpose follow.
- Audit: AUD-7, the details of `TRACK_ENROLLMENT_ENDED` and `USER_ENROLLMENT_ENDED` (the mentors of the enrollment and its cohort at the end), the new `USER_STUDENT_ENROLLMENT_ENDED` in each such mentor's history, and the triggers of the mentor removals.
- Also ENR-10.2 and COH-10.2 (a GIVEN that became impossible), COH-9.8 widened and COH-9.9 added (parallel ends of a cohort's last enrollments).

## Design

For the plan stage:
- The contract: the assignment, removal and candidates of a cohort's mentors get 409 `cohort-not-active`; the history entries of an enrollment's end carry its mentors; the descriptions of the end, the return, `removeTrackMentor`, the cohort operations and the audit actions (near line 2458 of `api/openapi.yaml`) change.
- No migration: there is no production database. The sample center (`backend/src/main/resources/db/sample/`) must hold no mentor on an ended enrollment or a finished cohort, with the entries the application would have written (the ends naming their mentors, the removals from finished cohorts); Daniel Kim and Milo Mentor-Coordinator, removed from their tracks, are among them.

For the code:
- The owner waives the stops of stages 3 to 6 for this change (approval above): the coordinator goes on through the plan gate, the backend check and the screens without stopping, and stops only for a change of the requirements, an environment problem it cannot solve, or a breach of the process. Commits follow the process (red tests, backend, the verified work, stage 7).
- Backend: who led an ended enrollment is not kept anywhere but the audit entries; nothing reads the audit log to decide behavior (decision 0005). The removal of the mentors happens in the same transaction as the end, the take-out, the move or the cohort's end, and the serialization of one cohort's changes (COH-9, COH-11) uses the locking the enrollments and cohorts modules already use for their races; the developer names in its report what it locks.
- Frontend: the history texts of the end entries name the mentors from the entry's details, and the new `USER_STUDENT_ENROLLMENT_ENDED` gets a text in a mentor's history, following the existing pattern of `history-text.ts`. The mentor controls of a finished cohort and of an ended enrollment are not offered (the server answers 409); what the screens already do is kept where it fits.
- No mockup: no screen gains a layout choice; the changes are texts and controls that disappear.

## What the tests rely on

- The contract of task 1: problem type `cohort-not-active` on the assignment, removal and candidates of a finished cohort's mentors; the details of `TRACK_ENROLLMENT_ENDED` and `USER_ENROLLMENT_ENDED` carrying the mentors; the action `USER_STUDENT_ENROLLMENT_ENDED`.
- Frontend history texts: the test engineer follows the wording pattern of the existing cases in `history-text.spec.ts` and writes the strings it chose into Notes for later tasks, for `frontend-dev`.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| 1. Contract: COH-9 409 `cohort-not-active` on a finished cohort's mentor operations and candidates, the mentors in the end entries' details, `USER_STUDENT_ENROLLMENT_ENDED`, the changed descriptions; stubs keep the build green | COH-9.7, ENR-6.4, AUD-7 | backend-dev | done |
| 2. Red tests for every new or changed scenario; removed ENR-13.11 and ENR-17.5 lose their tests | all in Requirements | test-engineer | done |
| 3. Backend: an end removes the enrollment's mentors and, when the cohort finishes, the cohort's; a take-out or move that finishes a cohort, and COH-11, too; 409 on an ended enrollment and a finished cohort; the audit entries; the serialization of one cohort's changes; ENR-4, 5, 7, 15 show ended enrollments without mentors | ENR-4, 5, 6, 7, 9, 13, 15, 16, 17; COH-3, 7, 8, 9, 10, 11; AUD-7 | backend-dev | done |
| 4. Sample center: no mentor on an ended enrollment or a finished cohort, with the entries the application would have written (checkpoint: backend green, owner waived the stop) | screens of ENR-6, COH-9 | backend-dev | done |
| 5. Frontend: history texts of the end entries and `USER_STUDENT_ENROLLMENT_ENDED`; no mentor controls on a finished cohort or an ended enrollment | ENR-6.4, COH-9.7, ENR-9.6 | frontend-dev | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Notes for later tasks

- Task 1: `mentors` (HistoryActor[]) on HistoryEntry and TrackHistoryEntry, on every end entry (possibly empty), sorted by name case-insensitive then id, each mentor once; both mappers stub it as `null` (`TODO(mentors-leave-track-records T3)`), the JSON mixins leave a `null` out. `UserChange.StudentEnrollmentEnded` and its mapping exist, nothing writes it. For task 3: `TrackChange.EnrollmentEnded` and `UserChange.EnrollmentEnded` need the mentor ids in the audit details, names resolved at read time as `person()` does.
- Task 2, for backend-dev: several tests build their state through the API (assign, then end); ENR-5.5 gives the student the MENTOR role too so the end does not lock them out; COH-11.1 expects exactly 12 audit entries (7 existing, 3 `USER_STUDENT_ENROLLMENT_ENDED`, 2 for the cohort removal); ENR-13.10 expects exactly 2 entries on the removal from the track. ENR-16.7 is racy by nature (red 9 of 10).
- Task 2, for frontend-dev: the API models are regenerated by `npm run generate:api` (ignored by git). `history-text.ts` has a stub case `USER_STUDENT_ENROLLMENT_ENDED` returning `''`, replaced in task 5. Texts the tests expect (names joined with `, `, no suffix when `mentors` is absent or empty):
  - `USER_ENROLLMENT_ENDED`: `Ended the enrollment on QA · Quality Assurance on 29 Jun 2026: Expelled; mentors: Mia Mentor, Max Mentor`
  - `TRACK_ENROLLMENT_ENDED`: `Ended the enrollment of Sam Student on 29 Jun 2026: Withdrawn; mentors: Mia Mentor, Max Mentor`
  - `USER_STUDENT_ENROLLMENT_ENDED` with a cohort: `The enrollment of Sam Student on QA · Quality Assurance, in the cohort Spring 2026, ended on 29 Jun 2026: Graduated`; without: `The enrollment of Sam Student on QA · Quality Assurance ended on 29 Jun 2026: Withdrawn`
- Task 2: no frontend test of the hidden mentor controls of a finished cohort or an ended enrollment, since no scenario covers them; task 5 gives them ordinary tests if it changes them.

- Task 3: serialization of one cohort's changes uses the existing lock on the track's row (`TrackDirectory.lockForEnrollment`), taken by every operation involved; no new lock. Mentors are stored in the audit details as `mentorIds` (sorted by id), names resolved at read time; an entry without `mentorIds` reads as empty. The end entries are written before the cohort removals. `CohortRepository` dropped its `NOT_FINISHED` filter from `isMentorOnTrack` and `countMentoredCohorts`.
- Task 3, details chosen by the developer (for the owner's list at the end): the `detail` of 409 `cohort-not-active` on a cohort's mentor operations is "The cohort has finished; add an active enrollment to it to change its mentors."; when one move empties several cohorts, their removal entries come in no fixed order between cohorts.
- Task 3: a COH-9.9 assertion read a single value as a list (ClassCastException on every run); fixed by test-engineer as a test defect against an unambiguous requirement, then a formatting fix in the same file. `spotless:apply` reformats test files too: check that a test diff is whitespace only.
- Task 4, for frontend-dev: the sample center shows every new history text: end entries naming several mentors (Lily Barnes: 4), one (Henry Ellis: Daniel Kim), two (Owen Fisher: Mark Mentor, Milo Mentor-Coordinator), none (Rosa Delgado); `USER_STUDENT_ENROLLMENT_ENDED` with and without a cohort; the cohort mentor removals at a finish (Evening Intake). Look at those people, Mark Mentor, Milo Mentor-Coordinator and the Software Engineering track history.
- Task 4, details chosen by the developer: Noah Bennett's earlier end names Mark Mentor and Paul Becker and removes them; after his return he is led through Intake A only. The removals from the Evening Intake come microseconds after Owen Fisher's end. The sample's `mentorIds` sort by uuid in SQL, which matches Java's order only because all user ids share one prefix.

- Task 5, details chosen by the developer: the end texts join the mentors with ", " after "; mentors: ", no ending when none; a finished cohort's menu keeps "Add students" and loses "Assign mentors"; an ended enrollment on My enrollment reads "No mentors on this enrollment" where an active one without mentors keeps "You have no mentor to contact yet"; a finished cohort shows no "No mentors" label (COH-8).

## Red tests

Commit: 2b67b59 (requirements, contract, plan, red tests: backend 39 red, frontend 4 red, trace 351 of 351).

## Decisions

- 2026-12-16: "мне кажется, что историю энроллмента в отношении снятых [менторов] надо восстанавливать либо из аудита либо из отдельной истории, а не отталкиваться от текущего состояния. а то получается, что исторические данные зависят от текущих"
- 2026-12-16: the audit log stays a record for people to read; a history the product relies on is a domain model (agreed with the approach: "Подход подтверждаю").
- 2026-12-16: "Показывать список того, с чего ментор будет снят."
- 2026-12-16: "Миграция не нужна, т.к нет продакшн базы. Нужна только правка sample center, если к нему это применимо"
- 2026-12-16: no known limitation that the removal from the track cannot be undone: "Ничто в требованиях не намекает на то, что ментор может вернуться на неактивный энроллмент"
- 2026-12-16: no known limitation about a stale list in the confirmation (it would close nothing); the other review findings applied as recommended.
- 2026-12-16: the mentors leave an enrollment when it ends and a cohort when it finishes, instead of the cascade at leaving the track: "Да, давай третий вариант" (asked which approach is simpler later on: keeping things as they are, or removing the mentors both when they leave the track and when an enrollment ends).
- 2026-12-16: the audit as recommended, one entry of the end naming the mentors and an entry per mentor removed from a finishing cohort (proposed with the third option; not answered separately, to be confirmed at the requirements gate).
- 2026-12-16: second review applied as recommended ("Давай по твоим рекомендациям"): the end's entry names every assigned mentor, marked ones included, and the end is also written into the history of each of those mentors (`USER_STUDENT_ENROLLMENT_ENDED`); the ends, take-outs and moves of one cohort's enrollments are serialized.
- 2026-12-16: one entry per enrollment in the mentor's history also when a whole cohort ends ("Пусть будет запись на каждое зачисление"); the entry names the enrollment's cohort, if any ("Да").
- 2026-12-16: removing a former mentor from a finished cohort stays 409 `cohort-not-active`, like an ended enrollment (explained; no objection).

- 2026-12-16 (coordinator, under the owner's waiver of the stops): the COH-9.9 assertion that read one value as a list was fixed by the test engineer as **Tests** in `docs/process.md` says for an unambiguous requirement, without the owner; the reviewer flagged it as a blocker for lack of the owner's approval, and it goes to the owner in the final report.
- 2026-12-16 (coordinator, under the waiver): review findings accepted as recommended: the "No mentors" label only on a cohort that has not finished, the duplicated menu spec folded into `track-cohort-end.spec.ts`; screen-run findings: the ended enrollment's mentor text without "yet", the README count of Mark Mentor's students (30 to 29).

## Review

- Screen run (manual-tester): all four developer steps PASS (Lily Barnes's history, Milo's history, Evening Intake menu, Intake A menu); findings: "yet" on an ended enrollment (fixed, re-check PASS), README count (fixed); the coordinator cannot open `/users/<id>` (existing admin-only route, not this change).
- Interaction run (8 runs, `.bombadil/runs/2026-12-16T17-27-48/`), not checked by hand: `label-content-name-mismatch` on `.py-1` in 6 of 8 runs, on screens this change did not touch too; `target-size` of "Students of Alma Admin-Mentor" in 3 of 8; one 400 `validation-failed` on an enrollment end in 2 of 8 (a random invalid end form, refused by the server); single-run focus, tooltip and popover-scroll findings. 23 refused 409 `mentor-leads-enrollments` on removing a track mentor. The run changed the dev data: the backend needs a restart before the owner looks.
- Review (reviewer): blocker (the COH-9.9 test change, see Decisions), major ("No mentors" on finished cohorts, fixed), minors (duplicated spec, fixed; plan state, fixed here). Serialization, the dropped filter, the audit entries, the contract, decision 0005 and the sample center checked with no issue.
- Verification (verifier, all): backend verify 1033 tests PASS; frontend format, lint, 667 tests, build PASS; check-docs, requirements tests and trace (351 of 351) PASS.

## Handover

- Waiting for: the owner reads the final report and the branch (the owner waived the stops of stages 3 to 6).
- To read: `git diff main...feature/mentors-leave-track-records`; the open items in Review above.
- Documents changed:
  - changed `docs/requirements/enrollments.md`, `docs/requirements/cohorts.md`, `docs/requirements/audit.md`: mentors leave an enrollment at its end and a cohort when it finishes; the end entries name them.
  - changed `docs/architecture/decisions/0005-audit-log.md`: the log is a record for people, not a source of data.
  - changed `docs/roadmap.md`: the item leaves Next; "Former students of a mentor" rests on a history of mentorship.
  - changed `api/openapi.yaml`: 409 `cohort-not-active` on a finished cohort's mentor operations, `mentors` on end entries, `USER_STUDENT_ENROLLMENT_ENDED`.
  - changed `README.md`: Mark Mentor leads 29 students in the sample center.
- State: all tasks done, reviewed, verification green. Stage 7 follows: no new decision, no guide passage, the roadmap item is already gone; the plan and `.screens/mentors-leave-track-records/` are deleted.
- Open questions: the COH-9.9 test change (Decisions); the interaction run's unchecked findings.
- On approval: `/pr`, then `/usage-review`.
- On remarks: `/feature mentors-leave-track-records` from this commit's plan (restore it from git).

## Agents

| Agent | Model | Id | Phase |
|---|---|---|---|
| reviewer | definition | a64666beac06d5b36 | spec |
| backend-dev | definition | aa2f07b3ee7eb7d69 | plan (task 1) |
| test-engineer | definition | a77cc1d3e9c92be12 | tests (task 2) |
| backend-dev | definition | a260eb04437ce4a40 | implementation (task 3) |
| test-engineer | definition | a9791f022e3e864f5, a38af3164a26efef4 | implementation (COH-9.9 test fixes) |
| backend-dev | definition | a7cbd968775f19cdc | implementation (task 4) |
| frontend-dev | definition | ace2b04014f17a886 | implementation (task 5), review fixes |
| manual-tester | definition, haiku | a3a17f147ff2b4269, a265c414e07739834, a7d70143d3b32d5a0 | implementation (screen run, re-check, interaction run) |
| reviewer | definition | a3f498815a5c204a8 | review |
| verifier | definition | ac3703bfda36e5697 | review |
