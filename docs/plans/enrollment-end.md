# End of an enrollment

Branch: `feature/enrollment-end`
Roadmap item: Next 2, "End of an enrollment: an enrollment ends with its outcome, and stays in the student's and the track's history. Decides whether a student reads their own enrollment by a permission of the student role, as a mentor reads their students, which depends on whether there is a grace period (Access lifecycle). An ended enrollment keeps its mentors, so that it stays known who led the student, but the relation gives the mentor no access to the student after the end. A mentor is not assigned to the enrollment of a student who is disabled or no longer holds the student role. Out of scope: the result of the job interview, what happens to the student's access. Touches enrollments and audit."
Requirements approved: 2026-12-08 "требования подтверждаю"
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

- Added: PLT-5.2 (a missing or invalid time zone stops the application), ENR-16 Ending an enrollment (16.1–16.5), ENR-17 Returning an ended enrollment (17.1–17.5), ENR-5.5, ENR-6.4, ENR-9.6, ENR-11.4, ENR-15.5, COH-3.4.
- Changed statements: PLT-4 (the client configuration names the center's time zone), PLT-5 (the time zone is required), ENR-1 (ending and returning need what enrolling needs), ENR-2, ENR-4, ENR-5, ENR-6, ENR-7, ENR-8, ENR-9, ENR-11, ENR-13, ENR-15; COH-3, COH-4, COH-9; AUD-7 (four new actions, `TRACK_ENROLLMENT_MENTOR_REMOVED` also written by a return); the permissions table of PERM.
- Changed scenarios: PLT-4.1 (the configuration names the time zone), ENR-1.6 (end and return of an unknown enrollment), ENR-7.1 (`enrollment-not-active`).
- New problem type: `enrollment-not-active`. New fields: the end date and the outcome (`GRADUATED`, `EXPELLED`, `WITHDRAWN`); new status `ENDED`.

## Design

**Contract** (`api/openapi.yaml`, before any code, C-2):
- `EnrollmentStatus` gains `ENDED`; a new `EnrollmentOutcome`: `GRADUATED`, `EXPELLED`, `WITHDRAWN`.
- The enrollment schemas returned by `listTrackEnrollments`, `listMyEnrollments` and the enrollment after a mentor change gain `endDate` (`format: date`) and `outcome`, present only on an ended enrollment. `listMentoredEnrollments` (ENR-11) returns active ones only, so its schema needs no new field.
- `POST /api/v1/enrollments/{id}/end`, body `EnrollmentEnd` {`endDate` (date, required), `outcome` (required)}: 200 with the enrollment after the change; 400 `validation-failed`, 403, 404, 409 `enrollment-not-active` / `track-archived`.
- `POST /api/v1/enrollments/{id}/return`, no body: 200 with the enrollment (also for an active one, which records nothing, ENR-17.3); 403, 404, 409 `student-already-enrolled` / `track-archived`.
- New problem type `enrollment-not-active`, also on the mentor operations of ENR-9 and the mentor candidates (ENR-9.6).
- The cohorts' schema carries the number of ended enrollments beside the active ones (COH-5, decided on the review); the rail shows "N students, M ended".
- `ClientConfig` gains required `timeZone` (IANA id, decision 0008).

**Schema:** into `V1__schema.sql`, not a new migration (the owner: "В V1__schema.sql"). An enrollment gains its status `ENDED`, `end_date date`, `outcome`, `ended_by`, `ended_at timestamptz` (the moment recorded; ENR-5 orders by `end_date`, then `ended_at`, latest first). A return clears all four. The rule "one active enrollment per student" must stay a database guarantee for `ACTIVE` only.

**Decision 0008, in this change:** required `mentorhub.center.time-zone` (the application fails to start without a valid one; `Asia/Yekaterinburg` in dev and Compose), a `Clock` bean in that zone used for "today" in ENR-16; `InvitationEmailResubmission` takes `Instant` from that `Clock` instead of `Instant.now()`; the client takes "today" in `ClientConfig.timeZone` for the End dialog and for the Enroll dialog (today `toIsoDate(new Date())` in `enroll-student-dialog.ts`).

**Concurrency:** an end, a return, an enrollment of the same student, mentor and cohort changes of the enrollment, a removal of a mentor from the track and the archiving of the track take effect one after another (ENR-16.5, 16.7, 17.4–17.6): serialize on the rows the existing operations already lock, as ENR-9.4 and ENR-13.7 do; no server error on a race.

**Screens** (approved mockup `.screens/enrollment-end/mockups/track-enrollments.html` variant D, `.screens/enrollment-end/mockups/my-enrollment.html` variant A; texts are taken from the mockups):
- Track page, enrollments table: Student | Start date | End date | Cohort | Mentors | actions. The outcome badge after the student's name, before the marks; no badge on an active row, whose End date is "—" (screen-reader "Not ended"). Ended rows tinted; their only action the Return icon button, with a confirm dialog; an active row's menu: Assign mentor, End enrollment, Take out of <cohort>.
- End dialog: a form dialog like Enroll, with End date (today in the center's zone unless changed) and Outcome as a select.
- Mentors card, a mentor's enrollments: the same badge beside the name, columns Student, Email, Started, Ended; the count "N students" counts active ones only.
- My enrollment: a block per enrollment, active first; an ended block's contacts collapsed behind "Show contacts"; with only ended enrollments the line "You have no active enrollment. Your earlier enrollments are below."
- Refusals (ENR-7.1): a message and the list reloaded, texts in the mockup.

## What the tests rely on

- API: the operations, schemas and problem types above, as the contract will name them.
- Dates: the server's "today" comes from the `Clock` bean; tests fix it. The end date boundary is inclusive on both sides (start date and today); for a start date ahead, the current date is the earliest end date (ENR-16.6).
- Ordering of ENR-5: active first, then `endDate` desc, then the moment recorded desc.
- Screen texts (from the mockups): headers "Student", "Start date", "End date", "Cohort", "Mentors"; badges "Graduated", "Expelled", "Withdrawn"; "—" with screen-reader "Not ended"; row action labels "Return enrollment of <name>" and "Actions for <name>"; menu items "Assign mentor", "End enrollment", "Take out of <cohort>"; End dialog title "End the enrollment of <name>?", fields "End date" and "Outcome", buttons "Cancel" and "End enrollment"; Return confirm title "Return the enrollment of <name>?", button "Return enrollment"; snackbars "Enrollment of <name> ended", "Enrollment of <name> returned"; the rail "N enrollments" and a cohort's "N students, M ended"; My enrollment "Show contacts" / "Hide contacts" with `aria-expanded`, and the line for only ended enrollments.
- Sample data: the sample center gets ended enrollments of each outcome, a cohort whose enrollments have all ended, a student with an ended and an active enrollment, and a student with only ended ones.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| 1. Contract and schema (`V1__schema.sql`), `ClientConfig.timeZone` | all, as shape | backend-dev | done |
| 2. Red tests, first pass | all new and changed scenarios, PLT-4.1, PLT-5.2 | test-engineer | done |
| 3. Backend: the center's zone and `Clock` (0008), `InvitationEmailResubmission` on it | PLT-4.1, PLT-5.2, existing invitation tests | backend-dev | done |
| 4. Backend: end and return, their effects on lists, counts, mentors, cohorts, history and audit | ENR-1.6, ENR-4, 5.5, 6.4, 7.1, 9.6, 11.4, 13.10, 15.5, 16.x, 17.x, COH-3.4, COH-4, COH-5, AUD-7 | backend-dev | done |
| 5. Sample data of the changed screens (checkpoint: backend green) | — | backend-dev | done |
| 6. Frontend: track page (table D, End and Return dialogs, rail counts, mentors card), My enrollment (A), "today" from `ClientConfig.timeZone` in both dialogs | ENR-7, ENR-8, ENR-7.1 | frontend-dev | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

<!-- Written by an agent stopped by the context budget, under a heading with its task; a fresh agent continues from it. Deleted when the task is done. -->

## Notes for later tasks

<!-- From the developers' reports ("Notes for the next task"): what a fresh agent must know and cannot see in the plan or the diff. One line each, with the task it comes from. -->

- Task 1: `EnrollmentService.end` and `returnToActive` are stubs throwing `NOT_IMPLEMENTED` (task 4).
- Task 1: every builder of `TrackEnrollmentItem` and `OwnEnrollment` passes `null`, `null` for `endDate`/`outcome`; `StoredEnrollment` does not read the new columns yet (task 4).
- Task 1: `CohortService` passes `0` for `endedEnrollmentCount` in both places it builds a `CohortItem` (task 4, COH-5).
- Task 1: `SystemController.TIME_ZONE = "UTC"` stands in until task 3 adds `mentorhub.center.time-zone`.
- Task 1: nothing writes the four new audit actions yet; task 4 adds `record*` methods to `TrackEnrollmentHistory` and `UserEnrollmentHistory`; the outcome goes into the audit details as the enum's name (a `String`, so tracks and users do not know the enrollments enum).
- Task 1: the generated frontend client changed: `ClientConfig.timeZone` and `Cohort.endedEnrollmentCount` are required, the history enums gained values; frontend fixtures may stop type-checking until the test engineer or task 6 updates them.
- Task 1: `SystemControllerTest.nameVersionAndConfigurationArePublic` (PLT-4.1) is red on `timeZone`; it carries a scenario id, so the test engineer updates it.
- Task 1: an end checks a bad body (400) first, then permission, enrollment (404), relation (403), `track-archived`, `enrollment-not-active`, and the end date against the start date and today last (400 naming `endDate`); a return checks `track-archived` before `student-already-enrolled`.
- Before the red commit, `frontend-dev` added the four history texts ("Ended the enrollment on <track> on <date>: <outcome>", "Enrollment on <track> returned to active", "Ended the enrollment of <student> on <date>: <outcome>", "Returned the enrollment of <student> to active"); `OUTCOME_LABELS` is exported from `users/history-text.ts` and imported by `tracks/track-history-text.ts`: task 6 may move it to a shared place for the screens' badges.
- Task 2: tests fix "today" through `support/TestClock` (a `@Primary` mutable `Clock` in `Asia/Yekaterinburg`, imported by `@EndpointTest` and `@IntegrationTest`, not by `ControllerSliceTest` or the dev-profile tests); task 3's production `Clock` must be injectable by type `Clock`.
- Task 2: PLT-5.2 expects the failed start to name `mentorhub.center.time-zone` (or `timeZone`): task 3 binds it through `@ConfigurationProperties` or equivalent, so Spring's failure report names it.
- Task 2: the ENR-7.1 end spec opens the Outcome select by clicking its label and picks `[role=option]` "Graduated"; it assumes no default outcome and confirm buttons "End enrollment" and "Return enrollment". If the select opens otherwise, the interaction may change, not the scenario (a stop, per Tests in `docs/process.md`).
- Task 2: ENR-16.5 expects exactly one 200 and one 409; ENR-17.4 accepts 200 or 201 for the winner.
- Task 2: `TestEnrollments.end(...)` ends an enrollment in the database; the effect tests (ENR-5.5, 9.6, 11.4, 13.10, 15.5, COH-3.4) use it.
- Task 1: no `end_date >= start_date` check in the schema, since ENR-16.6 allows an end before a start date still ahead; `enrollments_end_ck` keeps the four end columns all null on `ACTIVE`, all set on `ENDED`.
- Task 3: the center's zone is `CenterProperties` (`system.internal.center`, a `ZoneId` bound to `mentorhub.center`), the `Clock` bean `centerClock` beside it; `infra/compose.yaml` has no backend service, so the zone is set in `application-dev.yaml` and the test configuration only.
- Task 3/4: "today" in a service is `LocalDate.now(clock)`; `ControllerSliceTest` has no `Clock` bean, so a controller must not take one.
- Task 4: the track's list is now paged in memory over enrollments (a student may have several on one track); several enrollments of one student: active first, then latest end date, then latest start date.
- Task 4: an ended enrollment lists its cohort's mentors too, as those who led it (track's list and My enrollment).
- Task 4: `endDate` errors read "must not be after the current date", "must not be before the start date", "must not be before the current date".
- Task 5: where the sample data shows the new states: Software Engineering (Intake A: Lily Barnes EXPELLED beside active ones; Evening Intake: only Owen Fisher WITHDRAWN), Quality Assurance (Henry Ellis GRADUATED, mentor Daniel Kim, no longer on the track), Frontend Development, archived (the Student persona WITHDRAWN with Mark Mentor), Mark Mentor's card (ended enrollments he led), My enrollment as the Student persona (active QA block and ended Frontend block); Noah Bennett's enrollment 3 was ended and returned (history only).
- Task 5: the state "only ended enrollments" of My enrollment has no account to sign in with (Henry Ellis has none); task 6 covers its line with an ordinary test in `my-enrollment-page.spec.ts` (owner: "вариант а").
- Task 5: `SampleCenterDataTests.everyCohortCountMatchesItsEnrollments` (no scenario id) now compares a cohort's list with active plus ended counts.
- Task 6: `OUTCOME_LABELS` is in `shared/enrollment-outcome/outcome-labels.ts`, the badge `shared/enrollment-outcome/outcome-badge.ts`; "today" in the center's zone is `shared/date/today.ts` with `ClientConfigService.timeZone`; `app-track-enrollments` gained an optional `trackName` input, `date-field` a `calendarLabel` input.
- Task 6: My enrollment keeps today's page for a single active enrollment; ended blocks are collapsed, except the first when there is no active one. Screens seen by the developer: `.screens/enrollment-end/run1/` (not seen: track page at 390 px, dark theme, Mentors card expanded, archived track, another track's coordinator, loading and error states, comparison with the mockup).
- Task 6: an active row has an "Assign mentor" icon button plus an "Actions for <name>" menu (End enrollment, Take out of <cohort>), against the mockup's single menu, because the specs in `track-enrollments.spec.ts` around lines 432–512 click "Assign mentor" in the row; owner to decide.
- Task 6: `track-cohorts-details.spec.ts:430` (has an id) expects the rail "5 students"; the approved mockup says "N enrollments"; the only red frontend test (634 of 635).
- Tests of details (second pass, 2026-12-08): 10 tests added, no real bug found.
- 2026-12-08, review round 1 ("да, по рекомендации"): fixed 1 (mentor removal only on an active enrollment of an active track), 2 (unique contact ids, one template on My enrollment), 4 (contract: order of one student's enrollments), 5 (decision 0008: where the zone is set), 6 (backend guide: "one clock" narrowed to instants SQL writes, "today" from the `Clock`, decision 0008; owner agreed to the passage), 7 (frontend guide: `timeZone`), 8 (`EnrollmentService` comments), 9 (anonymous test dropped, malformed bodies moved to the new `EnrollmentsControllerTest` slice); not fixed: 3 (badge classes, not confirmed by `api-lookup`), 10 (N+1 in `mine()`, small). Re-review (`sonnet`): clean.
- 2026-12-08, test counts ("да прямо сейчас давай поправим"): the counts 963/935/661/946 disagreed because the backend verification ran with `-q`, which hides Maven's `Tests run:` summary, while the report templates asked for counts, so agents summed `surefire-reports` with their own scripts. Fixed in this change: `docs/development/backend.md` Verification writes the log to `backend/verify.log` (ignored) and reads its tail in a second call; counts come only from Maven's summary line (`verifier.md`, `test-engineer.md` templates). The allow rule of `.agents/plugins/mentorhub/hooks/guard-bash.mjs` for the redirect was refused to the coordinator by the permission classifier: left to the owner.

## Red tests

Commit: 5c8ed10 (requirements, contract, schema, stubs, red tests, decision 0008, tooling fixes)

## Decisions

<!-- One line per decision of the user, in their words. What is the agent's own stays out of this list. -->

- 2026-12-07: Path: the stages, `feature/enrollment-end`; the split into this change, `feature/cohort-end` and `change/mentor-student-eligible` ("подтверждаю, разбиение подходит").
- 2026-12-07: A student reads their enrollments in any status: "пусть читают энроллменты в любом статусе - если в дальнейшем студенты всё-таки смогут заходить в систему после окончания энроллмента, то они будут видеть завершённый энроллмент, а если grace period не будет вовсе, то и скрывать ничего не нужно". No permission of the student role is added.
- 2026-12-07: The outcomes are `GRADUATED`, `EXPELLED`, `WITHDRAWN`: "на данный момент этого набора хватит".
- 2026-12-07: An enrollment is ended (and returned) by a coordinator of the track and an administrator: "завершает координатор и админ".
- 2026-12-07: Ending a cohort at once and returning an ended enrollment are in scope of the tracking core, not ideas: "не вижу смысла выносить балковые завершения и возврат завершённого вне scope". The return is in this change; ending a cohort is the next one.
- 2026-12-08: "1, 2, 4, 5, 6 по рекомендации": (1) on a return, the mentors of the enrollment who are no longer mentors of the track are removed from it, recorded as removals; (2) a cohort with only ended enrollments is not deleted (`cohort-not-empty`); (4) the enrollments of a track narrowed to a mentor include the ended ones they led, while the number of their students counts only active ones; (5) an ended enrollment shows the contacts of the mentors of it and of its cohort to its student; (6) an enrollment is returned whatever the student's status or roles.
- 2026-12-08: "3 подтверждаю": an end is recorded at once, with an end date in the past or today, never later; an end scheduled for a later date is a roadmap idea.
- 2026-12-08, on the review, "1–4 по рекомендации, 5 — оставляем возврат здесь": (1) an enrollment whose start date is still ahead is ended from the current date; (2) the cohorts carry the number of ended enrollments too, deletion is offered only to a cohort with none at all, and only an active enrollment is taken out; (3) the outcome is seen by everyone with `ENROLLMENTS_READ` or `TRACKS_READ`, accepted as a known limitation; (4) a mentor of a cohort whose enrollments have all ended stays a mentor of the track, a known limitation decided with the end of a cohort; (5) the return stays in this change despite the size (21 new scenarios).
- 2026-12-08: an ended enrollment keeps two facts: the end date, a day the caller gives, and the moment the end was recorded. A student's ended enrollments (ENR-5) are ordered by the end date, then by the moment the end was recorded, latest first: "да, вноси". The end date is stored as a date, not as a timestamp cut to a day by the client.
- 2026-12-08: "вариант (a)": no filter by status in this change; the track's list shows all enrollments with the end date and outcome of ended ones; the filter comes with The enrollments list in full. Rules such as "a mentor leads only active enrollments" are applied by the server, never as a client's parameter.
- 2026-12-08: "вноси 13.10, 11.4 оставляем, Former students в roadmap": ENR-13.10 and the sentence of ENR-13 reworded (a mentor whose enrollments on the track have all ended may be removed from it and stays recorded as their mentor); ENR-11.4 stays, a mentor leads only active enrollments; a list of a mentor's former students, giving no access to their data, is a roadmap idea.
- 2026-12-08: the loss of that decision between sessions is a weakness of the workflow, not a memory: "в память не надо, это выглядит как слабое место самого воркфлоу. запиши рядом с идеей ограничетелей для агентов"; added to the roadmap's ideas.
- 2026-12-08, plan stage: the schema goes into `V1__schema.sql` ("В V1__schema.sql"); a mockup of the track page's enrollments table and of My enrollment ("Макет двух экранов").
- 2026-12-08: the center's time zone is decision 0008, through `/decision` ("да, оформляй через /decision"): required `mentorhub.center.time-zone`, the application does not start without it ("Не стартует"), `Asia/Yekaterinburg` in dev and Compose; a `Clock` bean, `ClientConfig.timeZone` for the client's "today".
- 2026-12-08: this change also brings `InvitationEmailResubmission` (`Instant.now()` without the `Clock`) and the enroll dialog's "today" (the browser's date) under decision 0008: "да, включай обе правки в это изменение".
- 2026-12-08, mockups round 3: screen 1 variant D ("совмещённый вариант вида енроллментов - когда дата начала и окончания в раздельных колонках, но бейдж статуса енроллмента находится рядом с именем студента, а не с датой окончания"), screen 2 variant A ("мокап варианта А My Enrollments подходит"); the designer's questions "1–7 по рекомендации, карточку ментора оставляем": the outcome is a select; the rail says "N enrollments"; no caption under a mentor's count; emails in the track tables stay plain text; the badge colours as drawn; the line "You have no active enrollment. Your earlier enrollments are below."; no "Active" badge on an active row; the mentors card's list styled like D.
- 2026-12-08, plan gate: "план утверждаю"; PLT-4 gains the center's time zone ("PLT-4 дополняй"); PLT-5 and PLT-5.2 added by the coordinator with it; the text of PLT-4, 4.1, 5, 5.2 approved: "PLT подтверждаю".
- 2026-12-08: `backend-dev` edited `V1__schema.sql` (in main) with a Python script in the shell, which `guard-bash.mjs` did not recognize; the edit itself was the owner's decision. Fixed in this change ("1"): `guard-bash.mjs` treats a write by an interpreter as a mutation, and `backend-dev.md` says a migration is edited only with Edit or Write, and one in main only after the owner's word, applied or allowed by the owner.
- 2026-12-08: the designer drew the track page without reading it (shell `ls` refused, the refusal read as a ban on looking at code): fixed in this change, "нет, прямо здесь исправляем": the refusal of `guard-designer-bash.mjs` names `Glob`, `Grep` and `Read`; `ui-designer` reads the screen it changes or reports `BLOCKED`; `/feature` names those screens in the brief and sends back a mockup report that did not read them.
- 2026-12-08, implementation: `mentorhub.center.time-zone` accepts any `ZoneId`, fixed offsets included ("вариант а"); no check against region ids.
- 2026-12-08, checkpoint: the backend of tasks 3–5 approved ("бэкенд одобряю, коммить"); the state "only ended enrollments" of My enrollment gets no second student account, its line is covered by a frontend test ("вариант а").
- 2026-12-08, task 6 ("1 да, 2 по макету"): the rail's "All enrollments" reads "N enrollments", `track-cohorts-details.spec.ts:430` changes to "5 enrollments"; an active row has the mockup's single "Actions for <name>" menu (Assign mentor, End enrollment, Take out of <cohort>), the id specs of `track-enrollments.spec.ts` change only their interaction.
- 2026-12-08, screen runs ("по рекомендации"): to `frontend-dev`: the Mentors card footer counting ended enrollments as students (A); the tooltip left visible on the narrow Mentors card (D); the Return dialog text as in the mockup, its role as other confirmations; the outcome badge right after the name in the Mentors card; the collapsed My enrollment card's spacing and the "Contacts" weight; "M ended" bold in the rail. Pre-existing: the cut mentor line of the rail (B) and the aria-label mismatches of the rail's mentor buttons and the account menu (C) go to GitHub issues. Accepted: the other differences from the mockup, the developers' details, the target-size hit, no further interaction runs.
- 2026-12-08, owner's look: ended rows get no background tint, the outcome badge marks them ("эта подсветка лишняя, т.к. у законченных энроллментов уже есть бейджи их статуса"); a change from mockup D.
- 2026-12-08: the tooltip left visible on the narrow Mentors card is pre-existing and goes to an issue ("да, заводи issue"): #74; #72 and #73 hold B and C.
- 2026-12-08, owner's look at the screens: no further remarks, task 6 accepted ("экраны посмотрел, коммить").

## Handover

<!-- Overwritten before every stop for the user, not appended to: it holds the state now. -->

- Waiting for: the owner: (a) the allow rule for the new verification command in `.agents/plugins/mentorhub/hooks/guard-bash.mjs` (`ALLOW_REDIRECT_PATTERNS`), which the coordinator may not edit; (b) acceptance of the verified change and the commit of the review round, the test-count fix, this plan and the usage record; then stage 8.
- Stage: review loop done; `verifier` scope `all` green before the test-count fix: backend 974 of 974 (Maven summary), frontend 641 of 641, format, lint, build, check-docs, requirements tests 64 of 64, trace 334 of 334 (4 manual). The test-count fix changed only documents, an agent template wording and `.gitignore`; the new verification form is not yet run by an agent.
- Next: after (a), a `verifier` run with scope `backend` checks the new form end to end (no prompt, Maven's summary in its report); on acceptance, commit; then stage 8 of `docs/process.md`: delete the roadmap item, this plan and `.screens/enrollment-end/`; show the owner; commit on their word; then `/pr`, `/usage-review`.
- To read: this plan; `git status`.
- Documents changed: since 5c8ed10: `api/openapi.yaml` (listTrackEnrollments order), `docs/architecture/decisions/0008-center-time-zone.md`, `docs/development/backend.md` (Database clock line; Verification form), `docs/development/frontend.md`, `.claude/agents/verifier.md`, `.claude/agents/test-engineer.md`, `.gitignore`, this plan.

## Agents

<!-- Agents can be continued only within the session that started them; a new session starts fresh ones from this plan. Context is the size from the agent's last completion notification. Model is the `model` parameter of the call, or else the `model:` line of the agent's definition. -->

| Agent | Model | Id | Phase | Context |
|---|---|---|---|---|
| reviewer | (definition) | aad899e86a31d227b | spec: requirements review | 89k |
| ui-designer | (definition) | af1a843e14980b752 | plan: mockups, rounds 1–2 | 329k |
| ui-designer | (definition) | aab2b3fdfe4f7741b | plan: mockups, round 3 | 174k |
| backend-dev | (definition) | a857b74fe188b20f2 | plan: task 1, contract and schema | 152k |
| general-purpose | sonnet | a443b9a313fed4e96 | plan: migration guard in guard-bash.mjs | 47k |
| test-engineer | (definition) | afe55da9ff0daafc1 | plan: task 2, red tests | 160k |
| frontend-dev | (definition) | a1ea7b3736db1ebce | plan: history texts before the red commit | 53k |
| backend-dev | (definition) | a73c6f8237ed91b35 | implementation: tasks 3–4 | 172k |
| backend-dev | (definition) | a040cead4f7e5b5ea | implementation: task 5, sample data | 131k |
| frontend-dev | (definition) | aacd63f8aaf7dd1a3 | implementation: task 6 | 209k |
| test-engineer | (definition) | aa3d3cda9acd0eb88 | implementation: task 6 spec fixes | 39k |
| frontend-dev | (definition) | a2011cd05be75f8c7 | implementation: task 6 single menu, fix round | 89k |
| manual-tester | (definition) | abc2372d5517d2b6f | implementation: screen run | 116k |
| manual-tester | (definition) | a6cb786650c87d94f | implementation: interaction run | 37k |
| manual-tester | haiku | a5f8d37108606a60a | implementation: re-check of fixes | 75k |
| test-engineer | (definition) | aff0873ab9a15c562 | review: tests of details | 78k |
| reviewer | (definition) | a5e5c00d927f6de08 | review: round 1 | 207k |
| api-lookup | (definition) | a0a438c77b1da5d39 | review: helm classes() | — |
| frontend-dev | (definition) | af7e58d507fb68f5b | review: round 1 fixes | 58k |
| backend-dev | (definition) | a2670daa6e0630056 | review: round 1 fixes | 69k |
| reviewer | sonnet | a57460f3ff293948f | review: re-review | 29k |
| verifier | (definition) | a0399b5c1a88b48e0 | review: scope all | 19k |
