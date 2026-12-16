# Access lifecycle

Branch: `feature/access-lifecycle`
Roadmap item: Next 2, "**Access lifecycle:** a student whose study has ended loses access as the product decisions below say. Out of scope: reading feedback and grades in the grace period, until those exist. Touches enrollments, authorization, user administration and audit."
Requirements approved: 2026-12-16 "требования одобряю, переходи к feature"

## Scope

Goal: when a student's study ends, their access closes by itself, without an administrator disabling them by hand; data is kept. Today little depends on it, since the student role grants no permission, but notes, feedback and assignments will rest on it.

Approach, as confirmed at the path gate:

- No grace period, at least for now (the owner: "я не думаю, что grace period нам нужен. по крайней мере, сейчас"). Every outcome closes access at once.
- When an enrollment ends (ENR-16) and the student has no active enrollment left, the student role is removed; a user left without roles is disabled with the existing reason that matches the outcome: `GRADUATED` → `GRADUATED`, `EXPELLED` → `EXPELLED`, `WITHDRAWN` → `LEFT_PROGRAM`. Audited, with the person who ended the enrollment as the actor.
- Symmetric return of access: when the user was disabled by the end of their study, and not by an administrator, returning the enrollment (ENR-17) or enrolling them again (ENR-2, with such a former student among the candidates, ENR-3) gives back the student role and enables them. A user an administrator disabled is returned only by an administrator, as today.
- Access is changed by stored data (roles and status), not computed from enrollments; the alternative of computed access was set aside.
- PERM-1 is clarified: `USERS_MANAGE` covers direct changes of users; the access lifecycle changes a student's status and role as a consequence of an enrollment action (ENR-16, ENR-17, ENR-2), whoever holds the permission for that action.
- The preliminary product decisions of the access lifecycle in `docs/roadmap.md` leave with this change; the grace period is dropped from them.

Out of scope: a grace period and what a graduate reads in it; coordinators inviting or creating students (roadmap item "Students before they sign in"); access of coordinators and mentors to user data.

Size: about 8 to 10 scenarios expected; if `/spec` finds more, split into closing access and returning it.

## Requirements

- Enrollments: ENR-18 added (access follows the study: ENR-18.1 to ENR-18.5); ENR-2, ENR-3 (former students among the candidates, with marks; ENR-2.3 and ENR-3.1 given more exactly), ENR-7 (student marks only on active enrollments; marks in the candidates dialog), ENR-16 and ENR-17 (cite ENR-18; ENR-17.7 rewritten), Purpose and Known limitations and Out of scope changed; ENR-2.3 retitled.
- Cohorts: COH-11 and COH-11.1 (the end of a cohort closes each student's access).
- Authorization: PERM-1 clarified (`USERS_MANAGE` is direct change; ENR-18 changes are consequences).
- User administration: USR-4, USR-5 cite ENR-18; the out-of-scope line narrowed.
- Audit: AUD-7 rows `USER_DISABLED`, `USER_ENABLED`, `USER_ROLES_CHANGED` widened; no new action.
- Contract (plan stage): `EnrollmentCandidate` gains the student's marks (`disabled`, `studentRole`), its description widened to former students.
- Existing tests that count the entries of a student's history after an end, or assert a student's status after an end, may now see the access entries: the test engineer checks them against the requirements.

## Design

- **Contract.** `EnrollmentCandidate` gains `disabled` and `studentRole`, both required, as `EnrollmentStudent` has them; its description and that of `listEnrollmentCandidates` name the former students (ENR-18). The descriptions of enrolling (`student-not-eligible`), ending and returning an enrollment, and ending a cohort say that the student's role and status change with them (ENR-18), without `USERS_MANAGE`. No new operation, field elsewhere or problem type.
- **Schema.** No migration expected: the reasons `GRADUATED`, `EXPELLED`, `LEFT_PROGRAM` exist, and a former student is computed (no stored flag, decision of 2026-12-16). Only `V1__schema.sql` exists and no database outside the repository holds data, so no backfill of students of enrollments already ended. If the backend finds it needs a schema change (an index included), it stops and asks: the owner decides between `V1` and a new migration.
- **Where the rule lives.** One place in the backend applies ENR-18 for every path: the end of an enrollment, the end of a cohort (per enrollment), the return, and the enrollment. It runs in the same transaction as the enrollment action, and writes `USER_ROLES_CHANGED` before `USER_DISABLED` (or before `USER_ENABLED`), with the same details as an administrator's change and the caller as the actor (AUD-7). No `USERS_MANAGE` check on that path (PERM-1).
- **Known roles.** "A role the running version knows" is decision 0004: roles stored but unknown to the code count as none, both for disabling and for who is a former student.
- **Serialization per student (ENR-18.5).** The existing per-track ordering does not cover two tracks of one student: ends, returns and enrollments of one student must also be ordered by the student (for example a lock on the user's row, taken in one fixed order with the track's lock so that no deadlock appears). The cohort end takes the locks of all its students.
- **Candidates (ENR-3).** The active users with the student role and no active enrollment, plus the former students; each with the marks of `EnrollmentStudent`. A user who holds another known role besides an absent student role is not a former student.
- **Frontend.** The enroll dialog shows the candidates' marks as the enrollments list shows a student's marks (ENR-4); the end dialogs of an enrollment and of a cohort gain the warning sentence; the student's marks show only on active enrollments, in the enrollments of the track and in a mentor's enrollments (ENR-7). No new layout, so no mockup: the marks reuse the existing chips.
- **Sample center.** The sample data follows ENR-18: a student whose enrollments all ended holds no student role and is disabled with the reason of the outcome, unless they hold another role; add one former student disabled as `GRADUATED` who shows as a candidate with a mark, and keep at least one ended enrollment whose student is enrolled again elsewhere.

## What the tests rely on

- The end dialog of an enrollment says: "The student loses access unless they hold another role."
- The end dialog of a cohort, after the number of enrollments it ends, says: "Students lose access unless they hold another role." (changed at review, see Decisions)
- A candidate in the enroll dialog carries the same marks, with the same texts, as a student in the enrollments of the track (ENR-4); an active candidate with the student role carries none.
- An ended enrollment in the enrollments of the track and in a mentor's enrollments shows no student mark, whatever the student's status and roles; an active one shows them as before.
- The access entries of a student's history are the existing `USER_ROLES_CHANGED`, `USER_DISABLED` and `USER_ENABLED`, in that order after the enrollment's own entry.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| 1. Contract: `EnrollmentCandidate` marks and the descriptions above | ENR-3.1, ENR-18.4 | backend-dev | done |
| 2. Red tests, backend and frontend | all below | test-engineer | done |
| 3. Backend: ENR-18 on end, cohort end, return and enrollment; candidates; per-student ordering; audit; sample center (no checkpoint, by the owner's decision) | ENR-18.1 to ENR-18.5, ENR-2.3, ENR-3.1, ENR-17.7, COH-11.1, and existing end and return scenarios that now see access entries | backend-dev | done |
| 4. Frontend: candidate marks, end-dialog warnings, student marks only on active enrollments; after task 3 | ENR-7, COH-8 | frontend-dev | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Notes for later tasks

- Task 1 → task 3: `EnrollmentsMapper.candidatePage` passes placeholder marks (`disabled=false`, `studentRole=true`) so the build compiles; the candidates query must return the real marks and list the former students.
- Task 1 → tasks 2 and 4: the frontend's generated client is stale; once regenerated, `EnrollmentCandidate` requires `disabled` and `studentRole`, and the frontend test data that builds candidates needs them.
- Task 2 → task 3: new tests in `AccessLifecycleEndpointTests`; ENR-16.5 and COH-11.4 now expect `USER_ENROLLMENT_ENDED`, `USER_ROLES_CHANGED`, `USER_DISABLED` (order unpinned); `TestUsers.disable(userId, reason)` added. ENR-2.3 and ENR-3.1 already pass (regression guards); ENR-18.5 is a race and may pass by chance before the code.
- Task 2 → task 4: frontend client regenerated (git-ignored); 5 red specs: end-dialog warnings (enrollment, COH-8.3 cohort), candidate marks in the enroll dialog, student marks only on active enrollments (track list, mentor's students).
- Test engineer's doubt, read by the coordinator against ENR-18: a return gives the student role to the enrollment's student who lacks it, whatever other roles they hold ("gives the student role back to a student who lacks it"; decision of 2026-12-16 on returns). The old half of ENR-17.7 that returned a mentor-only user is dropped; no scenario covers that case. To mention to the owner at the final stop.
- Task 3: ENR-18 lives in `users` (`StudentAccess`, `StudentAccessService`, `StudyEnd`) and in `enrollments` (`StudyAccess`, the one place applying it); lock order: track row, then the students' user rows (`for no key update`) in id order; cohort end locks all its active students. Sample center: Henry Ellis (`GRADUATED`), Lily Barnes (`EXPELLED`), Owen Fisher (`LEFT_PROGRAM`) are former students without roles, disabled by their ends, candidates with a mark; the Student persona ended Frontend Development and is enrolled on Quality Assurance. Lily Barnes's and Noah Bennett's disable comments are gone (an end leaves no comment). Refusal detail of `student-not-eligible`: "Only an active user with the student role or a former student can be enrolled."
- Task 3 → task 4: a former student candidate comes with `disabled=true`, `studentRole=false`.
- ENR-18.1 test fixed by the test engineer, as `docs/process.md` Tests says for an unambiguous requirement: it called `GET /api/v1/me`, which IDN-3.2 exempts; it now calls `GET /api/v1/me/enrollments`. No other test changed after the red commit.
- Task 4: frontend done, uncommitted (`end-enrollment-dialog.ts`, `enroll-student-dialog.ts`, `track-enrollments.ts`, `mentor-students.ts`); format, lint, 660 tests, build pass. The developer could not look at the screens: `stack.mjs start` reported "the process exited" though the backend started (likely `ps lstart` jitter on WSL2, not confirmed; services left running without state files, backend PIDs 568424/569104, frontend 568485/568814).
- Screen run (`.screens/access-lifecycle/20261216-1817/`): all five states as the requirements say; the cohort warning "Their students lose access…" called clumsy, owner decides; the access-ended screen of a former student not reached (no sign-in for one). Covers every screen of the developer's manual check, so no numbered run.
- Interaction run (`.bombadil/runs/2026-12-16T13-21-24/report.md`): `label-content-name-mismatch` (3/4), `target-size` on row hover-links (3/4), `focusKeptWhenOverlayCloses` (2/4), `tooltipOnlyOnHoverOrKeyboardFocus` (2/4), single-run `aria-valid-attr-value` on `#assign-mentor-search` and `noHttpErrorCodes`; none reproduced or compared with main. It changed backend data: restart before the owner looks.
- Review fixes: COH-8 warning test without id, expecting "Students lose access unless they hold another role."; `throughCohort` comment restored; cross-reference comments in `StudentAccessService` and `UserRepository`; sample center: four former students — Henry Ellis (`GRADUATED`), Rosa Delgado (`EXPELLED`, new), Owen Fisher (`LEFT_PROGRAM`) disabled, Lily Barnes active without roles (enabled by an administrator later), so every disabled reason still shows (backend guide, Sample center). No re-review: the fixes were small.
- Verifier, scope all: backend 1033 pass; frontend format, lint, build pass, tests 660 pass on the second run — the first run failed once in `users-list.spec.ts:328` (NG0205, flaky, outside this change); docs and trace pass.
- The contract says "holds no other role", leaving "a role the running version knows" to ENR-18 and decision 0004.

## Red tests

Commit: see `git log` (the commit after the plan gate: requirements, contract, plan, red tests, usage record). trace: 351 of 351 scenarios have tests, 4 manual; backend 31 red in the affected classes, frontend 5 red.

## Decisions

- 2026-12-16: No grace period for now ("я не думаю, что grace period нам нужен. по крайней мере, сейчас").
- 2026-12-16: Access is returned symmetrically, on a return or a new enrollment, only to a user disabled by the end of their study (refined below: by a reason of study); coordinators get no right to invite students in this change.
- 2026-12-16: No separate scenarios for particular role combinations (student-mentor, student-administrator): "система не запрещает явно такие комбинации, но это не бизнесс-кейс"; one generic scenario of a student who keeps another role.
- 2026-12-16: "да, пометки только у активных, причины обучения подходят": student marks only on active enrollments; a user disabled with a reason of study (`GRADUATED`, `EXPELLED`, `LEFT_PROGRAM`) is returnable, no stored flag.
- 2026-12-16: "да, согласен с рекомендациями": a former student with another role is a candidate; a return gives the student role back even to a user disabled for another reason, who stays disabled.
- 2026-12-16: "да, согласен с обеими рекомендациями": a change of a student's roles or status by an administrator at the moment of an end, a return or an enrollment stays a known limitation, not serialized; the end dialogs of an enrollment and of a cohort say that the student loses access unless they hold another role.
- 2026-12-16: Review findings: "1. зачем заменять строку на пометку о grace period, если от grace period отказались? в out of scope должно попадать только то, что в принципе планируется или рассматривается": the out-of-scope line is removed, not replaced.
- 2026-12-16: "да, ограничение и идея в роадмап": correcting an outcome stays a known limitation; an idea in the roadmap for correcting the end date and outcome.
- 2026-12-16: "расформирование не добавляй, остальное по рекомендации": no dissolving of cohorts; the ends, returns and enrollments of one student are serialized (ENR-18.5); the student marks only on active enrollments in the mentor's list too; roles the running version does not know do not count.
- 2026-12-16: "а мы не можем это закрыть тем, что кандидатом может служить бывший студент, у которого нет других ролей вроде ментора или координатора?": a former student holds no known role other than the student role; a user with another role is enrolled again only after an administrator gives the student role.
- 2026-12-16: "про out of scope запиши в роадмап, сейчас это делать не надо": a roadmap idea, not part of this change.
- 2026-12-16: Stored roles and status, with a clarification in PERM-1 ("да, первый вариант с уточнением в PERM-1, поехали").
- 2026-12-16: Plan gate passed: "план и контракт одобряю, переходи к тестам" (no migration, no mockup).
- 2026-12-16: No intermediate stops after the red tests or the backend: "не останавливай после тестов или бэкенда, не буду смотреть промежуточные этапы, только финальный". The owner looks only at the final result. Stops only for a process violation, a conflict with approved requirements, a changed test with an id, a doubt about a requirement, or a broken environment (`NOT RUN`). Intermediate commits (red tests, backend) are allowed: "коммитить можешь, я подтвержу".
- 2026-12-16: Review stop, the owner: "Подтверждаю" to the coordinator's recommendations: the ENR-18.1 test change (`/api/v1/me` → `/api/v1/me/enrollments`, per IDN-3.2) is approved; review findings 2 to 5 are fixed as recommended (drop the COH-8.3 id from the cohort warning test; restore the `throughCohort` comment; cross-reference the two copies of the former-student rule; one sample former student active without roles); the cohort warning becomes "Students lose access unless they hold another role."; the interaction-run violations are not fixed in this change (compare with main, a separate item if they reproduce there); finding 6 at stage 7.
- 2026-12-16: Final stop: "принимаю, коммить и переходи к стадии 7".

## Handover

- Waiting for: stage 7 (accepted by the owner; frontend and review fixes committed with this plan).
- To read: this plan; `git diff 8c1ebe2` (frontend task 4 and the review fixes, uncommitted).
- Documents changed (since the last stop): `docs/plans/access-lifecycle.md`; code: `frontend/.../end-enrollment-dialog.ts`, `enroll-student-dialog.ts`, `track-enrollments.ts`, `tracks/mentor-students.ts`, `track-cohort-end.spec.ts`; `backend/.../StudentAccessService.java`, `UserRepository.java`; `db/sample/users.sql`, `enrollments.sql`.
- State: all tasks done; review fixes applied; verifier `all` green (one flaky frontend test outside the change).
- Open questions: the stack-start failure's cause is not confirmed; the interaction-run violations are to be compared with main outside this change.
- Stage 7 still to do: remove the roadmap item "Access lifecycle" and its preliminary product decisions; no decision or guide rule expected; delete this plan and `.screens/access-lifecycle/`.

## Agents

| Agent | Model | Id | Phase |
|---|---|---|---|
| reviewer | opus | accebd1dc013f8d29 | spec: requirements review |
| backend-dev | default | a669ab1ff5bb8d683 | plan: task 1, contract; implementation: task 3 (151k, done) |
| test-engineer | default | a0963cedbb014172a | implementation: task 2 (151k, done) |
| test-engineer | default | a81b91814f9b4fe74 | implementation: ENR-18.1 test fix |
| frontend-dev | default | aa9f93e431eb08293 | implementation: task 4 |
| general-purpose | sonnet | ab7da4329b1ee4744 | implementation: stack start investigation |
| manual-tester | default | ae4dc63872724589b | implementation: screen run |
| manual-tester | default | ab09aa5c6d5b514cd | implementation: interaction run |
| reviewer | opus | a4f0cbf72d1147caa | review: code review |
| test-engineer | default | abe48fa2840afc6de | review: cohort warning test |
| backend-dev | default | a57d75e994f8f9701 | review: fixes 4 and 5 |
| verifier | default | a326653c89e0b90eb | review: scope all |
