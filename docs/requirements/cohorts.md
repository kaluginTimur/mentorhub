# Cohorts

## Purpose

The intakes of a track. A cohort is one intake on a track: students who start and study together. It belongs to one track and has a name and a start date. An enrollment (ENR) is in at most one cohort of its track, or in none, since a cohort is optional. A coordinator of the track, or an administrator, creates a cohort together with its enrollments, adds enrollments to it later, moves one from another cohort or takes it out, assigns among the mentors of the track the mentors of a cohort, who lead every active student in it as long as the student is in it and the cohort has not finished, ends a cohort by ending all its active enrollments at once, and deletes a cohort that has no enrollment; whoever reads the enrollments of a track sees its cohorts, how many students each has, its mentors and which enrollments are in it. Tracks are described by tracks (TRK), enrollments and who may change them by enrollments (ENR), roles and permissions by authorization (PERM), recorded changes by audit (AUD). The API contract holds the fields, limits and response shapes.

## Requirements

### COH-1 Who may do what

The system SHALL require `ENROLLMENTS_READ` to read the cohorts of a track. Creating, ending and deleting a cohort, adding enrollments to it and taking one out, assigning and removing its mentors, and listing the candidates for its enrollments and for its mentors SHALL need what changing the enrollments of the track needs: `ENROLLMENTS_MANAGE`, or `ENROLLMENTS_MANAGE_COORDINATED` together with being a coordinator of the track at the time of the request (ENR-1, decision 0004). A cohort addressed through a track it does not belong to is not found (PLT-10). The track tells the caller whether they may change its cohorts, by the permission and the relation alone, whatever its status.

#### COH-1.1 Reading the cohorts of a track needs ENROLLMENTS_READ

- GIVEN a track with a cohort, and an active user without `ENROLLMENTS_READ`, such as a mentor of an enrollment in the cohort or its student
- WHEN the user lists the cohorts of the track
- THEN the response is 403 `forbidden`

#### COH-1.2 A coordinator changes the cohorts only of a track they coordinate

- GIVEN an active track with an empty cohort and a cohort with an enrollment and a mentor, an enrollment of the track in no cohort, an active mentor of the track with the mentor role, a coordinator of another track only, and a coordinator who has been removed from the track
- WHEN each coordinator creates a cohort on the track, lists the candidates for a new cohort and for the empty cohort, adds the enrollment to it, takes the enrollment out of the other cohort, lists the candidates for the mentors of the empty cohort, assigns the mentor of the track to it, removes the mentor of the other cohort, ends the other cohort, and deletes the empty cohort
- THEN each response is 403 `forbidden`
- AND the track does not tell either coordinator that they may change its cohorts
- AND the cohorts, their mentors and the enrollments are unchanged and nothing is recorded

#### COH-1.3 An unknown track or cohort is not found

- GIVEN an administrator, a coordinator of a track with a cohort, a cohort of another track, and ids that no track and no cohort have
- WHEN each lists the cohorts of the unknown track, creates one on it and lists the candidates for a new cohort of it, and, for the unknown cohort and for the cohort of the other track addressed through the first track, lists its candidates, adds an enrollment to it, takes one out of it, lists the candidates for its mentors, assigns a mentor to it, removes one from it, ends it and deletes it
- THEN each response is 404 `not-found`

### COH-2 Creating a cohort

The system SHALL let a caller who may (COH-1) create a cohort on an active track with a name and a start date, both required, and with any number of enrollments, none included. A name is stored without surrounding spaces and need not be unique, even on its track; the start date is any date and need not match the start dates of the enrollments. Each enrollment given must be an active enrollment of the track, or the whole request is 409 `enrollment-not-eligible` and nothing is stored; each is then added as COH-3 says, moved from another cohort if it is in one. The creation and each added enrollment are audited (COH-7).

#### COH-2.1 A coordinator creates a cohort with its enrollments

- GIVEN an active track with three enrollments, the third of them in a cohort, and a coordinator of the track
- WHEN the coordinator creates a cohort with the name ` Spring 2026 `, a start date and the first and the third enrollments
- THEN the response is a new cohort with the name `Spring 2026`, that start date and 2 enrollments
- AND the enrollments of the track narrowed to the new cohort are the first and the third, and the other cohort has none

#### COH-2.2 An invalid cohort is rejected

- GIVEN an administrator and an active track
- WHEN the administrator creates a cohort on it with a blank name, or without a start date
- THEN the response is 400 `validation-failed` naming `name` or `startDate`
- AND nothing is stored or recorded

#### COH-2.3 An enrollment from outside the track refuses the whole request

- GIVEN an active track with an enrollment and an empty cohort, an enrollment on another track, and an id that no enrollment has
- WHEN an administrator creates a cohort on the track, and adds enrollments to the empty cohort, each time with the enrollment of the track and one of the other two
- THEN each response is 409 `enrollment-not-eligible`
- AND no cohort is created, the enrollment of the track is in no cohort, and nothing is recorded

#### COH-2.4 The cohorts of an archived track cannot be changed

- GIVEN an archived track with a cohort with no enrollment and a mentor, and another mentor of the track
- WHEN an administrator creates a cohort on it, lists the candidates for a new cohort and for the cohort, adds an enrollment id to it, takes an enrollment id out of it, lists the candidates for its mentors, assigns the other mentor to it, assigns its mentor again, removes its mentor, ends it, and deletes it
- THEN each response is 409 `track-archived`
- AND the track keeps its one cohort with its one mentor and nothing is recorded

### COH-3 The enrollments of a cohort

The system SHALL let a caller who may (COH-1) add to a cohort of an active track one or more enrollments at once, and take one enrollment out of it. Adding no enrollment is 400 `validation-failed`. An enrollment is in at most one cohort, of its own track. Adding is all or nothing: each enrollment given must be an active enrollment of the track, or the whole request is 409 `enrollment-not-eligible` and nothing is stored. An enrollment in another cohort of the track is moved into this one; one already in this cohort, or given twice, changes and records nothing; taking out or moving away the last active enrollment of a cohort that has ended ones finishes it, and removes its mentors (COH-9). Taking out leaves the enrollment in no cohort; taking out an enrollment that is not in the cohort, or an id no enrollment has, changes and records nothing. An ended enrollment stays in its cohort (ENR-16): taking it out is 409 `enrollment-not-eligible`, as adding it is. On an archived track every change, even one that would change nothing, and listing the candidates are 409 `track-archived` (COH-2.4). Changes of the cohorts of one enrollment take effect one after another, and parallel requests never end in a server error. Each change of an enrollment's cohort is audited (COH-7).

#### COH-3.1 Adding moves an enrollment from another cohort and skips one already in the cohort

- GIVEN an active track with two cohorts, the first with an enrollment and the second with another, and a third enrollment in no cohort
- WHEN an administrator adds to the first cohort all three enrollments
- THEN the first cohort has 3 enrollments and the second none
- AND the histories have an entry for the second and the third enrollments only

#### COH-3.2 Taking an enrollment out leaves it in no cohort

- GIVEN an active track with a cohort of two enrollments, and an enrollment of the track in no cohort
- WHEN a coordinator of the track takes the first enrollment out of the cohort, then takes out the enrollment in no cohort and an id that no enrollment has
- THEN each response is a success, and the cohort has only the second enrollment
- AND only the first taking out is recorded

#### COH-3.3 Parallel additions of one enrollment to two cohorts leave it in one

- GIVEN an active track with two cohorts and an enrollment in neither
- WHEN two administrators add the enrollment at the same moment, one to each cohort
- THEN no response is 500
- AND the enrollment is in exactly one of the cohorts, and the histories tell the changes in the order they were stored, ending in that cohort

#### COH-3.4 An ended enrollment stays in its cohort

- GIVEN an active track with two cohorts, the first with one enrollment, since ended
- WHEN an administrator adds the ended enrollment to the second cohort, takes it out of the first, and deletes the first cohort
- THEN the first two responses are 409 `enrollment-not-eligible` and the third 409 `cohort-not-empty`
- AND the enrollment is still in the first cohort and nothing is recorded

### COH-4 Deleting a cohort

The system SHALL let a caller who may (COH-1) delete a cohort of an active track that has no enrollment, whether or not it has mentors; a cohort with an enrollment, active or ended, is 409 `cohort-not-empty`. A deleted cohort is gone with its mentors, and its entries in the histories stay. A deletion and a change of the cohort's mentors take effect one after another too: an assignment to a deleted cohort is 404 `not-found`. A deletion and a change of the cohort's enrollments, enrolling into it (ENR-2) included, take effect one after another, so no enrollment is ever left in a deleted cohort: an addition to a deleted cohort is 404 `not-found`, and an enrollment into it 409 `cohort-not-eligible`. The deletion, and the removal of each of its mentors with it, are audited (COH-7).

#### COH-4.1 Only an empty cohort is deleted

- GIVEN an active track with an empty cohort and a cohort with an enrollment
- WHEN a coordinator of the track deletes each
- THEN the first is deleted and the second answers 409 `cohort-not-empty`
- AND the track has only the second cohort, and only the deletion is recorded

#### COH-4.2 A deletion at the moment of an addition never leaves an enrollment in a deleted cohort

- GIVEN an active track with an empty cohort and an enrollment in no cohort
- WHEN one administrator deletes the cohort while another adds the enrollment to it, at the same moment
- THEN either the cohort is deleted and the addition answered 404 `not-found`, or the enrollment is in the cohort and the deletion answered 409 `cohort-not-empty`
- AND no response is 500

#### COH-4.3 A cohort with mentors and no enrollment is deleted with its mentors

- GIVEN an active track with a cohort with no enrollment and two mentors
- WHEN a coordinator of the track deletes the cohort
- THEN the cohort is deleted
- AND the track's history has the deletion and the removal of each mentor, and each mentor's history has their removal

#### COH-4.4 A deletion at the moment of an assignment of a mentor never leaves a mentor of a deleted cohort

- GIVEN an active track with a cohort with no enrollment, and an active mentor of the track who is not its mentor
- WHEN one administrator deletes the cohort while another assigns the mentor to it, at the same moment
- THEN either the cohort is deleted and the assignment answered 404 `not-found`, or the mentor is assigned and then removed with the deletion, each recorded once
- AND no response is 500

### COH-5 The cohorts of a track

The system SHALL return, for a caller with `ENROLLMENTS_READ`, the cohorts of an active or an archived track, newest start date first and then by name, each with its name, its start date, the number of active enrollments in it, the number of ended ones (ENR-16) and its mentors with their names and emails, a mentor marked when disabled or no longer holding the mentor role. The list is not paged. The enrollments of a track have each its cohort, and may be narrowed to one cohort (ENR-4).

#### COH-5.1 The cohorts are listed newest first with their numbers of students

- GIVEN a track with three cohorts: the oldest with three enrollments, one of them of a student since disabled and one since ended, and two of a later start date, `B` with one enrollment and `A` with none
- WHEN a coordinator of another track lists the cohorts of the track
- THEN the three are listed `A`, `B` and the oldest, with 0, 1 and 2 active enrollments
- AND only the oldest has an ended enrollment, 1

#### COH-5.2 The mentors of a cohort are listed with their marks

- GIVEN a cohort with three mentors: one active with the mentor role, one since disabled, and one whose mentor role has since been removed
- WHEN a coordinator of another track lists the cohorts of its track
- THEN the cohort has all three mentors
- AND only the second is marked disabled and only the third is marked as without the mentor role

### COH-6 The candidates for a cohort

The system SHALL let a caller who may change the cohorts of a track (COH-1) list the candidates for a new cohort of it or for one of its cohorts: the active enrollments of the track, without the enrollments of that cohort, each with the student's name and email, the student's marks (ENR-4) and the cohort the enrollment is in now, ordered by the student's name, a page at a time (PLT-3), narrowed by a search for a part of the name or the email, and narrowed on request to the enrollments in no cohort.

#### COH-6.1 The candidates are the enrollments of the track outside the cohort

- GIVEN an active track with two cohorts, an enrollment in the first, an enrollment in the second, an enrollment in no cohort, an ended enrollment in no cohort, and an enrollment on another track
- WHEN a coordinator of the track lists the candidates for the first cohort, then the same narrowed to the enrollments in no cohort, then the candidates for a new cohort
- THEN the first answer is the enrollment in the second cohort, with that cohort, and the one in no cohort, and not the enrollment already in the first cohort
- AND the second answer is the enrollment in no cohort only
- AND the third answer is the three enrollments of the track

#### COH-6.2 The candidates are searched by name or email

- GIVEN an active track with a cohort and three candidates for it
- WHEN an administrator searches the candidates for a part of the name of the first, and for a part of the email of the second
- THEN the first search lists only the first candidate and the second only the second

### COH-7 The history of cohorts

The system SHALL record the creation and the deletion of a cohort in the history of its track (TRK-7), every change of an enrollment's cohort, by creating a cohort, adding to it or taking out of it, in the history of the track and of the student (USR-10), and the assignment and removal of a mentor of a cohort, by deleting the cohort or by its finishing (COH-9) too, in the history of the track and of the mentor, not of the students of the cohort, as the catalog of audited actions says (AUD-7).

#### COH-7.1 Cohorts and their enrollments show in the track's and the student's history

- GIVEN a coordinator who created a cohort with a student's enrollment, then created a second cohort with the same enrollment, then took it out of the second cohort and deleted the first, after which the track's code and name were changed
- WHEN an administrator reads the history of the track and of the student
- THEN the track's history has, each with the coordinator as the actor: the creation of each cohort with its name and start date, the student added to the first cohort, moved from the first to the second, taken out of the second, and the deletion of the first
- AND the student's history has the three changes of the cohort, each with the cohorts' names and the track with the code and the name it had then

#### COH-7.2 Assigning and removing a mentor of a cohort show in two histories

- GIVEN a cohort with a student's enrollment, and a mentor assigned to it and later removed from it by a coordinator, after which the cohort's track's code and name were changed
- WHEN an administrator reads the history of the track, of the mentor and of the student
- THEN the track's history has an entry of the assignment and one of the removal, each with the coordinator as the actor, the cohort's name and the mentor
- AND the mentor's history has the two entries, each with the cohort's name and the track with the code and the name it had then
- AND the student's history has neither

### COH-8 Cohorts on the track page

The client SHALL show on the track page (TRK-10), to a user with `ENROLLMENTS_READ`, the cohorts of the track with their names, start dates, numbers of students and mentors with their marks (COH-5), and SHALL say when the track has no cohort yet and when a cohort that has not finished has no mentor; choosing a cohort narrows the enrollments of the track to it (ENR-7). To a user who may change the cohorts of the track (COH-1) it SHALL offer, only on an active track, "Create cohort" in a dialog with the name, the start date and a choice of enrollments among the candidates with their search, their current cohorts and the narrowing to those in no cohort, on by default (COH-6); on each cohort the addition of enrollments in the same choice; on each active enrollment in a cohort its taking out after a confirmation; on each cohort that has not finished the assignment of mentors, in a dialog that offers a choice of several among the candidates with their search and the number of students and of cohorts each leads on the track (COH-10) and assigns them at once, and the removal of a mentor after a confirmation; on each cohort with an active enrollment its end, in a dialog that asks for the end date, today unless changed, and the outcome, says how many active enrollments it ends and that their students lose access unless they hold another role (ENR-18), and explains a refused end date without closing; and on a cohort with no enrollment, active or ended, its deletion after a confirmation that says when its mentors are removed with it.

#### COH-8.1 Moving an enrollment from another cohort is confirmed

- GIVEN a user who creates a cohort or adds enrollments to one, and has chosen two enrollments in other cohorts and one in no cohort
- WHEN the user saves
- THEN a confirmation names the two students and the cohorts they leave, and nothing is sent yet
- AND the request is sent only after the user confirms, and not at all when they decline

#### COH-8.2 A refused change of cohorts is explained and the track reloaded

- GIVEN the server refuses the creation, the end, the deletion or a change of the enrollments or of the mentors of a cohort, or the candidates for either, with 404 `not-found` for the cohort or 409 `track-archived`, `enrollment-not-eligible`, `mentor-not-eligible`, `cohort-not-empty` or `cohort-not-active`
- WHEN the client receives it
- THEN a message explains the refusal
- AND the cohorts and the enrollments of the track are shown as they are now

#### COH-8.3 Ending a cohort names how many enrollments it ends

- GIVEN a user who may change the cohorts of an active track, and a cohort with two active enrollments and one ended
- WHEN the user chooses to end the cohort
- THEN the dialog says that 2 enrollments will be ended, and nothing is sent yet
- AND the request is sent only after the user gives the end date and the outcome and confirms, and not at all when they cancel

#### COH-8.4 A refused end date of a cohort is explained in the dialog

- GIVEN a user ending a cohort with an end date before the start date of one of its active enrollments
- WHEN the server answers 400 `validation-failed` naming the end date
- THEN the dialog stays open with the date and the outcome the user gave, and says that the date does not suit every active enrollment of the cohort
- AND nothing else on the page changes until the user sends a date the server accepts or cancels

### COH-9 Mentors of a cohort

The system SHALL let a caller who may (COH-1) assign as mentors of a cohort of an active track that has not finished (COH-11) one or more users at once, each an active user who holds the mentor role and is a mentor of the track (ENR-13), and remove any one mentor of it. Assigning no user is 400 `validation-failed`. Assigning is all or nothing: when any user given is not eligible, the whole request is 409 `mentor-not-eligible` and nothing is stored. A mentor of a cohort leads every active enrollment in the cohort at the time of the request, as a mentor of that enrollment does (ENR-9): an enrollment added to the cohort is led by its mentors at once, and one taken out or moved to another cohort no longer is. A cohort that finishes, by the end of its last active enrollment (ENR-16), by its end (COH-11), or by taking out or moving away its last active enrollment while it has ended ones (COH-3), loses its mentors by the same request, each removal audited (COH-7) with the person who made the request as the actor. A finished cohort has no mentors: every assignment and removal, even one that would change nothing, and listing the candidates (COH-10) are 409 `cohort-not-active`, or 409 `track-archived` on an archived track, which comes first; once it has an active enrollment again (COH-3, ENR-2, ENR-17), mentors are assigned to it as to any other. The ends, the taking out and the moving away of the enrollments of one cohort (ENR-16, COH-3), its end (COH-11) and the changes of its mentors take effect one after another, so a cohort that finishes always loses its mentors, each removal recorded once, and a finished cohort never has a mentor. A cohort may have any number of mentors, and a user may be a mentor of any number of cohorts, on any track they are a mentor of; a user who is also a mentor of an enrollment in the cohort leads it once. Any eligible user is assigned, a student of the cohort and the caller included. When a mentor is later disabled or loses the mentor role, the assignment stays and grants nothing. Assigning a mentor already assigned, even one no longer eligible, or a user given twice, assigns and records them once at most; removing a user who is not a mentor of the cohort or an id no user has changes and records nothing. On an archived track every assignment and removal, even one that would change nothing, and listing the candidates are 409 `track-archived` (COH-2.4). Parallel requests never end in a server error. Each change is audited (COH-7).

#### COH-9.1 A coordinator assigns and removes the mentors of a cohort on their track

- GIVEN a cohort on an active track, a coordinator of the track, an active user with the mentor role who is a mentor of the track, and a mentor of the cohort who has since been disabled
- WHEN the coordinator assigns the user and another such mentor of the track at once, and removes the disabled mentor
- THEN the cohorts of the track list the cohort with the two users as its only mentors

#### COH-9.2 Only an active mentor of the track with the mentor role is assigned

- GIVEN a cohort on an active track, a mentor of the track who has since been disabled, a mentor of the track whose mentor role has since been removed, an active user with the mentor role who is not a mentor of the track, and an id that no user has
- WHEN an administrator assigns each as a mentor of the cohort
- THEN each response is 409 `mentor-not-eligible`
- AND the cohort has no new mentor and nothing is recorded

#### COH-9.3 A repeated assignment or removal records nothing

- GIVEN a cohort with a mentor and a mentor who has since lost the mentor role
- WHEN an administrator assigns each of them again, removes a user who is not a mentor of the cohort, and removes an id that no user has, then assigns in one request the first mentor, a new eligible mentor of the track and the new one again
- THEN each response is a success, and the cohort has its two mentors and the new one
- AND only the assignment of the new mentor is recorded, once

#### COH-9.4 Parallel assignments of one mentor assign them once

- GIVEN a cohort and two active mentors of its track with the mentor role
- WHEN two administrators assign mentors of the cohort at the same moment, one the first user, the other both users
- THEN both responses are a success, never 500
- AND each user is a mentor of the cohort once, with one entry in each history

#### COH-9.5 Assigning several mentors is all or nothing

- GIVEN a cohort on an active track, an active mentor of the track with the mentor role, and an active user with the mentor role who is not a mentor of the track
- WHEN an administrator assigns the two users at once, and then assigns no user
- THEN the first response is 409 `mentor-not-eligible` and the second 400 `validation-failed`
- AND the cohort has no mentor and nothing is recorded

#### COH-9.6 A cohort that finishes loses its mentors

- GIVEN an active track with three cohorts, each with a mentor, an ended enrollment and one active enrollment, the active enrollment of the first also with a mentor of its own, and a fourth cohort with a mentor and an active enrollment
- WHEN a coordinator of the track ends the active enrollment of the first cohort (ENR-16), takes the active enrollment of the second out of it, and moves the active enrollment of the third into the fourth cohort
- THEN the three cohorts have finished and have no mentor, the ended enrollment has no mentor, and the fourth cohort keeps its mentor
- AND the histories of the track and of each mentor have the removal from the cohort, with the coordinator as the actor (COH-7.2)

#### COH-9.7 A finished cohort gets no mentor

- GIVEN a finished cohort (COH-11) on an active track that had a mentor, and an active mentor of the track with the mentor role
- WHEN an administrator lists the candidates for its mentors, assigns the mentor of the track, and removes its former mentor
- THEN each response is 409 `cohort-not-active`
- AND the cohort has no mentor and nothing is recorded
- AND after the track is archived, each of the same requests is 409 `track-archived`
- AND after the track is restored and an active enrollment is added to the cohort (COH-3), an assignment of the mentor of the track succeeds

#### COH-9.8 A finishing at the moment of an assignment never leaves a finished cohort with a mentor

- GIVEN three cohorts on an active track, each with one active enrollment and one ended, a fourth cohort with an active enrollment, and an active mentor of the track with the mentor role who is a mentor of none of them
- WHEN one administrator ends the active enrollment of the first cohort, takes the active enrollment of the second out of it, and moves the active enrollment of the third into the fourth, while another assigns the mentor to each of the three at the same moment
- THEN the end, the taking out and the moving succeed, and each assignment is either a success made before them or 409 `cohort-not-active`, never 500
- AND the three cohorts have finished and have no mentor; for each assignment that succeeded, the histories of the track and of the mentor have its assignment and its removal, and for the first cohort the entry of the end names the mentor

#### COH-9.9 Parallel ends of the last enrollments of a cohort remove its mentors once

- GIVEN a cohort on an active track with a mentor, an ended enrollment and two active ones
- WHEN two administrators end the two active enrollments at the same moment
- THEN both ends succeed, never 500
- AND the cohort has finished and has no mentor, and the histories of the track and of the mentor have its removal from the cohort once

### COH-10 The candidates for the mentors of a cohort

The system SHALL let a caller who may assign the mentors of a cohort (COH-1) list the candidates for them without `USERS_READ`: the active users with the mentor role who are mentors of the cohort's track and not its mentors, a mentor of an enrollment in the cohort included, each with their name and email, the number of active enrollments on the track they lead (ENR-15) and the number of cohorts of the track they are a mentor of that have not finished (COH-11), ordered by name, a page at a time (PLT-3), and narrowed by a search for a part of the name or the email.

#### COH-10.1 The candidates are the eligible mentors of the track not yet assigned

- GIVEN a cohort with a mentor, a coordinator of its track without `USERS_READ`, another active mentor of the track with the mentor role, an active mentor of an enrollment in the cohort with the mentor role, a mentor of the track who has since been disabled, a mentor of the track whose mentor role has since been removed, and an active user with the mentor role who is not a mentor of the track
- WHEN the coordinator lists the candidates for the mentors of the cohort
- THEN only the other active mentor of the track and the mentor of the enrollment are listed

#### COH-10.2 The candidates have the students and the cohorts they lead on the track

- GIVEN a cohort of an active track; a candidate for its mentors who is a mentor of another cohort of the track with two enrollments and was a mentor of a cohort of the track since finished, a mentor of the first of them and of an enrollment of the track in no cohort, and a mentor of an enrollment and of a cohort on another track; and a candidate who leads nothing
- WHEN an administrator lists the candidates for the mentors of the cohort
- THEN the first candidate has 3 students and 1 cohort, and the second 0 and 0

### COH-11 Ending a cohort

The system SHALL let a caller who may (COH-1) end a cohort of an active track: every active enrollment in it is ended at once with one end date and one outcome the caller gives, as ENR-16 ends one, whatever its student's status or roles, closing each student's access (ENR-18), and the enrollments of the cohort ended before keep their own end date and outcome. The end date must be valid, as ENR-16 says, for every active enrollment of the cohort, or the response is 400 `validation-failed` naming the field and nothing is ended; a missing or invalid outcome is 400 too. A cohort with no active enrollment, empty or with only ended ones, is 409 `cohort-not-active`; on an archived track the end is 409 `track-archived` (COH-2.4), which comes first. A cohort has finished when it has ended enrollments and no active one (COH-5). The end of a cohort, the end and the return of one of its enrollments (ENR-16, ENR-17), the changes of the mentors of its enrollments (ENR-9) and of its own (COH-9), the changes of its enrollments (COH-3) and enrolling into it (ENR-2) take effect one after another, so every enrollment active in the cohort when the end takes effect is ended, and parallel requests never end in a server error. The cohort finishes, and loses its mentors as COH-9 says. The end of each enrollment is audited as ENR-6.4 says; the end of the cohort has no entry of its own.

#### COH-11.1 A coordinator ends a cohort and its earlier ends stay

- GIVEN a cohort on an active track with a mentor, and in it an enrollment ended earlier as `EXPELLED`, an active enrollment with a mentor of its own, and an active enrollment of a student since disabled for a security concern; and a coordinator of the track
- WHEN the coordinator ends the cohort with the current date as the end date and the outcome `GRADUATED`
- THEN the enrollments of the track narrowed to the cohort are all three ended: the first with its own end date and `EXPELLED`, the other two with the current date and `GRADUATED`, none with a mentor
- AND the cohorts of the track list the cohort with 0 active and 3 ended enrollments and no mentor
- AND the student of the second enrollment is disabled as `GRADUATED`, and the student of the third is still disabled for a security concern, both without the student role (ENR-18)
- AND the histories of the track and of the two students have one entry of each new end, each naming the mentors who led it, and the histories of those mentors an entry of each of these ends (ENR-6.4), the second student's history an entry of the removed role and one of the disabling, the third student's an entry of the removed role, the histories of the track and of the cohort's mentor the removal from the cohort (COH-7.2), and nothing else is recorded
- AND the mentor of the cohort and the mentor of the second enrollment no longer have these students among theirs (ENR-11)

#### COH-11.2 An end that does not suit every active enrollment ends none

- GIVEN a cohort on an active track with an active enrollment started ten days ago and an active enrollment started five days ago, and a second cohort with an active enrollment whose start date is still ahead
- WHEN an administrator ends the first cohort without an end date, without an outcome, with the day after the current date, and with the date seven days ago, and ends the second cohort with the day before the current date
- THEN each response is 400 `validation-failed` naming the field
- AND every enrollment is still active and nothing is recorded

#### COH-11.3 A cohort with no active enrollment is not ended

- GIVEN an active track with an empty cohort and a cohort whose enrollments have all ended
- WHEN a coordinator of the track ends each
- THEN each response is 409 `cohort-not-active`
- AND the ended enrollments keep their end dates and outcomes, and nothing is recorded

#### COH-11.4 An end of a cohort at the moment of an end of one of its enrollments ends it once

- GIVEN a cohort on an active track with two active enrollments
- WHEN one administrator ends the cohort as `GRADUATED` while another ends its first enrollment as `WITHDRAWN`, at the same moment
- THEN the end of the cohort succeeds, and the end of the enrollment is either a success made before it or 409 `enrollment-not-active`, never 500
- AND both enrollments are ended, the first with the outcome of the end that reached it first, and each has one entry of its end in each history

#### COH-11.5 An end of a cohort at the moment of an addition leaves no enrollment behind

- GIVEN a cohort on an active track with an active enrollment, and an active enrollment of the track in no cohort
- WHEN one administrator ends the cohort while another adds the second enrollment to it, at the same moment
- THEN neither response is 500
- AND either both enrollments are ended in the cohort, or the first is ended and the second is active in the cohort, added after the end

## Known limitations

- A cohort cannot be renamed and its start date cannot be changed: a mistaken one is deleted once empty and created again.
- The enrollments of a track cannot be narrowed to those in no cohort; only the choice of the candidates for a cohort can (COH-6).
- A student does not see their cohort.
- A coordinator removed from the track, or losing the role, at the moment they change its cohorts may still do it; the entry names that coordinator as the actor.
- A user assigned as a mentor of a cohort at the moment an administrator disables them or removes their mentor role may keep an assignment that is already marked (COH-5).
- A cohort ended by mistake is undone by returning each of its enrollments (ENR-17) and assigning the mentors of the cohort and of its enrollments again. The return gives each student the student role and enables one disabled for a reason of study, even if they had been so before the end (ENR-18).

## Out of scope

- Renaming a cohort and changing its start date, the enrollments of a track narrowed to those in no cohort, and the cohort in a student's own enrollment (ENR-5): a change that follows this one.
- Groups inside a cohort.
- Finished cohorts shown apart from the others on the track page.
- Ending only some of the active enrollments of a cohort at once, and returning all the enrollments of a cohort at once.
- Taking several enrollments out of a cohort at once.
- A page of one cohort and a history of its own.
- A cohort on more than one track, and moving a cohort to another track.
