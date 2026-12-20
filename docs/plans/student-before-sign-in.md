# The invitation of a student before they sign in

Branch: `feature/student-before-sign-in`
Roadmap item: Next, 2. **The invitation of a student before they sign in:** the email of a user with no linked identity corrected by whoever may enroll on the track of their active enrollment, closing the open invitation and creating one for the new email, with an email if the first had one, audited with the old and the new address; after the first sign-in the email never changes. The same people correct the first and the last name of such a user, audited as a profile change; after the first sign-in the profile is the student's own, as now (owner's decision, 2026-12-17). Until then a wrong email cannot be corrected (Known limitations of enrollments). Touches user administration, invitations and enrollments.
Requirements approved: 2026-12-20 "правила одобряю"

## Scope

**Goal.** A coordinator, or anyone who may enroll on a track, who enrolled a new student with a wrong email or name corrects it on the student's active enrollment while the student has not signed in, instead of ending the enrollment and enrolling the student again, which leaves extra entries in the histories. After the first sign-in the email never changes and the profile is the student's own.

**Approach.** A new operation of the contract on the enrollment, like `/enrollments/{id}/invitation-link` (INV-22), with the same access and refusals: `student-signed-in`, `enrollment-not-active`, `student-not-eligible`, 403 for callers who may not enroll on the track (ENR-1). Nothing is corrected on an archived track: it never has an active enrollment (TRK-5), so `enrollment-not-active` covers it.

- **Email:** the open invitation is closed and one is created for the new email, sent by email if the first was. The new email is checked as in ENR-19 (`user-exists`, `invitation-exists`). Audited with the old and the new address.
- **First and last name:** saved by the rules of USR-8, audited as a profile change.

An administrator corrects through the enrollment too, since `ENROLLMENTS_MANAGE` allows it on any track; no separate operation in user administration. The UI stays minimal, where the invitation link is shown on the track page today (roadmap item 3 redraws that page later).

**In:** both corrections, contract, backend, minimal UI, tests. **Out:** changing the email of a user who has signed in; correcting from the user page.

Expected requirements touched: USR-8, USR-18 and the Out of scope of user administration; a new requirement next to INV-22; the Known limitation on the email in enrollments; the action catalog of audit.

## Requirements

- Added: ENR-20 (correcting a new student before they sign in, ENR-20.1 to ENR-20.9), ENR-21 (the correction on the track page, ENR-21.1, ENR-21.2), IEM-3.5.
- Removed: INV-22.5 and the archived-track sentence of INV-22: an archived track never has an active enrollment (TRK-5), so the case cannot arise.
- Changed: ENR-1 and the Purpose, ENR-7.1 (refusals of a correction), the Known limitations (the line on the uncorrectable email removed) and the Out of scope of enrollments; USR-1, USR-8 and the Out of scope of user administration; INV-6; IEM-2, IEM-3, IEM-5, IEM-10; AUD-7 (new `USER_EMAIL_CHANGED`, and the rows of the profile change and of the invitation actions).

For the plan stage: the contract of `/enrollments/{id}/invitation-link` still says the link is read on an archived track and lists `track-archived` for a new link; align it with INV-22. The test `INV-22.5` in `StudentInvitationLinkEndpointTests` loses its scenario and is removed (its state is built by fixtures the API cannot produce).

## Design

**No mockup.** The correction is one more item in the enrollment's action menu and a form dialog of the pattern the new student dialog already follows (ENR-7); no row or card packs new values.

**Contract** (task T1):
- `PUT /api/v1/enrollments/{id}/student`, operationId `correctEnrollmentStudent`, tag Enrollments. Body `EnrolledStudentCorrection`: `firstName` (required), `lastName` (optional or null: clears it), `email` (required), `sendEmail` (optional boolean). The same limits as `NewStudentCreate`. The client always sends all three values; the server compares them with the stored ones.
- 200 `CorrectedEnrolledStudent`: `enrollment` (`TrackEnrollment`, as the track's list gives it, the invitation included) and, only when an invitation took the place of the old one, `link`, `expiresAt` and `invitationReused` (as `NewStudentEnrollment`). `Cache-Control: no-store` always (INV-9).
- Errors: 400, 401, 403, 404, and 409 `EnrolledStudentCorrectionConflict`, checked in this order: `enrollment-not-active`, `student-signed-in`, `student-not-eligible`, `invitation-exists` (the student's own open invitation grants another role, any correction), `user-exists`, `invitation-exists` (an open invitation for the new email grants another role), `email-unavailable` (`sendEmail: true` and no mail server, as the other operations with `sendEmail`). Checked as the other enrollment operations: permission (403), parameters and body (400), enrollment (404), relation (403 `forbidden`), conflicts.
- With `sendEmail: true` an email is requested only when an invitation took the place of the old one (IEM-3); otherwise the flag is ignored.
- **INV-22 alignment:** the `GET .../invitation-link` description loses "Also on an archived track"; `EnrollmentInvitationReissueConflict` loses `track-archived`, and the backend drops that check (unreachable, TRK-5).

**Names in the list:** `EnrolledStudent` gets `firstName` (required) and `lastName` (optional, absent when empty) besides `name`, so that the correction dialog is filled with the current values; the list already shows the joined name to the same callers, so nothing new is exposed (added in T3, found by T2).

**Schema:** no migration expected (users, invitations and audit need no new column or constraint). If the backend finds one needed, it is a new migration, never `V1`, and it is reported at the plan gate.

**Backend** (task T3): the correction follows the module boundaries and the serialization that ENR-19 (new student) and INV-22/INV-23 already use, so that ENR-20.8 and ENR-20.9 hold; a correction that changes nothing writes nothing (AUD-4). Audit: `USER_PROFILE_UPDATED` for changed names, the new `USER_EMAIL_CHANGED` (old and new email) for a changed email, capital letters included; the revocation and the creation or reuse of an invitation are audited as INV-6, INV-2 and ENR-19 do, with the caller as the actor. No entry in the track's history. Sample center: on a track a coordinator persona coordinates, at least one student who has not signed in with an open invitation with a latest email, one with an open invitation without one, and one with no open invitation (add what is missing).

**Frontend** (task T4): ENR-21 in `features/enrollments`, a dialog next to the end and new-student dialogs; after a response with a link, the existing link view (INV-19); refusals per ENR-7.1 and ENR-21.2.

## What the tests rely on

- Menu item on an eligible enrollment (ENR-21): label "Correct student", `testId` `enrollment-menu-correct`, shown with the copy-link and new-link items, on the same enrollments (active, active track, student not signed in), for a user who may enroll.
- Dialog: title "Correct student"; fields labelled "First name", "Last name", "Email", filled with the student's current values; checkbox labelled "Send the invitation email" (as the new student dialog), present only per ENR-21.1; submit button "Save", cancel button "Cancel".
- The client sends `sendEmail` only when the checkbox is shown, with its value.
- After a 200 with `link`: the link view of the new student flow (INV-19). After any 200: the enrollments reloaded.
- User history (USR-10): `USER_EMAIL_CHANGED` reads "Email changed: {old} → {new}", in the style of "Profile updated: …" in `features/users/history-text.ts`.
- ENR-21.2 messages: `user-exists` "This email belongs to another person in MentorHub." and `invitation-exists` "This email or the student's invitation is in use with other roles."; the dialog stays open with the entered values.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| T1 Contract for the correction and the INV-22 alignment, stubs, build green | ENR-20, INV-22 | backend-dev | done |
| T2 Red tests: backend ENR-20.1 to ENR-20.9, IEM-3.5, the changed scenarios; frontend ENR-21.1, ENR-21.2, ENR-7.1; remove INV-22.5 | all added and changed | test-engineer | done |
| T3 Backend: `firstName`/`lastName` in `EnrolledStudent` (contract and mapping), the correction, audit, the drop of the archived-track check in the new link, the sample center | ENR-20.*, IEM-3.5, AUD-7 | backend-dev | done |
| T4 Frontend: menu item, dialog, link view, refusals, history text of `USER_EMAIL_CHANGED` (after T3) | ENR-21.*, ENR-7.1 | frontend-dev | done |

- T3 (backend-dev): backend green, 1131 tests. `EnrolledStudent.firstName` is required but may be null (a signed-in user may have none), `lastName` absent when empty; `CorrectedEnrolledStudent` has `link`, `expiresAt`, `invitationReused` only when an invitation replaced the old one. Locks: open invitations for the old and new email by lower-case email, then the student row; a lost race on the unique email index is 409 `user-exists`. Sample center: Cora's Software Engineering track has Ines (open, latest email), Theo and Arjun (open, no email), Maya (no open invitation); Maya's history has a `USER_EMAIL_CHANGED` entry by Cora (fixed misspelt `maya.lindkvist@`). `student-not-eligible` message for another role: "The student holds another role; only an administrator corrects their account."
- T3 changed `EnrollmentsControllerTest` (no scenario id) mechanically: the `DirectoryUser` constructor and `"firstName": "Ivan"` in its strict JSON, required by the contract. No assertion of behavior changed; named in the final report.

- Pre-fill assertion added by test-engineer to the detail test "sends the three values and the email choice, ..." (no id), and `enrolledStudent()` in `test-data.ts` got `firstName`/`lastName`. The contract text of `EnrolledStudent.firstName` was clarified by the coordinator ("a student who has not signed in always has one").
- T4 (frontend-dev): `correct-student-dialog.ts` new, `track-enrollments.ts`, `history-text.ts`. "Correct student" is the first menu item (an existing test without id fixes the order of the others). It also added `firstName: prefix` to the fixture of `track-mentor-students.spec.ts` (ENR-15), a mechanical type fix with no assertion changed: a test with an id changed by a developer, to name in the final report. Details chosen: dialog description and hint texts, link view first line "The student is corrected: {name}.", the refusal snackbar texts, `email-unavailable` under Email, an expired invitation counts as open, names trimmed, an empty last name sent as "".
- Screen run 20261220-2002: every state as the requirements say; doubtful: the link field of the link view is scrolled to the end of the URL (as the other link views). Not reached: `invitation-exists`, narrow width, dark theme. All of the developer's manual steps 1 to 8 covered by it (Ines: steps 2 to 5; Arjun: 6; Maya: 6; taken email: 7; Maya's history: 8), so no numbered run.
- Interaction run 20261220-2012 (`.bombadil/runs/2026-12-20T15-06-47/report.md`): no violation in the new code; repeated ones are the DEV-3 widget (label-content-name-mismatch), the target size of the existing `student-link`, and a tooltip in the Mentors area; singles not checked. No backend restart needed.

- Review (reviewer, base `0490c83`): NON-BLOCKING; all five findings fixed under the owner's go-ahead: (1, major) slice tests of `correctEnrollmentStudent` in `EnrollmentsControllerTest` (403, binding, strict JSON with and without the link, `no-store`); (2) the IEM-3.5 test moved into `NewStudentEmailTests`, `StudentCorrectionEmailTests` deleted; (3) `EnrolledStudent.firstName` description is "`null` when they have none"; (4) the dialog on Signal Forms, the email check shared in `shared/email/email-format.ts` by the correction, new student and invite dialogs; (5) the hint reads "The open invitation is closed and you get an invitation link for the new email." api-lookup confirmed that SQLSTATE 23505 becomes `DuplicateKeyException` (spring-jdbc 7.0.9, `SQLStateSQLExceptionTranslator`). Re-review (sonnet): no findings.
- Found outside the change (for the owner): the contract's `additionalProperties: false` is not enforced; unknown body properties are ignored on every operation. backend-dev recommends an issue now and strict binding as a separate change.
- Verification `all`: PASS (backend 1138 tests, frontend 719 tests, lint, format, build, check-docs, trace 388 of 388).

- 2026-12-20 owner: the unknown-property binding is already an idea in `docs/roadmap.md` (Ideas); nothing to file. The link view shows the link from its start ("исправляем показ ссылки"): `features/invitations/link-view.ts` scrolls the field back to the start after selecting, with an ordinary test in `link-view.spec.ts`; frontend verification PASS (720 tests).

## Partial work

## Notes for later tasks

- T1 (backend-dev): stub `EnrollmentsController.correctEnrollmentStudent` answers 501. The contract also got `HistoryAction.USER_EMAIL_CHANGED` with `emailChange {from, to}` (`EmailChange`), and the backend `UserAuditAction.USER_EMAIL_CHANGED`, `UserChange.EmailChanged(oldEmail, newEmail)`, its mapping and the mixin (needed by `ContractEnumsTests` and the history validation). No migration: `audit_log.action` is free text.
- T1 choices: `lastName` absent, null or blank clears it; `sendEmail: true` without a mail server is 409 `email-unavailable` on every correction, as the other `sendEmail` operations; `link`, `expiresAt`, `invitationReused` present together or absent.
- For T3: write `EmailChanged` on any change, capital letters included; `CorrectedEnrolledStudent` needs a `@JacksonMixin` with `@JsonInclude(NON_NULL)`; `noStore()` on the response; drop the track-archived check of the new link.
- T2 (test-engineer): backend tests in `StudentCorrectionEndpointTests` (ENR-20.1 to 20.7), `StudentCorrectionConcurrencyTests` (20.8, 20.9 twice), `StudentCorrectionEmailTests` (IEM-3.5), helpers `correct(...)`, `correctionBody(...)` in `StudentInvitationApi`; frontend `track-enrollments-correction.spec.ts` (ENR-21.1, ENR-21.2, ENR-7.1 and two detail tests) and one case in `history-text.spec.ts`. INV-22.5 removed. The frontend tests do not assert the pre-filled names yet: once `EnrolledStudent` has `firstName`/`lastName`, test-engineer adds that to a detail test.
- For T4: `history-text.ts` holds a stub `case 'USER_EMAIL_CHANGED': return 'Email changed';` from T2, to replace with the real text (its comment removed).
- For T4: after regenerating the API models the exhaustive switch in `features/users/history-text.ts` fails until it handles `USER_EMAIL_CHANGED`.

## Red tests

Commit: the commit "test: red tests for correcting a new student before they sign in (ENR-20, ENR-21)" on this branch (see `git log`).

## Decisions

- 2026-12-20 (coordinator, under the owner's go-ahead): `EnrolledStudent` gets `firstName` and `lastName` so the dialog is pre-filled; splitting `name` is lossy and a coordinator has no `USERS_READ`.

- 2026-12-20: the owner goes without the usual stops: "я хочу смотреть только финальный результат, поэтому иди без привычных остановок. коммить по процессу. спрашивай меня, если возникает проблема с требованиями ..., если возникнет неразрешимая проблема с окружением, если не находится хорошее решение". So the plan gate, the backend checkpoint and the screen look are not stops; commits are made as the process says.

- 2026-12-20: goal, approach and path `feature/student-before-sign-in` confirmed, not split ("подтверждаю").
- 2026-12-20: an administrator needs no separate operation on the user page; corrections go through the enrollment.
- 2026-12-20: correcting on an archived track is pointless ("а в чём смысл пытаться исправить зачисление на архивном треке?"); after review, `track-archived` is dropped from ENR-20, since an archived track has no active enrollment.
- 2026-12-20: an open invitation with the student role and another role "is not a business case": one phrase in the statement (409 `invitation-exists`, as INV-22), checked in the common refusal scenario.
- 2026-12-20: a taken new email is refused as in ENR-19, and an open invitation with only the student role for it is used as ENR-19 does ("по рекомендации").
- 2026-12-20: an email that differs only in capital letters is stored as entered, keeps the invitation and is audited ("по рекомендации").
- 2026-12-20: without an open invitation only the email changes ("без приглашения только email"); a new link is given afterwards as INV-22.
- 2026-12-20: the invitation email is a choice in the correction form ("флажок в форме"), on when the student's invitation had an email, off otherwise, shown only when the email is changed ("согласен показывать только при изменении email").
- 2026-12-20: review findings applied as recommended ("всё по рекомендации"): a student with any other known role is `student-not-eligible`; parallel corrections and new students with one email give it to one user; without an open old invitation an open invitation for the new email is left as it is; the last name may be cleared; the email choice only when an open invitation will be replaced; no entry in the track's history.
- 2026-12-20: ENR-20.6 keeps only a coordinator of another track ("оставь только координатора другого трека").
- 2026-12-20: the impossible archived-track case of INV-22 is fixed in this change, not as an issue ("отдельный issue не добавлять - делаем тут").

## Handover

- Waiting for: the owner's acceptance of the final result (report in the conversation: built per requirement, the verification, open items).
- State: T1 to T4 done, review and re-review done, verification `all` passes; the owner's link-view fix done; all committed.
- Documents changed: the requirements, contract and plan as in the red-tests commit `ef758eb`; later only `api/openapi.yaml` (`EnrolledStudent.firstName`/`lastName`, their descriptions).
- Open questions: none.
- On acceptance: stage 7: delete the roadmap item, this plan and `.screens/student-before-sign-in/`; no decision or guide passage expected; commit with the usage record; then `/pr`.
- On remarks: brief the owning agent with them, then re-verify.

## Agents

| Agent | Model | Id | Phase |
|---|---|---|---|
| reviewer | (definition) | a10e616e0c882ac77 | spec: requirements review |
| backend-dev | (definition) | a8f2f49987f4b1b4c | plan: T1 contract |
| test-engineer | (definition) | a3bc1a4777bc63a04 | tests: T2 red tests |
| backend-dev | (definition) | a8f2f49987f4b1b4c | implementation: T3 (context 155k, next task to a fresh agent) |
| test-engineer | (definition) | a62f09a3a7b0e59ed | tests: pre-fill assertion |
| frontend-dev | (definition) | ab6554eb2db70dda7 | implementation: T4 |
| manual-tester | (definition) | ac2fe6cf4e2ccc366 | implementation: screen run |
| manual-tester | (definition) | a1095a13b952834e7 | implementation: interaction run |
| reviewer | (definition) | a8803d6ae9bdb646b | review |
| api-lookup | (definition) | a93326300138685fa | review: DuplicateKeyException |
| backend-dev | (definition) | ae5694e6398f123be | review fixes |
| test-engineer | (definition) | a94899a7429db1be6 | review fix: IEM-3.5 move |
| reviewer | sonnet | a75862054c7a347ee | re-review |
| verifier | (definition) | a3cc6a1a9d91b2011 | verification all |
