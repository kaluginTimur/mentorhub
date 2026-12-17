# Students before they sign in

Branch: `feature/students-before-sign-in`
Roadmap item: Next, 2. **Students before they sign in** (`docs/roadmap.md`)
Requirements approved: 2026-12-17 "одобряю требования"

## Scope

**Goal.** A coordinator keeps a student in the records from day one, even before the student has signed in to MentorHub: enrolls them, assigns mentors, puts them in a cohort. Today a student who has not accepted an invitation is left out of the records, so a spreadsheet does the job better, and the owner sees it as a blocker for adoption. When the student registers, they come into the same record with all its history, not a second one.

**Approach (A′, confirmed at the path gate).** Creating a student is the invitation: the coordinator enters the name and the email, and one action creates a user with the student role and no linked identity, whom everyone works with like any other student, together with a pending invitation for that email. The email is sent when mail is configured; otherwise (the pilot) the coordinator copies the link. The student's identity is linked by accepting that invitation, through the existing user (INV-12), so IDN-4 and decision 0003 stay as they are. The coordinator can get a new link for their students when one expires, and sees the activation status (pending, expired, accepted and when). A coordinator gets a limited permission for this, not `USERS_INVITE`.

Rejected at the gate: linking the identity on first sign-in by verified email (undoes IDN-4.1 and decision 0003, and whoever first verifies the email takes the record); a separate student record outside users (domain data references `users.id`).

Why invitations, in the owner's words: a future coordinator said invitations are needed because they show who activated in the system and when.

**In (part 1 of the split the owner confirmed):** enrolling a new student from the "Enroll" dialog, which creates the user without an identity, the invitation and the enrollment, with the invitation email on request; a coordinator of the track copying the link of that student's invitation and getting a new link, or a new invitation when none is open; the mark "not signed in yet" wherever the student's marks are shown; INV-3 allowing an invitation for a user without an identity.

**Out:** the invitation's details in the enrollments list and accepting it in the track's history (roadmap Next 3); correcting the email before the first sign-in, and closing the invitation when the enrollment ends or the student is disabled (roadmap Next 4), recorded meanwhile as Known limitations of enrollments; sending the email again (IEM-4) and revoking by a coordinator; creating a student without enrolling them. The product scope of C-1 holds: this is the center's own record of its students.

## Requirements

- Enrollments: ENR-19 added (19.1–19.5); ENR-4 the mark "not signed in yet", ENR-4.5 added; ENR-7 the dialog and the row actions, ENR-7.1 widened, ENR-7.2 added; ENR-1 and ENR-1.2, ENR-1.4 widened; Purpose; two Known limitations.
- 16 new scenarios.
- Invitations: INV-22 added (22.1–22.6); INV-3 and INV-3.1 changed, INV-3.5 added; INV-9.2 widened; INV-1, INV-9, Purpose, a Known limitation and Out of scope.
- Invitation emails: IEM-2, IEM-3, IEM-5 widened, IEM-1.1 widened, IEM-3.4 added.
- Authorization: PERM-1, `ENROLLMENTS_MANAGE`.
- Audit: AUD-7, `USER_CREATED` added; `INVITATION_CREATED`, `INVITATION_LINK_REISSUED`, `INVITATION_EMAIL_REQUESTED`, `USER_INVITATION_ACCEPTED` widened.
- User administration: USR-10.1 widened to a coordinator as the inviter, USR-10.2 reworded; Purpose and Out of scope point to ENR-19.
- Roadmap: item Next 2 narrowed to this part, Next 3 and 4 added for the other parts.

## Design

- **Contract** (`api/openapi.yaml`, done in T1): `POST /api/v1/tracks/{id}/new-students` (`enrollNewStudent`, `NewStudentCreate` → 201 `NewStudentEnrollment`: `enrollment`, `link`, `expiresAt`, `invitationReused`; 409 `NewStudentConflict`); `GET /api/v1/enrollments/{id}/invitation-link` (`getEnrollmentInvitationLink` → `InvitationLink`; 409 `EnrollmentInvitationLinkConflict`, `invitation-closed` meaning no invitation is open); `POST /api/v1/enrollments/{id}/invitation-link` (`reissueEnrollmentInvitationLink`, body `InvitationLinkReissue` → 200 `EnrollmentInvitationLink` with `invitationCreated`, also 200 when it creates one); `EnrolledStudent.signedIn` (reaches `TrackEnrollment`, `MentoredEnrollment`, `CohortCandidate`); `HistoryAction.USER_CREATED` with `profile` (`CreatedProfile`) and `rolesAdded`; problem types `user-exists`, `student-signed-in`. All link responses `no-store`. `INVITATION_EXTENDED` is only a constant of the `users` module's `InvitationAuditAction` (no invitation history in the API).
- **Schema:** no change (owner: no new migration; `backend-dev` found none needed: identities are in `user_identities`, `audit_log.action` has no check, `invitations.created_by` is any user, races settled by `users_email_lower_uq` and `invitations_open_email_uq`).
- **Modules:** `enrollments` owns the three operations: access (ENR-1), 404/403, `track-archived`, `cohort-not-eligible`, `enrollment-not-active`, the enrollment row and its audit. `users` (where invitations live) gets a public interface (e.g. `com.mentorhub.users.StudentInvitations`): the new user and `USER_CREATED`; creating, extending or reissuing the invitation with its audit; the email request; the checks `user-exists`, `invitation-exists`, `student-signed-in`, `student-not-eligible`, `email-unavailable`.
- **One transaction** on the enrollments service method; the users code and `AuditLog.record` join it; the email is a Modulith event sent after commit, as now. The new student's role goes into `USER_CREATED`: no `USER_ROLES_CHANGED` (ENR-19.1 allows only the creation and enrollment entries).
- **Concurrency, ENR-19:** lock the track, check the cohort, then in `users`: read the user by email (`user-exists`); lock the open invitation for the email `for no key update` (another role → `invitation-exists`); insert the user `on conflict do nothing` (no row → `user-exists`); extend the locked invitation or insert one `on conflict do nothing` (on conflict re-read, lock, same rule); insert the enrollment. The invitation is locked before the user insert, the order acceptance uses.
- **Concurrency, INV-22:** lock the track/enrollment, the open invitation for the email, then the student's row; read identity, status and roles only after the invitation lock. None open: insert `on conflict do nothing`, on conflict re-read, lock and reissue. Reading the link takes no lock.
- **Email reason** when ENR-19 uses an existing invitation with `sendEmail`: `RESENT` (the link does not change; no new value for the `invitation_emails.reason` check). A new invitation: `CREATED`. A queued email is not requested again (IEM-3).
- **INV-3 / INV-12:** `user-active` only for an active user with a linked identity; acceptance links the identity to an active user who has none and keeps their profile.
- **Screens:** mockup `.screens/students-before-sign-in/mockups/enroll-new-student.html`, dialog variant A with rows variant A (Decisions). The link view gets an optional input for the enrollment wording, so the invitations page keeps its text. Before the "New link" confirmation the client reads the link: 409 `invitation-closed` selects the confirmation that says a new invitation is created; 200 or `invitation-expired` the other one. The mark uses an info tone (a sibling of `app-assignment-mark`), with a `theme-contrast.spec.ts` pair.

## What the tests rely on

Taken from the mockup (its "Texts for the tests" section holds the full list; it decides where this list is short).

- Enroll dialog: title "Enroll a student"; buttons "Cancel" and "Enroll" in both modes; `role="radiogroup"` named "Who to enroll" with radios "Existing student" (default) and "New student"; each mode keeps its own values, Cohort and Start date shared. Existing mode unchanged: label "Student", `#enroll-student-search`, "Chosen: <email>", "Choose a student". Focus on the "Student" search on open, on "First name" when "New student" is chosen.
- New student fields: "First name", "Last name" (accessible name "Last name", the "(optional)" hint outside it), "Email", checkbox "Send the invitation email", checked by default and shown only when email is enabled.
- 409 `user-exists`, under Email as `role="alert"`, Email `aria-invalid`: `This person is already in MentorHub. If they can be enrolled, choose them under "Existing student".` 409 `invitation-exists`: "This person is already invited with other roles. They can be enrolled once they accept the invitation or an administrator revokes it." The dialog stays open with name, email, start date and cohort kept.
- Link view after a new student: title "Invitation link"; "<Name> is enrolled on <Track>."; field "Invitation link"; button "Copy link" (accessible name "Copy invitation link"); "Done". An existing invitation used: a `role="status"` notice "An invitation for this email already existed, so it was used instead of a new one. Its link has not changed and is now valid until <date>." Snackbars "Student enrolled", "Link copied" as today.
- Rows: mark "Not signed in yet" on active enrollments, for every viewer (enrollments list, a mentor's students, the mentor's students on the track page). Menu "Actions for <name>" gains "Copy link" (`data-testid="enrollment-menu-copy-link"`) and "New link" (`data-testid="enrollment-menu-new-link"`) between "Assign mentor" and "End enrollment", only for who may enroll, on an active track, on active rows of students who have not signed in; they stay for a disabled student while "Assign mentor" hides.
- New link confirmation: title "Get a new link for <email>?", confirm "Get a new link"; an open invitation: "The previous link will stop working. The new link is shown to you, to pass on to <name>."; none open: "No invitation is open for this student, so a new invitation is created. Its link is shown to you, to pass on to <name>."
- Tests with ids the mockup changes: none named by the designer (it could not search the specs); `test-engineer` checks `enroll-student-dialog.spec.ts`, the `track-enrollments*.spec.ts` files and the invitations link-view tests, and updates any whose texts or interaction change.

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| T1 Contract and stubs, schema check | (all, shape) | backend-dev | done |
| T2 Frontend build green: `USER_CREATED` in `features/users/history-text.ts` | USR-10.1 (text) | frontend-dev | done |
| T3 Red tests, `enrollments/test-data.ts` gains `signedIn` | all new and changed | test-engineer | done |
| T4 Backend: new student (ENR-19), INV-3, acceptance into the same user, emails, audit | ENR-19.1–19.6, ENR-1.2, ENR-1.4, INV-3.1, INV-3.5, INV-9.2, IEM-1.1, IEM-3.4, IEM-5, USR-10.1, USR-10.2 | backend-dev | done |
| T5 Backend: the student's invitation (INV-22); the mark (ENR-4) was done in T4 | ENR-4.5, INV-22.1–22.6, INV-9.2, IEM-1.1, IEM-3.4 (the link parts) | backend-dev | done |
| T6 Backend: sample center: students who have not signed in (pending, expired, none open, an administrator's invitation), with audit rows | — | backend-dev | done |
| T7 Frontend: enroll dialog A, link view, mark, row actions A, confirmations, errors | ENR-7, ENR-7.1, ENR-7.2, ENR-4 mark on screens | frontend-dev | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Notes for later tasks

- T1: remove the placeholder `signedIn = true` in `EnrollmentsMapper.enrolledStudent`; `DirectoryUser` has no identity information: add a field or a `UserDirectory` method returning the signed-in ids.
- T1: `user-exists` and `student-signed-in` need problem constants; `invitation-exists` outside `createInvitation` carries no ids.
- T1: `InvitationAdministrationService.create` answers `user-active` only for an active user with an identity (INV-3); check that acceptance links an identity to an active user without one and keeps the profile (INV-12).
- T1: the sample data go into the module sample scripts, with the audit rows `USER_CREATED`, `INVITATION_CREATED`, `INVITATION_EXTENDED`.
- T1: `USER_CREATED` read side is real code already (`UserAuditAction`, `UserChange.Created`, `UsersMapper`, `HistoryEntryJsonMixin`), since `ContractEnumsTests` needs the enum equal to `HistoryAction`.
- T2: the user history line of `USER_CREATED` reads "Created by enrollment; roles added: Student" (a detail for the final report).
- T3: backend red tests fail on the OpenAPI response validator rejecting the stubs' 501, before their own assertions; support classes `StudentInvitationApi` (enrollments web tests), `TestInvitations`, `TestUsers.disable(userId, reason, comment)`.
- T3: assumptions the requirements leave open, for the final report: USR-10.1 `invitation.userCreated` is `false` for a new student's acceptance; with email disabled the client sends `sendEmail` not true; INV-22.6 asserts one of the two links previews and the other is invalid; ENR-4.5 simulates acceptance by linking an identity.
- T3 to T7: frontend tests go through `TrackEnrollments` and `TrackPage` with the API stub (`callsFor(enrollNewStudent)`, `ClientConfigService.apply({ invitationEmails: true })`); `EnrollStudentDialogData` is the developer's to shape. The radiogroup may be named by `aria-label` or `aria-labelledby`; the email checkbox is an `hlm-checkbox` inside a `label`, as in `invite-dialog.spec.ts`. No id test changed for the mockup.
- T3: IEM-5 has no changed scenario; the order of refusals for a new student is covered only in part by ENR-19.3 and ENR-19.4.
- T4: `users` public `StudentInvitations` (`validate`, `create`) and `StudentInvitationService`; shared `InvitationEmailRequests` (`requireEnabled`, `requestUnlessQueued`) and `InvitationEmailAddress`; `InvitationRepository.lockOpenByEmail`, `extend`; `InvitationProblems.STUDENT_SIGNED_IN`; `DirectoryUser.signedIn`; `noStore()` in `EnrollmentsController`. For INV-22, extend `StudentInvitations` with the read-link and new-link operations.
- T4: the mark `signedIn` was done in T4, since ENR-19.1 asserts it. History order of a new student: `USER_CREATED`, the invitation entries, `USER_ENROLLED`. Problem details: `user-exists` "This person is already a MentorHub user."; `invitation-exists` "This person is already invited with other roles; they can be enrolled once they accept the invitation or it is revoked." (details for the final report).
- T4: `backend-dev` changed the setup of `InvitationAdministrationServiceTests.creatingChecksTheInvitationBeforeTheEmail` (no id) to link an identity to its active user, as INV-3 now requires; its assertions unchanged.
- T4: `test-engineer` fixed `StudentInvitationApi.json` (`String.valueOf((Object) read(...))`), test support only; no test with an id changed.
- T5: `StudentInvitations.link`, `reissue` (the caller holds the track's lock); `student-not-eligible` moved to the shared `web.Problems`. A new link writes `INVITATION_LINK_REISSUED` (email reason `LINK_REISSUED`), a new invitation from a new link `INVITATION_CREATED` (reason `CREATED`), the coordinator as actor. Problem details: `student-signed-in` "The student has already signed in to MentorHub."; `student-not-eligible` "The student is disabled or no longer has the student role; only an administrator gives access back."; `invitation-closed` on reading "No invitation is open for this student. Get a new link." (details for the final report).
- T6, for the screen runs: on Software Engineering, as Cora Coordinator (`coordinator@mentorhub.local`) or Sarah Lopez, five students marked "Not signed in yet": Ines Moreau `ines.moreau@example.com` (pending, Cora's, reissued; mentor Mark Mentor), Theo Brandt `theo.brandt@example.com` (expired), Maya Lindqvist `maya.lindqvist@example.com` (revoked, none open: New link creates one), Arjun `arjun@example.com` (no last name; Ada's student-only invitation extended by Cora; mentor Mark Mentor), Lena Vogel `lena.vogel@example.com` (Ada's mentor+student invitation: 409 `invitation-exists`). Mark Mentor (`mentor@mentorhub.local`) sees the mark on Ines and Arjun. Ada Admin sees the six invitations and "Created by enrollment" in the five histories. Data in `db/sample/users.sql` and `enrollments.sql`.
- T7: code done, frontend green (700 tests); not looked at in a browser (stale stack). Its details, all accepted under the last decision: the mark is `app-not-signed-in-mark` (`features/tracks/`) in the existing info badge tone, so no `theme-contrast.spec.ts` pair; "Who to enroll" is native radios styled as a segmented control, labelled by a visible caption; the link view has optional inputs `wording`, `enrolledText`, `reused`, and a new `enrollment-link-dialog.ts` shows a new link and the clipboard fallback; the link-refusal messages are the mockup's; new-student field errors "Enter a first name", "Enter an email", "Enter a valid email address", "Use at most 254 characters", shown after the first submit; a server last-name error falls back to the generic snackbar; `sendEmail` only sent when email is enabled; New link offers no email (ENR-7 names none); the history reloads after a new link; `enrollNew` and `trackName` optional in the dialog data; `PROBLEM.userExists`, `studentSignedIn`.
- T7 manual checks 1 to 10 (for the numbered run): 1 Cora sees the five marked on Software Engineering, ended rows not; 2 Ines's menu order Assign mentor, Copy link, New link, End enrollment, Copy link gives "Link copied"; 3 Theo New link says the previous link stops working, confirm shows a link; 4 Maya New link says a new invitation is created, confirm shows a link; 5 New student focus on First name, a fresh email enrolls and shows "<Name> is enrolled on Software Engineering." with Copy link and Done; 6 an email with an administrator's student-only invitation shows the reuse notice; 7 `lena.vogel@example.com` shows the `invitation-exists` message under Email with values kept; 8 an existing user's email shows `user-exists`; 9 Mark Mentor sees the mark on Ines and Arjun, no actions; 10 the dialog at 390 px and dark, against variant A frames.
- Stack: run token `45250f`, started by this session on 2026-12-17 23:36 after the owner agreed to stop the stale one of 2026-12-16 (token `c91556`); `node scripts/stack.mjs stop 45250f` at the end. The script lost that run after the host slept: issue #93 (owner: "запиши пометку о фиксе скрипта, чтобы не потерять"), outside this change.
- Screen run 20261217-2337: all as the requirements say. Fixed after it (frontend-dev): error border and icon, 390 px gaps and one-line "New student", desktop alignment, bold selected radio, monospace email in the enrollment link view. Kept, for the final report: Cancel and Enroll side by side at 390 px (as every app dialog; the mockup stacks them); student names plain text (the mockup drew links); New link on an `invitation-exists` student refuses without a confirmation (the read comes first); the link field selected and scrolled to its end on open (the shared link view's existing behavior). Re-check 20261217-2349: all six states PASS, the reuse notice with `sam.taylor@example.com`, `invitation-exists` with `leo.martin@mentorhub.local` (the sample center already holds both; no data added). Not reached: the pilot variant (this stack has email enabled), covered by unit tests.
- Stack: restarted as run `9efe88` after the fixes, and after the interaction run (which scrambled the data) as the run named in the handover.
- Interaction run (`.bombadil/runs/2026-12-17T19-00-30/`, `2026-12-17T19-06-38/`): no defect of this change. For the final report: `label-content-name-mismatch` on the account menu (`shell.html`, not changed; likely the randomized long names); `target-size` on row text links of `/users` and `/tracks/:id` (6 of 12 runs, links not changed by this change); tooltip after a failed mentor removal, `focusKeptWhenOverlayCloses` and `aria-required-attr` on `#assign-mentor-search` (single or misfiring, not of this change); a coordinator's controls stay after the run removed them as coordinator (403s, not of this change); the runner crashed once at `frontend/scripts/bombadil.mjs:450` (`violations` of a state without `metadata`); the enrollment link dialog was not reached (0 of 2 branches), covered by the screen runs.
- Mockup: the designer did not read `track-page.html`/`track-page.ts` (rows drawn from `track-enrollments.ts`, which holds the list); the chosen variants only add a mode to the dialog and items to the existing menu. The assertive messages it wrote for the link errors (`student-signed-in`, `student-not-eligible`, `invitation-exists` on a link, a closed or expired link) are details for T7's list.

- Review (2026-12-18, `reviewer` on `main...HEAD`): NON-BLOCKING, six minors, all fixed at the coordinator's judgment (last decision): (1) row "Copy link" on 409 `invitation-closed`/`invitation-expired` and 404 says closed/expired and reloads (INV-17.3 via ENR-7); the read before "New link" unchanged (closed/expired there lead to the confirmation, ENR-7); (2) tests of the AUD-7 invitation entries; (3) `@WebMvcTest` slice tests of the three operations; (4) a server `lastName` error shows under Last name; (5) README sample counts (57 users, Software Engineering 34 enrollments, two ended, five "Not signed in yet"; Quality Assurance 7, already stale on main; Mark Mentor 31); (6) a comment on the practically unreachable deadlock in `StudentInvitationService.createOrExtend`, class Javadoc corrected. Not re-reviewed: production changes small.
- Review fixes, tests with ids: `test-engineer` extended (assertions added, none changed) ENR-19.1, ENR-19.6, INV-22.1, INV-22.2, IEM-3.4 with audit entries, and added INV-17.1 and INV-17.3 (409 closed, 409 expired, 404) for the enrollment row, against unambiguous requirements (INV-17.3 lists 404; ENR-7 refers to it without exception). `frontend-dev` added an ordinary test for the `lastName` error. Fix-round messages: closed/404 "The invitation of <name> is closed. The enrollments are shown as they are now."; expired "The invitation of <name> has expired. Use "New link" to get a new one." Not looked at in a browser; covered by tests.

## Red tests

Commit: 2c9a316

## Decisions

- 2026-12-17: Approach A′: "create a student and send the invitation automatically"; invitations are needed "because they show who activated in the system and when". Confirmed with the path `feature/students-before-sign-in`.
- 2026-12-17: "согласен со всеми четырьмя рекомендациями":
  1. A new student is enrolled from the same "Enroll" action on the track: one request creates the user with the student role and no identity, the pending invitation with the student role, and the enrollment. Whoever may enroll on the track (ENR-1) may do it; no global permission to create users. An email taken by a user or an open invitation is 409 and creates nothing. The dialog's layout is chosen on a mockup at the plan stage.
  2. The invitation of such a student is handled (new link, reading the link, status) by whoever may enroll on the track of the student's active enrollment, coordinators and administrators, by the relation, not by who created it. Revoking stays with administrators.
  3. With a mail server, sending the email is a choice in the dialog, on by default.
  4. The email of a user with no linked identity can be corrected by the same people; the open invitation is closed and a new one for the new email replaces it, with an email if the first had one; audited with the old and new address. After the first sign-in the email never changes, as now.
- 2026-12-17: "да, согласен со всеми тремя":
  1. A student with no linked identity is marked "not signed in yet" wherever the student's marks are shown (ENR-3, ENR-4, ENR-11), to everyone who sees those lists. The invitation's details (pending or expired, the expiry, the latest email) and its actions (copy the link, a new link, correct the email) only to those who may enroll on the track.
  2. Accepting the invitation is also recorded in the history of the track of the student's active enrollment, so coordinators see who activated and when.
  3. Ending the enrollment of a student with no identity, and an administrator disabling them, close their open invitation; a return or a new enrollment lets a new invitation be issued: "a new link" for a student with no identity renews the open invitation or creates one when none is open.
- 2026-12-17: the split, "да, подтверждаю такое деление", after "дыру в доступе можно претерпеть, у нас же нет продакшена, а части всей этой стори я буду делать последовательно": part 1 is this change; parts 2 and 3 are roadmap items Next 3 and 4.
- 2026-12-17: the review round, "да, согласен со всеми, вноси правки", after "убрать id можно, а known limitation мне кажется лишней": INV-22 refuses with 409 `student-not-eligible` a student who is disabled or lacks the student role, so a coordinator never gives back access an administrator took; INV-22 handles only an open invitation whose only role is student, others are 409 `invitation-exists`; the 409 of a taken email carries no ids, and the disclosure that an email exists is not recorded as a limitation; no limitation for a second user created when an administrator invites the student's other address (the student cannot accept with another email on their own; part 3 corrects the email). The other findings fixed as recommended.
- 2026-12-17: an administrator's open invitation for the email of a new student, "давай B: продлить срок, ссылку сохранить и сообщить координатору": an open invitation that grants no role other than student is used, its expiry restarts and its link stays, and the coordinator is told that an existing invitation was used and until when it is valid (ENR-19, ENR-19.6, `INVITATION_EXTENDED`); one with another role is still 409 `invitation-exists`. Raised because "существующее приглашение теоретически может истечь через 5 минут, после того, как координатор заэнроллил студента".
- 2026-12-17: a typo in a new student's name, "да, добавь исправление имени в Next 4": not in this change; meanwhile an administrator (USR-8) or the student after signing in (USR-9) corrects it, with no Known limitation; roadmap Next 4 gains the coordinator's correction of the name of a student who has not signed in.
- 2026-12-17: the run of `/feature` without the usual gates, "я хочу запустить feature без привычных гейтов. хочу смотреть только финальный результат и вмешиваться только если есть проблема с требованиями, нерешаемая проблема с окружением, контекст координатора слишком большой и надо сделать clear или ещё какая-нибудь критическая проблема"; on the screen's cost: "цена экрана осмыслена, т.к. я собираюсь перерисовать весь экран трека после того, как закончу с tracking-core"; on the schema: "новая миграция не нужна, нужно писать в v1, но это остановит хук. остановка, чтобы я вручную записал миграцию принимается. остальное запиши в decisions". For this change only:
  - Mockup: the coordinator takes the variant `ui-designer` recommends and records it and why here; no stop.
  - Migration: no new migration; the schema change goes into `V1`. Agents cannot write it (the hook refuses), so the coordinator stops once with the exact SQL from `backend-dev`, the owner writes it into `V1` by hand, and the work goes on.
  - The plan gate, the backend checkpoint and the stop after the screen runs are skipped.
  - Commits on the branch are allowed at the usual points (red tests, finished work), with the usage record; no push, no `/pr`.
  - Findings of `manual-tester` and the interaction run: whatever contradicts the requirements or the mockup, and plain defects, go to `frontend-dev`; the rest is listed in the final report.
  - The developers' lists of details are accepted and shown in the final report.
  - Review findings: blockers and majors are fixed, minors at the coordinator's judgment; every finding is shown in the final report.
  - The stops that stay: a doubt about a requirement, an ambiguous one, a rule to add or change, or a wrong path; a test with an id changed by anyone but `test-engineer`, or against an ambiguous requirement; an environment problem a `general-purpose` agent cannot solve (`NOT RUN`, a stack from another checkout); a main session context above about 200k at a record, for `/clear` after the handover; an agent that stops twice without a result, or a task not converging after two fix rounds; any destructive action; writing `V1` by hand; the final acceptance; each guide passage at stage 7; push and `/pr` stay the owner's.
  - For `/usage-review`: this change ran with fewer gates than earlier ones, so its cost is not comparable one to one.

- 2026-12-17 (coordinator, as the last decision allows): mockup `.screens/students-before-sign-in/mockups/enroll-new-student.html`, dialog variant A (a radiogroup "Who to enroll": "Existing student" default, "New student") with rows variant A ("Copy link" and "New link" in the existing "Actions for <name>" menu), as `ui-designer` recommended: A keeps today's dialog as the default with one visible choice for the new path; rows A add no control to every row and keep the menu's name.
- 2026-12-17 (coordinator): ENR-3 candidates carry no "not signed in yet" mark, as the approved ENR-4 says, though the owner's decision of the same day names ENR-3; listed for the final report.
- 2026-12-18: the final report accepted, "Коммить": the review fixes committed with the plan and the usage record.

## Handover

- Waiting for: stage 7, shown to the owner (accepted and committed 2026-12-18)
- To read: this plan; `git diff main...HEAD` and the uncommitted review fixes (`git diff`)
- Documents changed (against `main`): in 2c9a316 `docs/requirements/enrollments.md` (ENR-1, ENR-4, ENR-4.5, ENR-7, ENR-7.1, ENR-7.2, ENR-19, Known limitations), `invitations.md` (INV-1, INV-3, INV-3.5, INV-7, INV-9, INV-22, Known limitation, Out of scope), `invitation-emails.md` (IEM-1.1, IEM-2, IEM-3, IEM-3.4, IEM-5), `authorization.md` (PERM-1), `audit.md` (AUD-7), `user-administration.md` (USR-10), `docs/roadmap.md` (Next 2 narrowed, Next 3 and 4 added), `api/openapi.yaml` (`enrollNewStudent`, the two `/enrollments/{id}/invitation-link` operations, `EnrolledStudent.signedIn`, `USER_CREATED`, `user-exists`, `student-signed-in`); in the review-fix commit: `README.md` (sample center counts). No guide changed.
- State: T1 to T7 done and committed; review done, six minors fixed and committed. `verifier` all PASS: backend 1072 tests, frontend format, lint, 705 tests, build, docs `check-docs`, requirements tests, `trace` 367 of 367 (4 manual). Stack up from this checkout, run token `fdbcdd`; stop it with `node scripts/stack.mjs stop fdbcdd` at the end.
- Open questions: none beyond the acceptance
- On approval: stage 7 (decisions: none expected; guides: none; delete the roadmap item Next 2, the plan and `.screens/students-before-sign-in/`), shown to the owner; commit stage 7 only on the owner's word; then `/pr`, `/usage-review`
- On remarks: relay to the owning agent
- Next step: as On approval

## Agents

| Agent | Model | Id | Phase |
|---|---|---|---|
| reviewer | definition default | ac5bedbca880014fe | spec: requirements review |
| ui-designer | definition default | ab25fe9998ae0aacb | plan: mockup (190k, next round to a fresh one) |
| backend-dev | definition default | a8c20f7dbc4862a0b | plan: T1 contract (152k, next task to a fresh one) |
| frontend-dev | definition default | a8c871365630b5228 | implementation: T2 (50k) |
| test-engineer | definition default | a7756656cbe4d7e80 | tests: T3 (152k, next task to a fresh one) |
| backend-dev | definition default | a74edbbaf79c96d2d | implementation: T4 (157k, next task to a fresh one) |
| test-engineer | definition default | a27931c284037ee0e | implementation: support fix |
| backend-dev | definition default | aa43661486f233608 | implementation: T5, T6 |
| frontend-dev | definition default | a31ee7a625a9cacfb | implementation: T7 (142k) |
| manual-tester | definition default | a1e5d26c32ecf21fa | implementation: screen run |
| backend-dev | definition default | aec09386d8f990819 | implementation: sample check, no change |
| manual-tester | definition default | a38b97819732ff3c9 | implementation: re-check |
| manual-tester | definition default | ac8cd28f747c4662f | implementation: interaction run |
| reviewer | definition default | adc67fd3280f4dd4d | review: main...HEAD (196k) |
| test-engineer | definition default | a9fb93b6a90cd1bb3 | review: tests of findings 1-3 (115k) |
| frontend-dev | definition default | a12847e98ff20f9dc | review: findings 1, 4 (61k) |
| backend-dev | definition default | ab58d62fdc502a454 | review: findings 5, 6 (74k) |
| verifier | definition default | a7503d1086ab97269 | verify: all |
