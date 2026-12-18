# Who has signed in, seen by coordinators

> **Run without the usual gates (owner, 2026-12-19): "посмотри план последнего PR, там в decisions есть пункт про то, что я хочу пройти процесс без привычных гейтов. это изменение я хочу пройти в этом же стиле".** As in `feature/students-before-sign-in` (its plan in `b9a2032^`, Decisions, 2026-12-17), the owner looks only at the final result and steps in only for a problem with the requirements, an environment problem that cannot be solved, a coordinator context too large that needs `/clear`, or another critical problem. For this change:
> - Mockup: the coordinator takes the variant `ui-designer` recommends, if a mockup is made, and records it and why in Decisions; no stop.
> - The plan gate, the backend checkpoint and the stop after the screen runs are skipped.
> - Commits on the branch are allowed at the usual points (red tests, finished work), with the usage record; no push, no `/pr`.
> - Findings of `manual-tester` and the interaction run: whatever contradicts the requirements or the mockup, and plain defects, go to `frontend-dev`; the rest is listed in the final report.
> - The developers' lists of details are accepted and shown in the final report.
> - Review findings: blockers and majors are fixed, minors at the coordinator's judgment; every finding is shown in the final report.
> - The stops that stay: a doubt about a requirement, an ambiguous one, a rule to add or change, or a wrong path; a schema change (a migration or a change to `V1`), since last time's rule for it was the owner's for that change only; a test with an id changed by anyone but `test-engineer`, or against an ambiguous requirement; an environment problem a `general-purpose` agent cannot solve (`NOT RUN`, a stack from another checkout); a main session context above about 200k at a record, for `/clear` after the handover; an agent that stops twice without a result, or a task not converging after two fix rounds; any destructive action; the final acceptance; each guide passage at stage 7; push and `/pr` stay the owner's.
> - For `/usage-review`: this change ran with fewer gates than the gated ones, so its cost is not comparable one to one.

Branch: `feature/who-has-signed-in`
Roadmap item: **Who has signed in, seen by coordinators:** the details of a new student's invitation (pending or expired, the expiry, the latest email) in the enrollments of a track, for those who may enroll on it; accepting the invitation also recorded in the history of the track of the student's active enrollment, so coordinators see who activated and when (owner's decision, 2026-12-17). Touches enrollments, invitations and audit.
Requirements approved: 2026-12-19 "требования принимаю"

## Scope

**Goal.** A coordinator who enrolls a new student (ENR-19) sees today only that the student has not signed in yet (ENR-4.5). They cannot tell whether the invitation expired, whether the email arrived, or when the student activated, so they do not know whether to give a new link, send the email again, or do nothing. They need to see it on the track, without an administrator.

**Approach (confirmed at the path gate, 2026-12-18).**

1. In the enrollments of a track, a student with no linked sign-in identity has the details of their invitation: the status of the open invitation (pending, expired, or none open), its expiry, and the outcome of its latest email, in the manner of IEM-9. Only callers who may enroll on the track (ENR-1) see them; for other callers with `ENROLLMENTS_READ` the list is unchanged.
2. A new audited action in the track's history, written with `USER_INVITATION_ACCEPTED` when the accepting user has an active enrollment on the track, with the student in its details, so that the track's history (TRK-7) shows who activated and when.

Rejected: the details read on demand (extending the link read of INV-22) instead of in the list: simpler list, but expired invitations could not be found at a glance, which is the goal.

**In:** ENR-4 and new scenarios next to ENR-4.5, ENR-6, AUD-7; the contract (`EnrolledStudent`, the actions of the track's history); backend, frontend, tests.

**Out:** search, sorting and filters of the enrollments list, a filter by invitation status included (roadmap item "The enrollments list in full"); correcting the email of a student who has not signed in (roadmap item "The invitation of a student before they sign in"); reorganizing the track page.

## Requirements

- Enrollments (ENR): ENR-4 changed (the invitation of a student who has not signed in, for callers who may enroll on the track), ENR-4.6 and ENR-4.7 added; ENR-6 changed (the first sign-in in the track's history), ENR-6.5 and ENR-6.6 added; ENR-7 changed (the state of the invitation on the track page).
- Audit (AUD): AUD-7, the action `TRACK_STUDENT_SIGNED_IN` added.

## Design

- **Contract** (`api/openapi.yaml`, T1): the invitation goes on the enrollment, not on `EnrolledStudent` (which `MentoredEnrollment` and `CohortCandidate` share and which must not carry it): `TrackEnrollment.invitation`, optional, a new schema (e.g. `StudentInvitation`) with `status` (a new enum: `PENDING`, `EXPIRED`, `NONE` for none open), `expiresAt` (present unless `NONE`) and `lastEmail` (the existing `InvitationEmail`, present only when one was requested). `invitation` is absent (not `null`) for a caller who may not enroll on the track (ENR-1), on an ended enrollment, and for a student who has signed in; `NONE` is the only way to say none is open. `TrackHistoryAction` gains `TRACK_STUDENT_SIGNED_IN` with details `user` (the student), the actor the student. The list operation itself and its parameters do not change. Every operation that returns `TrackEnrollment` (the track's list, narrowed by mentor or cohort, as ENR-15 uses it) follows the same rule.
- **Schema:** none expected: the open invitation per email is unique (`invitations_open_email_uq`), the latest email is in `invitation_emails`, `audit_log.action` has no check. If `backend-dev` finds a migration is needed, it stops before writing it: that is a stop for the owner (note at the top).
- **Modules:** the list is built in `enrollments`; the invitation data comes from the `users` module's public interface (`StudentInvitations`, from students-before-sign-in), read for the whole page in one query, not one per row. The access check for "may enroll on the track" is the one ENR-1 and INV-22 already use. The open invitation is the one for the student's email whoever created it; its roles are not looked at (owner, 2026-12-19).
- **Audit of the first sign-in:** acceptance lives in `users` (INV-12), which must not depend on `enrollments`. `users` tells, inside the acceptance's transaction, that the acceptance linked a user's first sign-in identity (an in-transaction event or a callback interface owned by `users`; whichever the backend guide's rules for module communication allow), and `enrollments` writes `TRACK_STUDENT_SIGNED_IN` for the track of the user's active enrollment, if any, in the same transaction: both entries or neither. Accepting again (INV-14), linking another identity to a user who has one (INV-12.2), and reactivation with the identity linked before (INV-12.5) write none.
- **Screens:** the state of the invitation in the enrollments list on the track page (ENR-7), mockup `.screens/who-has-signed-in/mockups/track-enrollments.html`, variant A (Decisions); its "Texts for the tests" section decides where the list below is short; the text of `TRACK_STUDENT_SIGNED_IN` in the track's history (`features/tracks/track-history-text.ts`). Everything else on the page is unchanged.

## What the tests rely on

Taken from the mockup, variant A.

- In the student cell of an active enrollment whose student has not signed in, under the "Not signed in yet" mark, for a viewer who may enroll on the track: one `role="group"` with accessible name "Invitation" per row, plain text lines, icons `aria-hidden`. Absent for other viewers, on ended enrollments and for signed-in students: the row then is as now.
- Invitation line: "Invitation pending until <d MMM y>", "Invitation expired <d MMM y>", "No invitation open" (then no email line).
- Email line, only when email is enabled (IEM-10) and the invitation has a latest email: "Sending email…" (queued), "Email sent <d MMM y HH:mm>", "Email failed <d MMM y HH:mm>" (error color and an alert icon, the words carry the meaning), "Email not sent" (skipped). A sub-line under every email state: "Requested by <name>, <d MMM y HH:mm>"; for skipped followed by " The invitation was no longer pending."
- Times (`expiresAt`, `requestedAt`, `finishedAt`) are instants: shown in the browser's zone with Angular's date pipe, as the invitations list and the track history do (decision 0008). (Corrected after the review: the plan first said the center's zone, which was wrong.)
- Track history: the text of `TRACK_STUDENT_SIGNED_IN` (`track-history-text.ts`) is the frontend developer's choice in T6; test-engineer only asserts that the student is named.
- Tests with ids the mockup changes: none found by the designer in `track-enrollments.spec.ts`; it could not search the other specs. `test-engineer` checks the `track-enrollments*.spec.ts` files, `track-page.spec.ts` and any spec of `not-signed-in-mark`, and updates one whose texts or structure change.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| T0 Mockup of the invitation state in the rows | ENR-7 | ui-designer | done |
| T1 Contract and stubs (backend and frontend builds green, generated types), schema check | (all, shape) | backend-dev | done |
| T2 Red tests | ENR-4.6, ENR-4.7, ENR-6.5, ENR-6.6, AUD-7, ENR-7 | test-engineer | done |
| T3 Backend: the invitation in the enrollments list | ENR-4, ENR-4.6, ENR-4.7 | backend-dev | done |
| T4 Backend: the first sign-in in the track's history | ENR-6, ENR-6.5, ENR-6.6, AUD-7 | backend-dev | done |
| T5 Backend: sample center: students who have not signed in with each email outcome (queued, sent, failed, skipped, none), expired, none open, and a student whose sign-in is in the track's history | — | backend-dev | done |
| T6 Frontend: the invitation state in the rows, the history text | ENR-7, TRK-7 text | frontend-dev | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Notes for later tasks

- T1: stubs: `TrackEnrollment.invitation` is never filled; nothing writes `TRACK_STUDENT_SIGNED_IN`, but reading it works (details `{"userId": ...}` show as `user` in the track's history). Schema names `StudentInvitation`, `StudentInvitationStatus`.
- T1 → T3: add a `@JacksonMixin(StudentInvitation.class)` with `@JsonInclude(NON_NULL)`, or `expiresAt`/`lastEmail` go out as `null`; `InvitationEmailJsonMixin` in `users` already covers `finishedAt`.
- T1 → T4: a writer is needed, e.g. `recordStudentSignedIn(actorUserId, trackId, studentId)` on `tracks.TrackEnrollmentHistory` / `TrackEnrollmentHistoryService`, details serialized as `userId` like `EnrollmentReturned`; plus the hook from the `users` acceptance into `enrollments`.
- T1 → T5: sample rows: `action = 'TRACK_STUDENT_SIGNED_IN'`, `subject_type = 'TRACK'`, details `{"userId": ...}`, the student as the actor.
- T1 → T6: replace the placeholder `${user} signed in` in `track-history-text.ts`; its spec has no case for the new action yet.
- T2: red tests: backend `enrollments/internal/web/EnrollmentInvitationEndpointTests.java` (ENR-4.6, ENR-4.7) and `StudentSignedInHistoryEndpointTests.java` (ENR-6.5, ENR-6.6 with a positive control; AUD-7 row through ENR-6.5); frontend `enrollments/track-enrollments-invitation.spec.ts` (four tests without an id, group found by `role=group` named "Invitation", times in `Asia/Yekaterinburg`; one test feeds an invitation to a viewer who may not enroll and expects the client to hide it) and a detail test in `track-history-text.spec.ts` (green already on T1's placeholder). No existing id test changed. `trace`: 371 of 371.
- T3/T4: the first sign-in reaches `enrollments` through `users.FirstSignIns`, a callback interface called inside the acceptance's transaction (Modulith events run after commit, which could not give both entries or neither); `FirstSignInRecorder` relies on the student's row lock the acceptance holds. Every `TrackEnrollment` answer carries the invitation, so the `enrollment` in `enrollNewStudent`'s answer has a `PENDING` one.
- T3 → T5: no identity row means not signed in; a `TRACK_STUDENT_SIGNED_IN` row (`subject_type 'TRACK'`, the student as actor, details `{"userId": ...}`) derived with `insert ... select` next to the student's `USER_INVITATION_ACCEPTED` entry with `identityLinked: true`, at the same time; the student needs a linked identity and an accepted invitation.
- T5 → T6: as Cora on Software Engineering (several pages): Ines sent, Hugo queued (stays queued), Sana failed, Mateo skipped on a pending invitation (requested by Ada Admin), Arjun and Lena pending with no email, Theo expired, Maya none open, Elif signed in (no group; her "signed in" entry in the track's history). Viewers who may not enroll: the Mentor persona, or Irene (QA coordinator) on SWE. Email is enabled in `dev` (Mailpit).
- T6: new component `features/enrollments/student-invitation-state.ts`; times in the center's zone through its `Intl` helper (Angular's date pipe takes no zone name). Details chosen by the developer (accepted under the note at the top): history text "<student> signed in for the first time"; `Intl` formatting; icons per state, expired as a warning; the block also hidden on the client for viewers who may not enroll; 48 px right padding on the phone; "Invitation pending until …" wraps on desktop, column widths unchanged.
- T6 screen runs (`.screens/who-has-signed-in/20261219-0055/`, re-check `20261219-0059/`): all five manual checks PASS in the screen run itself. Differences from the mockup: icons of "Email not sent" and "No invitation open" fixed (circle-minus), re-check matches; left as they are, for the final report: the student column is narrower than the mockup's beside the cohort rail, so the mark and the invitation lines wrap on desktop (the page's layout, roadmap "The track page reorganized"); an empty mentors cell reads "—" on the phone, not "Mentor: —" (as before this change).
- Review (`reviewer`, non-blocking): 1 major fixed: instants were shown in the center's zone against decision 0008 (the plan's mistake); `frontend-dev` moved them to the date pipe, `test-engineer` made the detail spec tell the zones apart (stub center zone `Pacific/Kiritimati`; this machine is in Asia/Yekaterinburg, so the first version passed without the fix). Minor 3 fixed: the ENR-4.7 test (an id test) changed by `test-engineer` against an unambiguous requirement: Rita is now named on the track and removed, as the GIVEN says. Minor 2 (a guide rule for in-transaction callbacks between modules) is for stage 7, owner's call. Minor 4: handover updated. No re-review: the fixes were small.
- Interaction run: the repository's runner crashes when Bombadil 0.8.1 ends a trace with a time-limited action record without `metadata` (`frontend/scripts/bombadil.mjs`, `readTrace`/`violations`; not this branch's fault, seen in a trace of 2026-12-17 too). Fixed on this branch (owner, 2026-12-19): `readTrace` skips records without `metadata` (one filter line and a comment); `readTrace` is the only reader of records. Checked on three traces on disk (2026-12-17 and 2026-12-18), one record without metadata each, read without a crash; no new interaction run. Frontend verification PASS (format, lint, 710 tests, build). A run from a scratch copy with the fix completed: 6 violations, none in this change (label-content-name-mismatch on cohort mentors buttons, target-size on the track mentors' name links, focusKeptWhenOverlayCloses not reproduced; single runs: aria-required-attr on `#add-track-mentor-search`, expected 409s, a tooltip after a Remove dialog). The runner's persona list lacks a coordinator of another track.
- T0 → T6: on the phone the student cell needs a right padding of about 48 px so the 44 px actions menu never overlaps a long name; the designer's "Cora Coordinator" is a placeholder name.

## Red tests

Commit: 297b08c

## Decisions

- 2026-12-18: Goal, approach and path (the stages) confirmed: "Подтверждаю цель, подход и путь, по вопросам — как рекомендуешь".
- 2026-12-18: Taken before "The enrollments list in full", although that item comes first in Next: it is smaller and independent; a filter by "not signed in / expired" belongs to that item later.
- 2026-12-18: The track's history entry is written only when accepting links the first sign-in identity of a user with an active enrollment on the track (the first sign-in); accepting again (INV-14) and reactivating a former student write none. The exact wording is settled at the spec stage.
- 2026-12-19: Ended enrollments: "вопрос не имеет смысла, продакшена нет, пункт 3 будет сделан сразу после этого"; the draft keeps them without an invitation.
- 2026-12-19: An open invitation with roles other than the student role: "это не бизнесс кейс, хоть система и не мешает сделать этого, но студента не будут приглашать с другой ролью. делай исходя из этого"; the requirements do not single it out.
- 2026-12-19: The coordinator sees who requested the latest email, as IEM-9 shows it to an administrator.
- 2026-12-19: The action is named `TRACK_STUDENT_SIGNED_IN`.
- 2026-12-19: The two Known limitations lines added in the draft are removed (one repeated ENR-4, one told what nobody expects); the process gap goes to the roadmap as item 6 of Next, on this branch.
- 2026-12-19: Review of the requirements: findings 1 to 4 applied (a removed coordinator in ENR-4.7, "none is open" part of the invitation and not a mark, ENR-6 cites ENR-19 and INV-12, the email line only when email is enabled); "перечни без USERS_READ не трогай".
- 2026-12-19 (coordinator, under the note at the top): mockup variant A of `.screens/who-has-signed-in/mockups/track-enrollments.html`, the designer's recommendation: everything the coordinator needs is in the row with no click, as plain text in the pattern of the invitations list; B (chips and a popover) and C (a collapsible summary) hide who and when behind a click. The designer's two questions taken as it recommended: no hint such as "Use New link" on a failed or expired state (the row's menu has "New link"); the invitations list's wording with "Invitation" in front ("Invitation expired <date>").
- 2026-12-19: No scenario for the invitation state in the rows (ENR-7): "это же визуальный элемент. мы не пишем требования к дизайну сайта, нет?"; the four frontend tests stay detail tests without an id.
- 2026-12-19: For `/usage-review`: "да, отметь это для usage-review". The ENR-7 question came from the plan, not from the requirements: the coordinator put ENR-7, a requirement without scenarios, in T2's Scenarios column and briefed tests of "ENR-7's invitation state", so `test-engineer` looked for an id `trace` refuses and proposed a scenario for a visual element, which cost an owner's stop. Lesson for the plan template or the feature skill: the Scenarios column names scenarios only, and a requirement covered by detail tests is written as such (e.g. "ENR-7, no scenario: detail tests").
- 2026-12-19: Open questions of the final report: "Скрипт правим тут, пункт в гайдлайн пока не вносим по твоей рекомендации": the Bombadil runner fix is applied on this branch; no guide passage on in-transaction callbacks between modules at stage 7.
- 2026-12-19: Final acceptance: "да, принимаю, коммить оба".
- 2026-12-18: The UI stays minimal (roadmap item "The track page reorganized"): a compact status line under the "not signed in" mark, no new column.

## Handover

- Waiting for: nothing; accepted, stage 7 next (delete roadmap item 2, this plan and `.screens/who-has-signed-in/`), then `/pr`.
- To read: the diff of `frontend/scripts/bombadil.mjs` (uncommitted); the earlier final report's substance is in Notes for later tasks and Decisions.
- Documents changed:
  - `docs/requirements/enrollments.md`: changed; ENR-4, ENR-6, ENR-7 changed; ENR-4.6, ENR-4.7, ENR-6.5, ENR-6.6 added.
  - `docs/requirements/audit.md`: changed; AUD-7 row `TRACK_STUDENT_SIGNED_IN`.
  - `docs/roadmap.md`: changed; Next item 6 "Known limitations and Out of scope gated like guides" added, later items renumbered. Item 2 (this change) is deleted at stage 7.
  - `api/openapi.yaml`: changed; `TrackEnrollment.invitation` (`StudentInvitation`, `StudentInvitationStatus`), `TrackHistoryAction.TRACK_STUDENT_SIGNED_IN`.
  - No migration; no guide changed (owner, 2026-12-19).
- State: T0 to T6 done; review fixes committed (0d4e9b7); verification `all` PASS before the runner fix; after it, frontend verification PASS by `frontend-dev` (the fix touches only the interaction-run script).
- Open questions: none.
- On approval: commit the runner fix with this plan and the usage record ("fix(frontend): skip trace records without metadata in the interaction runner"); then stage 7: delete roadmap item 2, this plan and `.screens/who-has-signed-in/`; no guide passage; commit that with the usage record on the owner's word; then `/pr`, and `/usage-review` once it is open.

## Agents

| Agent | Model | Id | Phase |
|---|---|---|---|
| reviewer | definition default | a2cc9860eb4f16cd7 | spec: requirements review |
| ui-designer | definition default | a64e84b2fe3a0ab9b | plan: T0 mockup (finished at 193k; a fresh one for any further round) |
| backend-dev | definition default | a764d3c239ac38bf5 | plan: T1 |
| test-engineer | definition default | a5cd3c8789a0a938f | tests: T2 |
| backend-dev | definition default | a764d3c239ac38bf5 | implementation: T3, T4 (finished at 150k) |
| backend-dev | definition default | a06209b7121f470ad | implementation: T5 |
| frontend-dev | definition default | a1a139b7b3fdc1c8f | implementation: T6 |
| manual-tester | definition default | a28fce8be4bb71858, ad99a246244bbe26c | implementation: screen run, re-check |
| manual-tester | definition default | a896c8e92f6c48678, a3ab0c04e1846b8a5 | implementation: interaction run (NOT RUN), triage of the scratch run |
| general-purpose | sonnet | a7d556b528f4b3546 | implementation: Bombadil crash investigation |
| reviewer | definition default | a404b2b36c40b2b1a | review |
| test-engineer | definition default | a57f54e161fdf81f5 | review fixes (tests) |
| verifier | definition default | abaad4878e2b7d64f | verify: all |
| frontend-dev | definition default | adb3e42777662328d | verify: Bombadil runner fix |
