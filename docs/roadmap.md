# Roadmap

What is planned, and nothing else, without dates. An implemented item is deleted: its behavior moves to the requirements and its architectural choices to the decisions.

An item is an intention, not a settled solution: it names a goal, and any way of reaching it in its line is a first guess, written before anyone worked the item out. Everything here was proposed or approved by the owner; an agent adds nothing without the owner's word. The product decisions are preliminary too. When an agent sees a better way to reach an item's goal, it proposes it.

## Stages

- **Pilot release:** the first production, on rented hosting, used by a few curators, without corporate infrastructure (no SSO, no corporate email). Scope and hosting are not chosen yet.
- **Corporate integration:** considered only if the pilot succeeds.

## Now

Nothing in progress.

## Next

In this order:

1. **The enrollments list in full:** search, sorting and filters in the enrollments of a track. Touches enrollments.
2. **Access lifecycle:** a student whose study has ended loses access as the product decisions below say. Out of scope: reading feedback and grades in the grace period, until those exist. Touches enrollments, authorization, user administration and audit.
3. **Students before they sign in:** a coordinator creates a student and enrolls them without the student's participation, and coordinators and mentors work with that student as with any other; when the student registers, their identity is linked to the same user. Until homework or events exist, a student has little reason to register, and today one who does not is left out of the records, while a spreadsheet takes them without their participation: the owner sees it as a blocker for adoption. A first guess: a user with the student role and no linked identity, linked later through an invitation for its email (INV-12). Open: a permission for coordinators to create students (decision 0004); INV-3 refuses to invite the email of an active user, which would have to allow one without an identity; whether the email is required at creation; who issues the invitation; duplicates when an invitation goes to another email; marking users who have not signed in yet in the lists. Touches user administration, invitations, enrollments, authorization and audit.
4. **The track page reorganized:** after the tracking core, the track page is reorganized and redrawn as a whole, its cohorts and enrollments included. Until then, changes to the page keep their UI minimal. Touches enrollments, cohorts and tracks.
5. **Guides audit:** after the tracking core, one pass over `docs/development/` and `docs/ui/guidelines.md` that asks of every passage why it is there, who needs it and whether its source already holds it, as the **Guides** section of `docs/README.md` says. Additions are gated, but old passages drift as the code changes. Once done, the item is replaced by the next pass, after another two or three features.
6. **Vulnerable dependencies detected automatically:** known vulnerabilities in the backend's and the frontend's dependencies, transitive ones included, are reported without anyone having to look for them. Out of scope: deciding how fast a finding is fixed. Touches no capability. The way is not chosen yet; IDEA's inspections found CVEs rated up to 9.8 (Tomcat, Jackson) in November 2026.
7. **Frontend audit, visual and technical:** one pass over the screens that aligns buttons, icons and the look as a whole, since lists of one kind look strikingly different today (the mentors and the cohorts on a track page, for example); and a pass over the frontend's code for code smells, duplication and components that repeat what Spartan or `shared/` already give. Out of scope: new behavior. Touches no capability.
8. **Shared backend helpers:** helpers duplicated across modules move to one shared place: `UuidArray` (in `users` and `enrollments`), the page records, the check of a search text, the problem types `track-archived` and `mentor-not-eligible` declared in two modules, and maybe the audit trail readers. Where they go (an open module of their own, or `web`) is a decision, since decision 0001 hides a module's `internal` from the others. Touches no capability.

## Later

In this order, after the tracking core:

1. **Notes and feedback:** what mentors and coordinators record about a student, and what of it the student reads. The domain is not worked out yet, so the item starts with an exploration. Touches enrollments, authorization and audit.
2. **Generic assignments:** task bank, assignment, submission, manual review.
3. **SQL assignments:** automatic checking.
4. **Meeting scheduling:** through external calendars and Webex.

## Ideas

No commitment and no order.

- Corporate SSO auto-provisioning, with role mapping through Keycloak identity provider mappers. An exception to invitation-only registration; needs its own decision.
- Roles as data, editable in the UI (deferred in decision 0004).
- A global audit view for administrators, once there are rules for who may see which actions (deferred in decision 0005).
- End-to-end tests of scenarios on the real stack, with their own data rather than the sample center's.
- Every `dev` start now cleans the dev database, so a `dev` run no longer freezes a migration: reword that statement in `docs/development/backend.md` (How to run) and relax the hooks in `.claude/hooks/` that rely on it.
- Pages of a user, such as a student or a mentor, reached from their name on every screen that shows it (a track, a calendar, an assignment), with what is relevant about them.
- Bulk enrollment: a coordinator enrolls several students on a track at once.
- An end of an enrollment scheduled for a later date: the enrollment stays active until that date and ends by itself, and the access lifecycle acts then. Today an end is recorded at once, with a date not after the current one; a scheduled end needs a status that changes with time, and rules for what shows before the date, cancelling the plan, and a return.
- Former students of a mentor: a separate list of the students a mentor led whose enrollments have ended, with the name, the track, the dates and the outcome, giving no access to the student's data. Today a mentor leads only active enrollments (ENR-11), and that relation is what later access, such as notes and feedback, rests on, so the list must not widen it.
- **Mentors kept after leaving the track, reconsidered:** today a mentor removed from a track stays recorded as a mentor of its ended enrollments and its finished cohorts, who led them (ENR-13, COH-9), and a finished cohort that has an active enrollment again loses such mentors then, audited. The owner is not sure this is needed. The other way: leaving the track removes the user from those enrollments and cohorts too, and who led them is kept only in the histories; that drops the removal at reactivation and its serialization with leaving the track, but a finished cohort and an ended enrollment then show no mentor, and the enrollments of the track narrowed to that mentor no longer list them. Related to former students of a mentor, which rests on who led whom. Touches enrollments, cohorts and audit.
- The out-of-scope section of a requirement lists only what is planned or being considered, not what was rejected: a rule for the **Requirements** section of `docs/development/docs.md`. In `feature/access-lifecycle` a review proposed recording the rejected grace period there. Touches no capability.
- Correcting the end date and the outcome of an ended enrollment: today they change only by returning it and ending it again, which gives the student access back between the two and leaves the entries of both changes of access (ENR-18). A correction would also correct the reason of a student disabled by the end. Touches enrollments and audit.
- My tracks for a coordinator: a "My track" pill, a filter of all, mine and not mine, own tracks first, a quick action on the home page, the list in the profile.
- A page size chosen by the user in every paged list, and the list scrolled into view on a change of page; `docs/ui/guidelines.md` says "a paginator without a page-size selector" today.
- **What the backend logs:** a refused or failed request leaves a trace that tells afterwards who was refused what, without the run being repeated. Today only unhandled exceptions (500) and the invitation emails are logged: a 403 (`forbidden`, `not-invited`, `access-ended`) leaves nothing, a 401 keeps its reason (an expired token, a wrong issuer) only at debug level, 400, 404 and 409 leave nothing, there is no access log of requests, and an error in the browser stays in the browser; whether an exception in the security filter chain, rendered by the error controller, is logged is not established. In `chore/bombadil` a "You don't have permission to do this" toast could not be traced to its request. Logging refused access is a security matter, so the item settles which of these are logged, at what level and with which fields (no personal data beyond the user's id), as a requirement or a decision. Touches authorization and user administration.
- **Mentors as a filter of the track's enrollments:** on the track page the students a mentor leads are shown by the enrollments table itself, narrowed to that mentor, instead of a second list in the mentors card, so that a student appears in one place. The filter combines with the cohort filter, lives in the URL, and the filters applied show in one line above the table, each removable. Layouts to compare on a mockup with the sample center's data: (A) mentors as a second section of the left rail under the cohorts, the mentors card gone, a chosen mentor highlighting their cohorts and the other way round; (C) the rail unchanged, mentor pills with their load above the table, and the load in the mentors card clickable, scrolling to the table and moving focus to the filter; optionally (B) a Cohorts | Mentors switch over the rail. What decides between A and C is how often the mentors of a track are changed on this page rather than looked at. The rail leaves room for finished cohorts. Related to the enrollments list in full (Next), which should shape the line of filters with it; search and sorting stay there. Touches enrollments (ENR-7) and cohorts (COH-8); the filter by mentor already exists in the contract and ENR-15.2.
- Unknown properties of a request body: the contract's `additionalProperties: false` is not enforced, so a body with an unknown property is accepted (seen on `EnrollmentCreate`, probably every operation); to decide for all operations at once.
- **No-progress detector for agents:** an implementation agent that works without progress is stopped with a report: the same tool call repeated, or a context that grows while the working tree does not change. Today `context-budget.mjs` stops an agent only at 250k and `guard-bash.mjs` refuses wait loops; nothing notices an agent that circles within the budget. Touches `.claude/hooks/` and the agents' definitions.
- **Write boundaries per role:** each agent writes only where its role does, enforced by a hook as `ui-designer` is held to `.screens/`: `backend-dev` in the backend and the contract, `frontend-dev` in the frontend, the test engineer in tests, the plan's Partial work open to all. `backend-dev` and `frontend-dev` may run in parallel (`/feature`), and today their briefs keep them apart, and the coordinator's comparison of `git diff --stat` with the files a brief named finds a stray file only after the report. It would also back C-8 where the test engineer's files are apart from the developers'; tests with a scenario id share their tree with other tests, so the coordinator's check of changed tests stays. A worktree per parallel agent is the other way to weigh.
- **The coordinator's context during a turn:** past about 200k, the main session is told during its turn, not only at a stop, to finish the step it is on, update the handover and stop for the owner, as `context-budget.mjs` tells subagents. Today `coordinator-context.mjs` acts only when the session stops, so one long turn (briefing agents one after another) goes on unchecked. A hard stop at the threshold was weighed and set aside: it would lose the handover and any delegation under way, and the threshold is the cost of going on, not a lack of room.
- **A handover that claims only what the files hold:** a session that stops for the owner does not tell them that a decision or an edit is saved, or will be made by the next session, when it is not in the files. When a write fails (a guard, a refused edit), the session says what was not saved and gives its text in the reply, so that the owner carries it over; the handover names it as not done. In `feature/enrollment-end` a background session's edits were refused by the worktree guard, but it said the owner's decision on ENR-13.10 was in the plan and would be made "as the first step", and a `sed` that got through had already marked a roadmap idea as added; the fresh session started from a handover with "Open questions: none", and the decision was found only from the old session's transcript when the owner asked. A check at a stop that compares the handover's claims (decisions, documents changed) with `git diff` is one way; a rule in the skills that stop for the owner is the other.

## Product decisions

Not implemented yet, and preliminary: each is discussed again when its feature is planned, and leaves with its implementation.

### Pilot

- Features do not depend on SMTP or corporate SSO being present; email is optional per deployment.

### Tracking core: access lifecycle

- When an enrollment ends, the student role is removed if no active enrollment is left, and a user left without roles is disabled.
- After graduation, a configurable read-only grace period gives access to the student's own enrollment, with the contacts of their mentors and coordinators in case the student needs to reach them. Own feedback and grades join it when those features exist.
- Expulsion revokes access at once.
- Data is kept; only access is revoked.
- Disabling a user after an enrollment ends uses the disable reasons user administration already has.

### Tracking core: domain model

- A track is a direction of study, such as SWE, QA or DevOps. A cohort is one intake on a track: people who start and study together. It is optional and is not divided into groups.
- The way of studying is not tied to a track. Today QA teaches a group by lectures, with two or more mentors who do not divide the students among themselves; SWE takes students once a year, sometimes adds a promising one later, and each mentor leads one or two students through an individual project, so they finish at different times. How DevOps teaches is not known.
- Enrollment is the center of the model: one student on one track, in a cohort or without one. A student has one active enrollment at a time, and may come back later for another, on the same track or a different one.
- A mentor is related to a student through the student's enrollment or through the enrollment's cohort; a track may use either or both.
- The coordinator of a track assigns its mentors and follows the progress of its students.
- A student's data is changed only by the student, a mentor related to that student's enrollment, a coordinator of the track, or an administrator; for a change a role alone is not enough. Coordinators and administrators read the students of every track by a permission (decision 0004).
- A student sees the contacts of their mentors and coordinators.
- The study ends when the mentor stops leading the student: at the defence on SWE, at the end of the lectures on QA. The end and the outcome belong to the enrollment, not to the cohort. What follows, the job interview and its result, is not stored.

### Notes and feedback

- A note has an author, a subject and a visibility of PRIVATE, MENTORS or STUDENT. The exact audience of each level is not defined yet.
- Visibility holds on every read path: single reads, lists, search, counters, exports, audit views, events and DTO mappings. Neither a note's body nor its existence may leak.

### Tracking core: checks of the workflow

The first real feature through the spec-anchored process; what it should show about the process itself:

- Context budget: the hook that stops an agent with PARTIAL has run only on short test tasks. Watch whether an agent stops, whether its handover in the plan's Partial work is complete, and whether the fresh agent goes on without asking what was done. The budget is 250k, and a fresh agent starts between tasks above 150k.
- Requirements: when the user often rejects items of the list of details, the requirements are too thin; a kind of scenario that catches nothing and gets in the way of changes can go.
- `test-engineer` runs on Opus, then its usage is checked.
- The threshold of the cheap path (more than one or two requirements, the contract or a migration) is a draft until small changes happen.
- Nullability is checked by the build (NullAway): on the tracking core and the next feature, watch the reviewer's findings about nullability and how many iterations an agent spends to get the build green. A style mistake the reviewer catches in agents' code feature after feature gets a rule in the cheapest place that can check it: an Error Prone check, a test, PMD, a custom check; the guide only when nothing can check it.

### Assignments

- TaskTemplate (versioned bank entry: type, settings, tags, difficulty, author) → Assignment (pins a template version, assignee, deadline) → Submission (every attempt is kept) → Review (grade, feedback).
- Task types share one abstraction: settings schema, executor and checker. Many checks compare a solution with a catalog of planted defects.
- The executor of student code is a separate process on an isolated host (decision 0001).
