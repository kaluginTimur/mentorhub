# Enrollments

## Purpose

Who studies on which track. An enrollment links one student to one track from a start date; a coordinator of the track, or an administrator, records it, names the mentors who teach on the track, and assigns among them the mentors who lead the student, directly or through the student's cohort (COH-9). A person who is not a user yet is enrolled as a new student, and signs in later through the invitation made for them (ENR-19, INV-22); until then their name and email can be corrected (ENR-20). A mentor sees the students they lead. Coordinators and administrators see the students of every track, since the center interviews candidates across its tracks and everyone knows who went where; a student sees their own enrollment and whom to contact, their coordinators and mentors. An enrollment may be in a cohort of its track, an intake, as cohorts (COH) describe. An enrollment ends with its outcome, loses its mentors, and stays in the histories, which keep who led the student; an ended one may be returned. A student's access follows their study: it closes when the study ends and opens again when they return to it. Apart from that and its cohort, an enrollment cannot be changed or cancelled. Tracks and their coordinators are described by tracks (TRK), roles and permissions by authorization (PERM), recorded changes by audit (AUD). The API contract holds the fields, limits and response shapes.

## Requirements

### ENR-1 Who may do what

The system SHALL require `ENROLLMENTS_READ` to read the enrollments of a track. A user reads their own enrollments with no permission, only an active user (IDN-3). Enrolling a student on a track, a new student included (ENR-19), handling the invitation of a student of an active enrollment on it who has not signed in (INV-22), correcting such a student (ENR-20), ending and returning an enrollment on it, naming and removing the mentors of the track, assigning and removing the mentors of an enrollment on it, and listing the candidates for each, SHALL need `ENROLLMENTS_MANAGE`, which allows it on any track, or `ENROLLMENTS_MANAGE_COORDINATED` together with being a coordinator of that track at the time of the request (decision 0004). The track tells the caller whether they may enroll on it and name its mentors, by the permission and the relation alone, whatever its status.

#### ENR-1.1 Reading the enrollments of a track needs ENROLLMENTS_READ

- GIVEN a track with an enrollment, and an active user without `ENROLLMENTS_READ`, such as a mentor of the enrollment or the enrolled student
- WHEN the user lists the enrollments of the track, and lists them narrowed to themselves (ENR-15)
- THEN each response is 403 `forbidden`

#### ENR-1.2 A coordinator enrolls only on a track they coordinate

- GIVEN two active tracks, a coordinator of the first only, and an active user with the student role
- WHEN the coordinator lists the candidates for the second track, enrolls the user on it, and enrolls a new student on it (ENR-19)
- THEN each response is 403 `forbidden`
- AND the second track does not tell the coordinator that they may enroll on it
- AND the user is not enrolled, no user or invitation is created, and nothing is recorded

#### ENR-1.3 A coordinator removed from a track no longer enrolls on it

- GIVEN an active track, a coordinator who has been removed from it, and an active user with the student role
- WHEN the former coordinator lists the candidates for the track and enrolls the user on it
- THEN each response is 403 `forbidden`
- AND the user is not enrolled and nothing is recorded

#### ENR-1.4 An unknown track is not found

- GIVEN an administrator, a coordinator of a track, and an id that no track has
- WHEN each lists the enrollments of that id, lists them narrowed to a mentor (ENR-15), lists the candidates for it, enrolls a student and a new student on it, lists the candidates for its mentors, and names and removes a mentor of it
- THEN each response is 404 `not-found`

#### ENR-1.5 A coordinator assigns mentors only on a track they coordinate

- GIVEN an enrollment on a track, a coordinator of another track only, a coordinator who has been removed from the track, an active user with the mentor role, and a mentor of the enrollment
- WHEN each coordinator lists the candidates for its mentors, assigns the user, and removes the mentor
- THEN each response is 403 `forbidden`
- AND the enrollment keeps its one mentor and nothing is recorded

#### ENR-1.6 An unknown enrollment is not found

- GIVEN an administrator, a coordinator of a track, and an id that no enrollment has
- WHEN each lists the candidates for the mentors of that id, assigns a mentor to it, removes one from it, ends it and returns it
- THEN each response is 404 `not-found`

#### ENR-1.7 A coordinator names the mentors only of a track they coordinate

- GIVEN an active track with a mentor, a coordinator of another track only, a coordinator who has been removed from the track, and an active user with the mentor role
- WHEN each coordinator lists the candidates for the mentors of the track, names the user, and removes the mentor
- THEN each response is 403 `forbidden`
- AND the track does not tell either coordinator that they may name its mentors
- AND the track keeps its one mentor and nothing is recorded

### ENR-2 Enrolling a student

The system SHALL let a caller who may (ENR-1) enroll on an active track an active user who holds the student role and has no active enrollment, or a former student (ENR-18), from a start date the caller gives: any date, past or future, and in a cohort of the track when the caller gives one; a cohort that is not of the track, or an id no cohort has, is 409 `cohort-not-eligible`. The enrollment is `ACTIVE` from the moment it is recorded, whatever its start date, and keeps the student, the track, the start date, the cohort, who enrolled and when. A student has at most one active enrollment at a time, on any track. A user who coordinates the track, the caller included, is enrolled like anyone else. The entries of an enrollment into a cohort name the cohort (ENR-6). When the student is later disabled or loses the student role, the enrollment stays. Enrolling a former student gives them access back (ENR-18). Parallel requests never end in a server error.

#### ENR-2.1 A coordinator enrolls a student on their track

- GIVEN an active track, a coordinator of it, and an active user with the student role and no enrollment
- WHEN the coordinator enrolls the user on the track from a start date
- THEN the response is a new enrollment of the user on the track with that start date and the status `ACTIVE`
- AND the enrollments of the track list it

#### ENR-2.2 An invalid enrollment is rejected

- GIVEN an administrator and an active track
- WHEN the administrator enrolls on it without a student, or without a start date
- THEN the response is 400 `validation-failed` naming the missing field
- AND nothing is stored or recorded

#### ENR-2.3 Only an eligible user is enrolled

- GIVEN an active track, a user disabled as `GRADUATED` with the student role and no enrollment, a user disabled for a security concern after their enrollment ended, an active user without the student role and without an enrollment, an active user whose enrollment ended and who holds another role and not the student role, and an id that no user has
- WHEN an administrator enrolls each on the track
- THEN each response is 409 `student-not-eligible`
- AND the track has no new enrollment and nothing is recorded

#### ENR-2.4 A student with an active enrollment is not enrolled again

- GIVEN two active tracks and a student enrolled on the first
- WHEN an administrator enrolls the student on the second, and on the first again
- THEN each response is 409 `student-already-enrolled`
- AND the student has the one enrollment and nothing is recorded

#### ENR-2.5 Nobody is enrolled on an archived track

- GIVEN an archived track and an active user with the student role and no enrollment
- WHEN an administrator lists the candidates for the track and enrolls the user on it
- THEN each response is 409 `track-archived`
- AND the user is not enrolled and nothing is recorded

#### ENR-2.6 Parallel enrollments of one student enroll them once

- GIVEN two active tracks and an active user with the student role and no enrollment
- WHEN two administrators enroll the user at the same moment, one on each track
- THEN one response is a new enrollment and the other 409 `student-already-enrolled`, never 500
- AND the user has one enrollment, with one entry in each history

#### ENR-2.7 A student is enrolled into a cohort of the track

- GIVEN an active track with a cohort, a cohort of another track, and two active users with the student role and no enrollment
- WHEN an administrator enrolls the first user on the track into the cohort of the track, and the second into the cohort of the other track and into an id that no cohort has
- THEN the first response is a new enrollment in the cohort, and the cohort has one more enrollment
- AND the track's and the first user's histories each have one entry of the enrollment, naming the cohort
- AND the other responses are 409 `cohort-not-eligible`, and the second user is not enrolled and nothing is recorded for them

### ENR-3 The candidates for enrollment

The system SHALL let a caller who may enroll on a track (ENR-1) list the candidates for it without `USERS_READ`: the active users with the student role who have no active enrollment, and the former students (ENR-18), each with their name, email and the marks of a student (ENR-4), ordered by name, a page at a time (PLT-3), and narrowed by a search for a part of the name or the email.

#### ENR-3.1 The candidates are the eligible students not enrolled

- GIVEN an active track, a coordinator of it without `USERS_READ`, a student enrolled on another track, an active user with the student role and no enrollment, a user disabled as `GRADUATED` with the student role and no enrollment, and an active user without it and without an enrollment
- WHEN the coordinator lists the candidates for the track
- THEN only the active user with the student role and no enrollment is listed, without marks

#### ENR-3.2 The candidates are searched by name or email

- GIVEN an active track and three candidates for it
- WHEN an administrator searches the candidates for a part of the name of the first, and for a part of the email of the second
- THEN the first search lists only the first candidate and the second only the second

### ENR-4 The enrollments of a track

The system SHALL return, for a caller with `ENROLLMENTS_READ`, the enrollments of an active or an archived track, active and ended, ordered by the student's name unless the caller asks for another order, and a page at a time (PLT-3). Each has the student's name and email, the start date, the status, for an ended one the end date and the outcome, the cohort with its name, and for an active one its mentors, those of the enrollment and those of its cohort (COH-9), each once, with their names and emails, while an ended one has none (ENR-16); a mentor who leads it only through the cohort is marked so. The student is marked when disabled, when no longer holding the student role, and when not signed in yet, that is, no sign-in identity is linked to them (ENR-19), and a mentor when disabled or no longer holding the mentor role. For a caller who may enroll on the track (ENR-1), an active enrollment whose student has not signed in yet also has the student's invitation: the open invitation for their email, whoever created it, with its status, pending or expired, its expiry and its latest email as IEM-9 describes it, or that none is open; other callers, and ended enrollments, get no invitation. The list may be narrowed to the enrollments one user leads (ENR-15), to the enrollments of one cohort, to the active or the ended ones, and by a search for a part of the student's name or email, in any combination; a cohort of another track, or an id no cohort has, narrows it to an empty answer, not an error. It may be ordered by the student's name, the start date or the end date, each in either direction; in the order by the end date the active ones come last in both directions, and enrollments of one date, and those active ones, are ordered by the student's name from A whatever the direction.

#### ENR-4.1 A coordinator of another track sees the enrollments with the marks

- GIVEN a track with three enrollments: of an active student, of a student since disabled, and of one whose student role has since been removed, and a coordinator of another track only
- WHEN the coordinator lists the enrollments of the track
- THEN all three are listed, ordered by the student's name
- AND only the second is marked disabled and only the third is marked as without the student role

#### ENR-4.2 The mentors of an enrollment are listed with their marks

- GIVEN an enrollment with three mentors: one active with the mentor role, one since disabled, and one whose mentor role has since been removed
- WHEN an administrator lists the enrollments of its track
- THEN the enrollment has all three mentors
- AND only the second is marked disabled and only the third is marked as without the mentor role

#### ENR-4.3 The enrollments of a track are narrowed to one cohort

- GIVEN a track with two cohorts, two enrollments in the first, one in the second and one in no cohort, a mentor of one enrollment in each cohort, and a cohort of another track
- WHEN a coordinator of another track lists the enrollments of the track, then narrowed to the first cohort, to the first cohort and the mentor, to the cohort of the other track, and to an id that no cohort has
- THEN the first answer has the four enrollments, each with its cohort or with none
- AND the second has the two enrollments of the first cohort, the third only the one of them the mentor leads, and the fourth and the fifth no enrollment

#### ENR-4.4 The mentors of a cohort are listed with each of its enrollments

- GIVEN a cohort with two mentors and two enrollments, the first mentor also a mentor of the first enrollment and the second since without the mentor role, another mentor of the second enrollment only, and an enrollment of the track in no cohort
- WHEN an administrator lists the enrollments of the track
- THEN the first enrollment has the two mentors of the cohort, each once, and only the second of them is marked as through the cohort
- AND the second enrollment has the two mentors of the cohort, both marked as through the cohort, and its own mentor, not marked
- AND the second mentor of the cohort is marked as without the mentor role with each enrollment
- AND the enrollment in no cohort has no mentor

#### ENR-4.5 A student who has not signed in yet is marked

- GIVEN a track with the enrollment of a new student (ENR-19) and the enrollment of a student who has signed in, a mentor of both enrollments, and a coordinator of another track
- WHEN the coordinator lists the enrollments of the track and the mentor lists their students (ENR-11)
- THEN in each answer only the new student is marked as not signed in yet
- AND once the new student has accepted their invitation, neither answer marks them

#### ENR-4.6 Whoever may enroll on the track sees the invitation of a student who has not signed in

- GIVEN a track with the active enrollments of three students who have not signed in: the first with a pending invitation whose latest email failed, the second with an expired invitation and no email, and the third whose invitation an administrator revoked; the active enrollment of a student who has signed in, the ended enrollment of a student who has not, and a coordinator of the track
- WHEN the coordinator lists the enrollments of the track
- THEN the first has its invitation pending, with its expiry and its latest email failed, with when and by whom it was requested and when it finished
- AND the second has its invitation expired, with its expiry and no latest email, and the third has no open invitation
- AND the signed-in student's and the ended enrollment have no invitation
- AND once the first student has accepted their invitation, their enrollment has no invitation

#### ENR-4.7 Callers who may not enroll on the track see no invitation

- GIVEN a track with the active enrollment of a student who has not signed in, with a pending invitation, a coordinator of another track, a coordinator who has been removed from the track, and an administrator
- WHEN each lists the enrollments of the track, and a mentor of the enrollment lists their students (ENR-11)
- THEN the enrollment is marked as not signed in yet in every answer
- AND only the administrator's answer has the invitation

#### ENR-4.8 The enrollments of a track are searched by name or email

- GIVEN a track with the enrollments of three students, the second of them ended
- WHEN a coordinator of another track searches the enrollments for a part of the name of the first student, and for a part of the email of the second
- THEN the first search lists only the first enrollment and the second only the second

#### ENR-4.9 The status, the cohort and the search narrow the enrollments together

- GIVEN a track with a cohort of three enrollments, an active one and an ended one of students with the same first name, and an ended one of a student whose name and email do not contain it, and an ended enrollment in no cohort of a student with that first name
- WHEN an administrator lists the active enrollments of the track, the ended ones, and the ended ones of the cohort searched for that first name
- THEN the first answer is the first enrollment, the second is the other three, and the third is the second enrollment only

#### ENR-4.10 The active enrollments come last in the order by the end date

- GIVEN a track with two active enrollments, and three ended ones, two of them with the same end date
- WHEN an administrator lists the enrollments of the track by the end date, latest first, and then earliest first
- THEN each answer has the ended enrollments in that order, the two of the same end date by the student's name
- AND in both answers the two active enrollments come last, by the student's name

#### ENR-4.11 The order applies to the whole list, in either direction

- GIVEN a track with four enrollments, two of them with the same start date
- WHEN an administrator lists them by the start date, latest first and earliest first, and by the student's name in reverse, each time page 0 and page 1 of size 2
- THEN the two pages of each answer together hold the four enrollments in the order asked for
- AND in both orders by the start date the two of the same date are by the student's name from A

### ENR-5 One's own enrollment

The system SHALL return, for any active caller, whatever roles they hold, the caller's own enrollments, active and ended, and nothing about anyone else's, the active one first and then the ended ones, latest end date first and, on the same end date, the one ended latest first (ENR-16): each with the track's code and name, the start date, the status, for an ended one the end date and the outcome, the name, email and phone of every coordinator of the track who is active and holds the coordinator role, and, for the active one, the same of every mentor of the enrollment or of its cohort (COH-9) who is active and holds the mentor role, each once; an ended one has no mentors (ENR-16). A caller without an enrollment gets an empty answer, not an error.

#### ENR-5.1 A student sees their own enrollment and the track's coordinators

- GIVEN a student enrolled on a track with three coordinators, one of them since disabled and one whose coordinator role has since been removed, and another student enrolled on another track
- WHEN the first student reads their own enrollments
- THEN the answer is their one enrollment, with the track's code and name, the start date and the name, email and phone of only the coordinator who is active and holds the role

#### ENR-5.2 A user without an enrollment gets an empty answer

- GIVEN an active user without roles and with no enrollment, while other students are enrolled
- WHEN the user reads their own enrollments
- THEN the response is 200 with no enrollment

#### ENR-5.3 A student sees the mentors who may lead them

- GIVEN a student whose enrollment has three mentors: one active with the mentor role, one since disabled, and one whose mentor role has since been removed
- WHEN the student reads their own enrollments
- THEN the enrollment has the name, email and phone of only the first mentor

#### ENR-5.4 A student sees the mentors of their cohort

- GIVEN a student whose enrollment is in a cohort with three mentors, the first also a mentor of the enrollment and the third since disabled, and a mentor of another cohort of the track
- WHEN the student reads their own enrollments
- THEN the enrollment has the first two mentors of the cohort, each once, and neither the disabled one nor the mentor of the other cohort

#### ENR-5.5 A student sees their ended enrollments without mentors

- GIVEN a student with an enrollment ended as `GRADUATED`, which had a mentor of its own and was in a cohort that still has an active enrollment and a mentor, an enrollment ended later as `WITHDRAWN`, and an active enrollment on another track
- WHEN the student reads their own enrollments
- THEN the answer is the active enrollment, then the one ended later, then the first
- AND each ended enrollment has its end date and its outcome and no mentor

### ENR-6 The history of an enrollment

The system SHALL record an enrollment, its end, with the mentors of the enrollment and of its cohort at that moment, marked ones included, and its return in the history of its track (TRK-7) and in the history of the student (USR-10), the end also in the history of each of those mentors, the assignment and removal of a mentor of an enrollment in those and in the history of the mentor, and the naming and removal of a mentor of a track in the history of the track and of the mentor, and, when accepting an invitation links the first sign-in identity of a student (ENR-19, INV-12), their sign-in in the history of the track of their active enrollment, if they have one, as the catalog of audited actions says (AUD-7).

#### ENR-6.1 An enrollment shows in the track's and the student's history

- GIVEN a student enrolled on a track by a coordinator, after which the track's code and name were changed
- WHEN an administrator reads the history of the track and the history of the student
- THEN the track's history has an entry with the coordinator as the actor, the student and the start date
- AND the student's history has an entry with the coordinator as the actor, the start date, and the track with the code and the name it had then

#### ENR-6.2 Assigning and removing a mentor show in three histories

- GIVEN a mentor assigned to an enrollment and later removed from it by a coordinator, after which the track's code and name were changed
- WHEN an administrator reads the history of the track, of the student and of the mentor
- THEN the track's history has an entry of the assignment and one of the removal, each with the coordinator as the actor, the student and the mentor
- AND the student's history has the two entries with the mentor, and the mentor's history the two entries with the student, each also with the track with the code and the name it had then

#### ENR-6.3 Naming and removing a mentor of a track show in two histories

- GIVEN a mentor named to a track and later removed from it by a coordinator of the track, after which the track's code and name were changed
- WHEN an administrator reads the history of the track and of the mentor
- THEN the track's history has an entry of the naming and one of the removal, each with the coordinator as the actor and the mentor
- AND the mentor's history has the two entries, each with the coordinator as the actor and the track with the code and the name it had then

#### ENR-6.4 Ending and returning an enrollment show in two histories

- GIVEN an enrollment with a mentor of its own, in a cohort with a mentor and another active enrollment, ended by a coordinator of its track and later returned by an administrator, after which the track's code and name were changed
- WHEN an administrator reads the history of the track, of the student and of the two mentors
- THEN the track's history has an entry of the end, with the coordinator as the actor, the student, the end date, the outcome and both mentors, and an entry of the return, with the administrator as the actor and the student
- AND the student's history has the two entries, each with its actor and the track with the code and the name it had then, the end also with the end date, the outcome and both mentors
- AND each mentor's history has an entry of the end, with the coordinator as the actor, the student, the track with the code and the name it had then, the cohort with its name, the end date and the outcome, and neither has an entry of the return

#### ENR-6.5 The first sign-in of a student shows in the track's history

- GIVEN a new student enrolled on a track (ENR-19), a student who has not signed in and whose enrollment on another track was ended, and a coordinator of each track
- WHEN each student accepts their invitation, and the coordinators read the history of their track
- THEN the first track's history has an entry of the sign-in with the new student as the actor and the student
- AND the second track's history has no such entry

#### ENR-6.6 A sign-in of a student who had signed in before records nothing in the track's history

- GIVEN a student of an active enrollment who has signed in, accepts an invitation for their email with another identity (INV-12.2) and accepts it again (INV-14), and a student of an active enrollment disabled by an administrator after signing in, who accepts a new invitation with the identity linked before (INV-12.5)
- WHEN an administrator reads the history of their tracks
- THEN neither history has an entry of a sign-in

### ENR-7 Enrollments and mentors on the track page

The client SHALL show on the track page (TRK-10), to a user with `ENROLLMENTS_READ`, the enrollments of the track as a paged list (PLT-9) with the student's name and email, the start date, for an ended one the end date and the outcome, the cohort, the mentors with the mark of those who lead it through the cohort, and the marks (ENR-4), those of the student only on an active enrollment, narrowed to a cohort chosen among the cohorts of the track (COH-8), with a search, a filter by status, all unless chosen, and a choice of the order, by the student, the start date or the end date in either direction (ENR-4), a change of the cohort keeping all three, and SHALL say, without a search and a status chosen, when the track has no enrollment yet and when the chosen cohort has none. To a user who may enroll on the track (ENR-1) it SHALL offer "Enroll student" on an active track, in a dialog that offers the candidates with their search and their marks (ENR-3) or, for a person who is not among them, a new student with the first name, the last name and the email (ENR-19) and, when email is enabled (IEM-10), the sending of the invitation email, on unless turned off, a start date, today unless changed, and a cohort of the track, none unless chosen, after a new student showing the link view (INV-19), which says when an existing invitation was used and until when it is valid, with each active enrollment whose student has not signed in yet, to a user who may enroll on the track, the state of their invitation, pending until its expiry, expired, or none open, with the email line as IEM-13 tells it when email is enabled (IEM-10), on each active enrollment of an active track whose student has not signed in yet copying the link of their invitation and getting a new link (INV-22), which behave as in the list of invitations (INV-17.1, INV-17.3, INV-18.1 to INV-18.3), except that when no invitation is open the confirmation says that a new invitation is created, on each active enrollment of an active track its end, in a dialog that asks for the end date, today unless changed, and the outcome, and says that the student loses access unless they hold another role (ENR-18), on each ended enrollment of an active track its return, after a confirmation, and on each active enrollment whose student is active and holds the student role the assignment of a mentor, in a dialog that offers the candidates with their search and the number of students and of cohorts each leads on the track (ENR-10), and the removal of a mentor of an active enrollment, not of one who leads it only through the cohort, after a confirmation that says when the mentor still leads it through the cohort. It SHALL say when the track has no mentor yet. It SHALL show with each mentor of the track the number of students they lead on it (ENR-15) and, to a user with `ENROLLMENTS_READ`, offer on request all the enrollments of the track that mentor leads (ENR-15), not a page of them, with the student's name and email, the start date, the marks, and the mark of those the mentor leads only through a cohort, and SHALL say when the mentor leads no student. To a user who may name the mentors of the track (ENR-1) it SHALL offer, only on an active track, both the naming of a mentor in a dialog that offers the candidates with their search (ENR-14) and the removal of a mentor of the track after a confirmation.

#### ENR-7.1 A refused enrollment or mentor assignment is explained and the list reloaded

- GIVEN the server refuses an enrollment, a new student included, its end or its return, a new link for its student (INV-22), a correction of its student (ENR-20), the assignment of a mentor, the naming or removal of a mentor of the track, or the candidates for any of them, with 409 `track-archived`, `student-not-eligible`, `student-already-enrolled`, `cohort-not-eligible`, `enrollment-not-active`, `student-signed-in`, `mentor-not-eligible`, `mentor-leads-enrollments` or `mentor-leads-cohorts`
- WHEN the client receives it
- THEN a message explains the refusal
- AND the track and its enrollments are shown as they are now

#### ENR-7.2 A taken email of a new student is reported and the values kept

- GIVEN the server refuses a new student with 409 `user-exists` or `invitation-exists`
- WHEN the client receives it
- THEN for `user-exists` the dialog says that the person is already in MentorHub and is enrolled from the candidates if they are one
- AND for `invitation-exists` it says that the person is already invited with other roles and can be enrolled once they accept the invitation or an administrator revokes it
- AND the entered name, email, start date and cohort are kept

### ENR-8 My enrollment

The client SHALL offer the My enrollment link only to a user who has an enrollment. The page SHALL show the user's enrollments, the active one first (ENR-5): each with the track, the start date, for an ended one the end date and the outcome, and the coordinators and the mentors to contact with their emails and phones, and SHALL say when the user is not enrolled yet, when the track has no coordinator to contact, and when the enrollment has no mentor to contact.

### ENR-9 Mentors of an enrollment

The system SHALL let a caller who may (ENR-1) assign as a mentor of an active enrollment, directly, an active user who holds the mentor role and is a mentor of the enrollment's track (ENR-13), and remove any mentor of it. An enrollment may have any number of mentors, and a user may lead any number of enrollments, on any track they are a mentor of. Any eligible user is assigned, the student of the enrollment, the caller and a mentor of the enrollment's cohort included. A mentor is assigned only while the student is active and holds the student role: for any other student, on an active enrollment, assigning a user who is not a mentor of the enrollment and listing the candidates (ENR-10) are 409 `student-not-eligible`, while the mentors already assigned stay and may be removed. When a mentor is later disabled or loses the mentor role, the assignment stays and grants nothing. Assigning a mentor already assigned, even one no longer eligible, or removing a user who is not a mentor of the enrollment or an id no user has, changes and records nothing. Parallel requests never end in a server error. A mentor of the enrollment's cohort leads it too (COH-9) without being a mentor of the enrollment: assigning them is a change, and removing them from the enrollment changes nothing. An ended enrollment has no mentors (ENR-16) and gets none: every assignment and removal, even one that would change nothing, and listing the candidates (ENR-10) are 409 `enrollment-not-active`, or 409 `track-archived` on an archived track (TRK-5), which comes first. Each change is audited (ENR-6).

#### ENR-9.1 A coordinator assigns and removes the mentors of an enrollment on their track

- GIVEN an enrollment on a track, a coordinator of the track, an active user with the mentor role who is a mentor of the track, and a mentor of the enrollment who has since been disabled
- WHEN the coordinator assigns the user and removes the disabled mentor
- THEN the enrollments of the track list the enrollment with the user as its only mentor

#### ENR-9.2 Only an active mentor of the track with the mentor role is assigned

- GIVEN an enrollment on a track, a mentor of the track who has since been disabled, a mentor of the track whose mentor role has since been removed, an active user with the mentor role who is not a mentor of the track, and an id that no user has
- WHEN an administrator assigns each as a mentor of the enrollment
- THEN each response is 409 `mentor-not-eligible`
- AND the enrollment has no new mentor and nothing is recorded

#### ENR-9.3 A repeated assignment or removal records nothing

- GIVEN an enrollment with a mentor and a mentor who has since lost the mentor role
- WHEN an administrator assigns each of them again, removes a user who is not a mentor of the enrollment, and removes an id that no user has
- THEN each response is a success, and the enrollment keeps the same two mentors
- AND nothing is recorded

#### ENR-9.4 Parallel assignments of one mentor assign them once

- GIVEN an enrollment and an active mentor of its track with the mentor role
- WHEN two administrators assign the user as its mentor at the same moment
- THEN both responses are a success, never 500
- AND the user is a mentor of the enrollment once, with one entry in each history

#### ENR-9.5 A mentor of the cohort is assigned to its enrollment directly

- GIVEN an enrollment in a cohort with two mentors
- WHEN an administrator assigns the first mentor of the cohort to the enrollment, and removes the second from it
- THEN the assignment has one entry in each history (ENR-6), and the removal changes and records nothing
- AND the enrollments of the track list the enrollment with both, only the second marked as through the cohort

#### ENR-9.6 An ended enrollment gets no mentor

- GIVEN an ended enrollment that had a mentor, and an active mentor of its track with the mentor role
- WHEN an administrator lists the candidates for its mentors, assigns the mentor of the track, assigns its former mentor, and removes its former mentor
- THEN each response is 409 `enrollment-not-active`
- AND after the track is archived, each of the same requests is 409 `track-archived`
- AND the enrollment has no mentor and nothing is recorded

#### ENR-9.7 A mentor is not assigned to a student who is disabled or without the student role

- GIVEN two active enrollments on a track, of a student since disabled and of a student whose student role has since been removed, and an active mentor of the track with the mentor role
- WHEN an administrator lists the candidates for the mentors of each enrollment and assigns the mentor of the track to each
- THEN each response is 409 `student-not-eligible`
- AND neither enrollment has a mentor and nothing is recorded

#### ENR-9.8 The mentors already assigned to such a student stay and may be removed

- GIVEN two active enrollments with two mentors each, of a student since disabled and of a student whose student role has since been removed
- WHEN an administrator assigns the first mentor of each enrollment to it again, and removes the second
- THEN each response is a success, and each enrollment has the first mentor only
- AND only the removals are recorded

### ENR-10 The candidates for mentors

The system SHALL let a caller who may assign the mentors of an enrollment (ENR-1) list the candidates for them without `USERS_READ`: the active users with the mentor role who are mentors of the enrollment's track and not its mentors, a mentor of its cohort included, each with their name and email, the number of active enrollments on the track they lead (ENR-15) and the number of cohorts of the track they are a mentor of that have not finished (COH-11), ordered by name, a page at a time (PLT-3), and narrowed by a search for a part of the name or the email.

#### ENR-10.1 The candidates are the eligible mentors of the track not yet assigned

- GIVEN an enrollment in a cohort, with a mentor, a coordinator of its track without `USERS_READ`, another active mentor of the track with the mentor role, an active mentor of the cohort with the mentor role, a mentor of the track who has since been disabled, a mentor of the track whose mentor role has since been removed, and an active user with the mentor role who is not a mentor of the track
- WHEN the coordinator lists the candidates for the mentors of the enrollment
- THEN only the other active mentor of the track and the mentor of the cohort are listed

#### ENR-10.2 The candidates have the students and the cohorts they lead on the track

- GIVEN an enrollment on an active track; a candidate for its mentors who is a mentor of a cohort of the track with one enrollment and was a mentor of a cohort of the track since finished, a mentor of another enrollment of the track in no cohort, and a mentor of an enrollment and of a cohort on another track; and a candidate who leads nothing
- WHEN an administrator lists the candidates for the mentors of the enrollment
- THEN the first candidate has 2 students and 1 cohort, and the second 0 and 0

### ENR-11 A mentor's students

The system SHALL return, for a caller with `ENROLLMENTS_READ_MENTORED`, the active enrollments the caller leads at the time of the request, as a mentor of the enrollment or of its cohort (COH-9), each once, and nothing about any other: each with the student's name and email, the track's code and name, the start date, the status and the cohort with its name, the student marked as in ENR-4, the enrollment marked when the caller leads it only through its cohort, ordered by the student's name and a page at a time (PLT-3). A caller who leads no enrollment gets an empty answer, not an error.

#### ENR-11.1 A mentor sees only the students they lead now

- GIVEN a mentor of three enrollments on two tracks, the student of one of them since disabled and of another without the student role since, an enrollment from which the mentor has been removed, and an enrollment of another mentor only
- WHEN the mentor reads their students
- THEN the answer is the three enrollments, ordered by the student's name, each with its track
- AND the disabled student is marked disabled and the other as without the student role, and the third is not marked

#### ENR-11.2 A mentor who lost the mentor role no longer sees their students

- GIVEN a mentor of an enrollment whose mentor role has since been removed
- WHEN the user reads their students
- THEN the response is 403 `forbidden`

#### ENR-11.3 A mentor of a cohort sees its students with their cohort

- GIVEN a mentor assigned to a cohort with three enrollments, the mentor also a mentor of the first of them and of an enrollment in no cohort; after the assignment, a student enrolled into the cohort, an enrollment added to it, and the third enrollment moved to another cohort of the track; and a cohort of the track with an enrollment, from which the mentor has been removed
- WHEN the mentor reads their students
- THEN the answer is the first and the second enrollments, the enrollment of the student enrolled into the cohort and the one added to it, each once and with the cohort's name, and the enrollment in no cohort the mentor is a mentor of, with none
- AND only the enrollments of the cohort other than the first are marked as led through the cohort
- AND neither the moved enrollment nor the enrollment of the cohort the mentor was removed from is listed

#### ENR-11.4 A mentor no longer sees the students whose enrollment ended

- GIVEN a mentor of an enrollment, and of a cohort with two enrollments, the first enrollment and the first of the cohort since ended
- WHEN the mentor reads their students
- THEN the answer is only the second enrollment of the cohort

### ENR-12 My students

The client SHALL offer the My students link only to a user with `ENROLLMENTS_READ_MENTORED`, and take anyone else who opens its address to the home page (PERM-7). The page SHALL show the enrollments the user leads (ENR-11) as a paged list (PLT-9) with the student's name and email, the track, the start date, the cohort, the marks, and the mark of a student led only through the cohort, and SHALL say when the user leads no student yet.

### ENR-13 Mentors of a track

The system SHALL let a caller who may (ENR-1) name as a mentor of an active track an active user who holds the mentor role, and remove any mentor of it unless they are a mentor of an active enrollment on the track (ENR-9), which is 409 `mentor-leads-enrollments`, or else a mentor of a cohort of the track, which is 409 `mentor-leads-cohorts`. A mentor whose enrollments and cohorts on the track have all finished is no longer their mentor (ENR-16, COH-9) and may be removed. A track may have any number of mentors, and a user may be a mentor of any number of tracks, a coordinator or a student of the track included. When a mentor is later disabled or loses the mentor role, they stay a mentor of the track, marked (TRK-4), and are not assigned to its enrollments (ENR-9) or its cohorts (COH-9). Naming a mentor already named, even one no longer eligible, or removing a user who is not a mentor of the track or an id no user has, changes and records nothing. On an archived track, every naming and removal, even one that would change nothing, and listing the candidates SHALL be 409 `track-archived` (TRK-5). The mentors of a track and the mentors of its enrollments and of its cohorts (COH-9) change one after another, so a mentor of an enrollment or of a cohort is always a mentor of its track. Parallel requests never end in a server error. Each change is audited (ENR-6).

#### ENR-13.1 A coordinator names and removes the mentors of their track

- GIVEN an active track with a mentor who leads no enrollment, a coordinator of the track, and an active user with the mentor role
- WHEN the coordinator names the user and removes the mentor
- THEN the track has the user as its only mentor

#### ENR-13.2 Only an active user with the mentor role is named

- GIVEN an active track, a disabled user with the mentor role, an active user without it, and an id that no user has
- WHEN an administrator names each as a mentor of the track
- THEN each response is 409 `mentor-not-eligible`
- AND the track has no new mentor and nothing is recorded

#### ENR-13.3 A repeated naming or removal records nothing

- GIVEN an active track with a mentor and a mentor who has since been disabled
- WHEN an administrator names each of them again, removes a user who is not a mentor of the track, and removes an id that no user has
- THEN each response is a success, and the track keeps the same two mentors
- AND nothing is recorded

#### ENR-13.4 A mentor of an enrollment on the track is not removed

- GIVEN an active track and a mentor of it who leads an enrollment on it
- WHEN an administrator removes the mentor from the track
- THEN the response is 409 `mentor-leads-enrollments`
- AND the user is still a mentor of the track and of the enrollment, and nothing is recorded

#### ENR-13.5 The mentors of an archived track cannot be changed

- GIVEN an archived track with a mentor, and an active user with the mentor role
- WHEN an administrator lists the candidates for its mentors, names the user, names the mentor again, removes the mentor, and removes a user who is not its mentor
- THEN each response is 409 `track-archived`
- AND the track keeps its one mentor and nothing is recorded

#### ENR-13.6 Parallel namings of one mentor name them once

- GIVEN an active track and an active user with the mentor role
- WHEN two administrators name the user as its mentor at the same moment
- THEN each response is a success, never 500
- AND the user is a mentor of the track once, with one entry in each history

#### ENR-13.7 A removal from the track at the moment of an assignment never leaves an enrollment with a mentor from outside the track

- GIVEN an enrollment on a track and an active mentor of the track who leads no enrollment
- WHEN one administrator removes the mentor from the track while another assigns them to the enrollment, at the same moment
- THEN exactly one request succeeds, and the other is 409 `mentor-leads-enrollments` or `mentor-not-eligible`, never 500
- AND either the user is a mentor of the track and of the enrollment, or of neither

#### ENR-13.8 A mentor of an empty cohort or of one under way is not removed from the track

- GIVEN an active track with a cohort with no enrollment, a cohort with an enrollment, and a cohort with an ended and an active enrollment; a mentor of the track who is a mentor of the first cohort and of no enrollment, another who is a mentor of the second cohort and of its enrollment, and a third who is a mentor of the third cohort only
- WHEN an administrator removes each mentor from the track
- THEN the first and the third responses are 409 `mentor-leads-cohorts` and the second 409 `mentor-leads-enrollments`
- AND all three users are still mentors of the track and of their cohorts, and nothing is recorded

#### ENR-13.9 A removal from the track at the moment of an assignment to a cohort never leaves a cohort with a mentor from outside the track

- GIVEN a cohort with no enrollment on an active track and an active mentor of the track who leads no enrollment and no cohort
- WHEN one administrator removes the mentor from the track while another assigns them to the cohort, at the same moment
- THEN exactly one request succeeds, and the other is 409 `mentor-leads-cohorts` or `mentor-not-eligible`, never 500
- AND either the user is a mentor of the track and of the cohort, or of neither

#### ENR-13.10 A mentor whose students have all finished leaves the track

- GIVEN an active track and a mentor of it who was a mentor of an enrollment since ended and of a cohort since finished (COH-11), and leads nothing else on the track
- WHEN an administrator removes the mentor from the track
- THEN the removal succeeds, the user is no longer a mentor of the track, and its removal is the only entry recorded (ENR-6.3)

### ENR-14 The candidates for the mentors of a track

The system SHALL let a caller who may name the mentors of a track (ENR-1) list the candidates for them without `USERS_READ`: the active users with the mentor role who are not its mentors, each with their name and email, ordered by name, a page at a time (PLT-3), and narrowed by a search for a part of the name or the email.

#### ENR-14.1 The candidates are the eligible mentors not yet named

- GIVEN an active track with a mentor, a coordinator of the track without `USERS_READ`, another active user with the mentor role, a disabled user with the mentor role, and an active user without it
- WHEN the coordinator lists the candidates for the mentors of the track
- THEN only the other active user with the mentor role is listed

### ENR-15 Students of the mentors of a track

The system SHALL return with each mentor of a track (TRK-4), marked or not, the number of active enrollments on the track that the user leads, as a mentor of the enrollment or of its cohort (COH-9), each counted once, whatever the marks of their students, and SHALL narrow the enrollments of a track (ENR-4), for a caller with `ENROLLMENTS_READ`, to those a given user leads in the same way, each with all its mentors. A user who leads no enrollment on the track narrows it to an empty answer, not an error.

#### ENR-15.1 Each mentor of a track has the number of students they lead on it

- GIVEN a track with three mentors: the first a mentor of two enrollments on it, one of them of a student since disabled, removed from a third enrollment on it, and a mentor of an enrollment on another track; the second since disabled and a mentor of one enrollment on it; the third a mentor of none
- WHEN a coordinator views the track
- THEN the first mentor has 2 students, the second 1 and the third 0

#### ENR-15.2 The enrollments of a track are narrowed to those of one mentor

- GIVEN a track with three enrollments, a mentor of the first and the second, another mentor of the second and the third, and an enrollment on another track the first mentor leads
- WHEN a coordinator of another track lists the enrollments of the track narrowed to the first mentor
- THEN the answer is the first and the second enrollments, ordered by the student's name
- AND the second has both its mentors

#### ENR-15.3 A user who leads no student on the track narrows the list to nothing

- GIVEN a track with an enrollment, a mentor of the track who leads none, a mentor of an enrollment on another track only, and an id that no user has
- WHEN an administrator lists the enrollments of the track narrowed to each
- THEN each response is 200 with no enrollment

#### ENR-15.4 The students of a mentor of a track count those of their cohorts once

- GIVEN a track with a cohort of two enrollments, a mentor of the cohort who is also a mentor of the first of them and of an enrollment in no cohort, and an enrollment since taken out of the cohort
- WHEN a coordinator views the track, and lists its enrollments narrowed to the mentor
- THEN the mentor has 3 students
- AND the list is the two enrollments of the cohort and the enrollment in no cohort the mentor is a mentor of

#### ENR-15.5 The ended enrollments of a mentor are neither listed nor counted

- GIVEN a track with a mentor of two enrollments, the first since ended
- WHEN a coordinator views the track, and lists its enrollments narrowed to the mentor
- THEN the mentor has 1 student
- AND the list is the second enrollment only

### ENR-16 Ending an enrollment

The system SHALL let a caller who may (ENR-1) end an active enrollment with an end date and an outcome the caller gives: the end date not after the center's current date and not before the start date, or, for an enrollment whose start date is still ahead, not before the current date; and the outcome `GRADUATED`, `EXPELLED` or `WITHDRAWN`. A missing or invalid one is 400 `validation-failed`. The enrollment is `ENDED` from the moment it is recorded, and keeps the end date, the outcome, who ended it and when, and its cohort; the same request removes its mentors, who are named in the entry of the end (ENR-6), and when the end leaves its cohort finished, the mentors of the cohort (COH-9). Ending an ended enrollment is 409 `enrollment-not-active`, or 409 `track-archived` on an archived track (TRK-5), which comes first. A user leads an enrollment, as a mentor of it or of its cohort (ENR-9, COH-9), only while it is active; an ended enrollment has no mentors, and the mentors of a cohort that still has an active enrollment do not lead its ended ones. So an ended enrollment is not among a mentor's students (ENR-11), is not counted among the students a mentor leads (ENR-10, ENR-15), is counted apart among the students of its cohort (COH-5), is not a candidate for a cohort (COH-6), and gets no mentor and no other cohort (ENR-9, COH-3). The end closes the student's access (ENR-18), and the student may be enrolled again (ENR-2). An end, a return (ENR-17) and the changes of the enrollment's mentors and cohort take effect one after another, and parallel requests never end in a server error. The end is audited (ENR-6).

#### ENR-16.1 A coordinator ends an enrollment on their track

- GIVEN an enrollment in a cohort, with a mentor, on an active track, and a coordinator of the track
- WHEN the coordinator ends it with the current date as the end date and the outcome `GRADUATED`
- THEN the response is the enrollment with the status `ENDED`, the end date and the outcome
- AND the enrollments of the track list it so, with its cohort and without a mentor, and the entry of the end names its mentor (ENR-6.4)
- AND the student is a candidate for enrollment (ENR-3) and is enrolled on the track again

#### ENR-16.2 An invalid end is rejected

- GIVEN an active enrollment
- WHEN an administrator ends it without an end date, without an outcome, with an end date before its start date, and with an end date after the current date
- THEN each response is 400 `validation-failed` naming the field
- AND the enrollment is still active and nothing is recorded

#### ENR-16.3 An ended enrollment is not ended again

- GIVEN an enrollment ended as `GRADUATED`, and an ended enrollment on a track since archived
- WHEN an administrator ends each again as `EXPELLED`
- THEN the first response is 409 `enrollment-not-active` and the second 409 `track-archived`
- AND both enrollments keep their end date and the outcome `GRADUATED`, and nothing is recorded

#### ENR-16.4 A coordinator ends and returns only on a track they coordinate

- GIVEN an active and an ended enrollment on a track, a coordinator of another track only, and a coordinator who has been removed from the track
- WHEN each coordinator ends the active enrollment and returns the ended one
- THEN each response is 403 `forbidden`
- AND both enrollments are as they were and nothing is recorded

#### ENR-16.5 Parallel ends of one enrollment end it once

- GIVEN an active enrollment
- WHEN two administrators end it at the same moment, with different outcomes
- THEN one response is the ended enrollment and the other 409 `enrollment-not-active`, never 500
- AND the enrollment has the outcome of the request that succeeded, with one entry of the end in each history

#### ENR-16.6 An enrollment not started yet is ended from the current date

- GIVEN an active enrollment whose start date is still ahead
- WHEN a coordinator of its track ends it with the current date as the end date and the outcome `WITHDRAWN`, after a refused attempt with the day before
- THEN the first attempt is 400 `validation-failed` and the second the enrollment with the status `ENDED`
- AND the student is enrolled on the track again

#### ENR-16.7 An end at the moment of an assignment never leaves an ended enrollment with a new mentor

- GIVEN an active enrollment and an active mentor of its track with the mentor role who is not its mentor
- WHEN one administrator ends the enrollment while another assigns the mentor to it, at the same moment
- THEN the end succeeds, and the assignment is either a success made before the end or 409 `enrollment-not-active`, never 500
- AND the ended enrollment has no mentor; when the assignment succeeded, it has one entry in each history and the entry of the end names the mentor

### ENR-17 Returning an ended enrollment

The system SHALL let a caller who may (ENR-1) return an ended enrollment on an active track to `ACTIVE`, whatever the student's status or roles: its end date and outcome are cleared, and it keeps its cohort; it comes back without mentors of its own (ENR-16), and is led by the mentors of its cohort, if any (COH-9). Returning the enrollment of a student who has another active enrollment is 409 `student-already-enrolled`, and returning one on an archived track 409 `track-archived` (TRK-5). The return gives the student's access back (ENR-18). Returning an active enrollment changes and records nothing. A return, an enrollment of the same student (ENR-2) and the archiving of the track (TRK-5) take effect one after another, so a student never has two active enrollments and an archived track never has an active enrollment; parallel requests never end in a server error. The return is audited (ENR-6).

#### ENR-17.1 A coordinator returns an ended enrollment

- GIVEN an ended enrollment that had a mentor of its own, in a cohort with a mentor and another active enrollment, on an active track, and a coordinator of the track
- WHEN the coordinator returns it
- THEN the response is the enrollment with the status `ACTIVE`, without an end date or an outcome, in its cohort
- AND the enrollments of the track list it with the mentor of the cohort only
- AND the mentor of the cohort reads the enrollment among their students (ENR-11), and its former mentor does not

#### ENR-17.2 A return is refused when the student studies elsewhere or the track is archived

- GIVEN an ended enrollment of a student since enrolled on another track, and an ended enrollment on a track since archived
- WHEN an administrator returns each
- THEN the first response is 409 `student-already-enrolled` and the second 409 `track-archived`
- AND both enrollments are still ended and nothing is recorded

#### ENR-17.3 Returning an active enrollment records nothing

- GIVEN an active enrollment
- WHEN an administrator returns it
- THEN the response is the enrollment, still active, and nothing is recorded

#### ENR-17.4 A return at the moment of an enrollment never leaves two active enrollments

- GIVEN an ended enrollment of a student who has no active enrollment, and another active track
- WHEN one administrator returns the enrollment while another enrolls the student on the other track, at the same moment
- THEN exactly one request succeeds, and the other is 409 `student-already-enrolled`, never 500
- AND the student has one active enrollment

#### ENR-17.6 A return at the moment of archiving never leaves an active enrollment on an archived track

- GIVEN an active track whose only enrollment has ended
- WHEN one administrator returns the enrollment while another archives the track, at the same moment
- THEN exactly one request succeeds, and the other is 409 `track-archived` or `track-has-active-enrollments`, never 500
- AND either the track is active with the enrollment active, or archived with the enrollment ended

#### ENR-17.7 An enrollment is returned whatever the student's status or roles

- GIVEN an ended enrollment on an active track whose student, without the student role, has since been disabled by an administrator for a security concern
- WHEN a coordinator of the track returns it
- THEN the response is the enrollment with the status `ACTIVE`
- AND the student holds the student role and is still disabled for a security concern
- AND the enrollments of the track list it with the student marked disabled (ENR-4)

### ENR-18 Access follows the study

The system SHALL, when an enrollment ends (ENR-16, COH-11), remove the student role from its student, and disable a student who is then active and holds no role the running version knows (decision 0004), with the reason that matches the outcome: `GRADUATED` for `GRADUATED`, `EXPELLED` for `EXPELLED`, `LEFT_PROGRAM` for `WITHDRAWN`. A former student is a user with an ended enrollment and no active one, who holds no role the running version knows other than the student role, and is active or disabled with one of these three reasons. Returning an enrollment (ENR-17) or enrolling a former student (ENR-2) gives the student role back to a student who lacks it and enables one disabled with one of these reasons, clearing the reason and the comment; a student disabled with another reason stays disabled until an administrator enables them (USR-5). These changes are made with the end, the return or the enrollment, by whoever makes it, without `USERS_MANAGE` (PERM-1), and are audited with that person as the actor (AUD-7). The ends, returns and enrollments of one student take effect one after another, so a student with an active enrollment is never left disabled by the end of another, and parallel requests never end in a server error. An end also revokes the open invitation for the email of a student who has not signed in (INV-23). Only the role, the status and that invitation change; the student's data is kept.

#### ENR-18.1 An end disables a student left without roles, with the reason of the outcome

- GIVEN three active users who hold only the student role, each enrolled on an active track, and a coordinator of the track without `USERS_MANAGE`
- WHEN the coordinator ends the first enrollment as `GRADUATED`, the second as `EXPELLED` and the third as `WITHDRAWN`
- THEN each student is disabled without the student role, with the reason `GRADUATED`, `EXPELLED` and `LEFT_PROGRAM` respectively, and their next request is refused with 403 `access-ended` (IDN-3)
- AND each student's history has an entry of the removed role and one of the disabling, with the coordinator as the actor

#### ENR-18.2 A student who holds another role keeps access

- GIVEN an active user who holds the student role and another role, enrolled on an active track
- WHEN an administrator ends the enrollment
- THEN the user is active and holds only the other role
- AND the user's history has an entry of the removed role and none of a disabling

#### ENR-18.3 A return gives access back to a former student

- GIVEN an ended enrollment on an active track whose student was disabled by its end as `EXPELLED`, and a coordinator of the track without `USERS_MANAGE`
- WHEN the coordinator returns it
- THEN the student is active, holds the student role, and has no reason or comment of a disabling
- AND the student's history has an entry of the added role and one of the enabling, with the coordinator as the actor

#### ENR-18.4 A former student is a candidate, and enrolling gives access back

- GIVEN an active track and a coordinator of it; a former student disabled as `GRADUATED`, an active user whose enrollment ended and who holds another role and not the student role, and a user disabled for a security concern after their enrollment ended
- WHEN the coordinator lists the candidates for the track and enrolls the former student
- THEN the candidates are the former student, marked disabled, and neither of the other two users
- AND the former student is enrolled, active and holds the student role, and their history has the entries of the enrollment, the added role and the enabling, with the coordinator as the actor

#### ENR-18.5 An end and a return of one student at the same moment never leave them locked out

- GIVEN a student with an active enrollment on one track and an enrollment ended as `GRADUATED` on another, both active tracks, who holds only the student role
- WHEN one administrator ends the active enrollment as `GRADUATED` while another returns the ended one, at the same moment
- THEN the end is 200, and the return is 200 or 409 `student-already-enrolled`, never 500
- AND if the student has an active enrollment, they are active and hold the student role; otherwise they are disabled as `GRADUATED` without it

### ENR-19 Enrolling a new student

The system SHALL let a caller who may enroll on a track (ENR-1), without `USERS_INVITE`, enroll on it a person who is not a user, from their first name and an optional last name, saved by the rules of a profile (USR-8), and their email, kept by the rules of an invitation's email (INV-2), and a start date and a cohort as in ENR-2. Together or not at all, it SHALL create an active user with that profile, the student role and no linked sign-in identity, a pending invitation for the email with the student role, created by the caller (INV-2), and the enrollment, and respond with the enrollment and the link of the invitation (INV-9). The student is linked to a sign-in identity only by accepting that invitation or another one for their email (INV-12, IDN-4). An open invitation for the email, pending or expired, that grants no role other than the student role, whoever created it, SHALL be used instead of a new one: its expiry restarts as at its creation, its link stays the same, and the response says that an existing invitation was used, with its new expiry. An email of any user, or of an open invitation with another role, compared ignoring case, SHALL be refused with 409 and create nothing; a user is enrolled from the candidates (ENR-3), if they are one. With email enabled the caller may ask for the invitation email (IEM-3). Each creation is audited (AUD-7). Parallel requests never end in a server error.

#### ENR-19.1 A coordinator enrolls a new student

- GIVEN an active track with a cohort, and a coordinator of it without `USERS_INVITE`
- WHEN the coordinator enrolls a new student with a first name, a last name and an email that no user or invitation has, a start date and the cohort
- THEN the response is a new `ACTIVE` enrollment of the student on the track in the cohort, with the start date, and the link of an invitation
- AND the student is an active user with the given profile and the student role, and no sign-in identity is linked to them
- AND a pending invitation for the email with the student role exists, created by the coordinator
- AND the student's history has only the entries of their creation and of the enrollment, with the coordinator as the actor

#### ENR-19.2 The new student signs in to the same record

- GIVEN a new student enrolled on a track, and a signed-in identity with their verified email and other names in its token
- WHEN the identity accepts the student's invitation
- THEN the identity is linked to the same user, who keeps the profile entered at the enrollment, the student role and the enrollment
- AND the identity's next request passes the gate (IDN-3)

#### ENR-19.3 A taken email creates nothing

- GIVEN an active track, a coordinator of it, an active user, a former student disabled as `GRADUATED` (ENR-18), and an open invitation with the mentor and student roles for an email no user has
- WHEN the coordinator enrolls a new student with the email of each, in other capital letters
- THEN the responses for the two users are 409 `user-exists`
- AND the response for the invitation is 409 `invitation-exists`
- AND no user, invitation or enrollment is created and nothing is recorded

#### ENR-19.4 An invalid or refused new student creates nothing

- GIVEN an active track, an archived track, a cohort of another track, and an administrator
- WHEN the administrator enrolls a new student on the active track with a blank first name, with an email that is blank or malformed, or without a start date, and on it into the cohort of the other track, and a valid new student on the archived track
- THEN the responses are 400 `validation-failed` naming the field, 409 `cohort-not-eligible` and 409 `track-archived` respectively
- AND no user, invitation or enrollment is created and nothing is recorded

#### ENR-19.5 Parallel new students with one email create one

- GIVEN two active tracks, a coordinator of each, and an email no user or invitation has
- WHEN the two coordinators enroll a new student with that email at the same moment, one on each track
- THEN one response is a new enrollment and the other 409 `user-exists`, never 500
- AND one user, one invitation and one enrollment are created

#### ENR-19.6 An open invitation of an administrator is used and extended

- GIVEN an active track, a coordinator of it, and an expired invitation with the student role, created by an administrator for an email no user has
- WHEN the coordinator enrolls a new student with that email, in other capital letters
- THEN the response is a new enrollment with the link the invitation had, saying that an existing invitation was used, with an expiry the link lifetime after the request
- AND the invitation is pending, still created by the administrator, and is the only one for the email
- AND its link, as the administrator had it, previews (INV-10.1)

### ENR-20 Correcting a new student before they sign in

The system SHALL let a caller who may enroll on a track (ENR-1), without `USERS_MANAGE` or `USERS_INVITE`, correct the first name, the last name and the email of the student of an active enrollment on it who has no linked sign-in identity, in one request that changes all of them or nothing: the names by the rules of a profile (USR-8), so that the last name may be cleared, the email by the rules of an invitation's email (INV-2). A student who is disabled, lacks the student role or holds any other role the running version knows (decision 0004) SHALL be refused with 409 `student-not-eligible`, so that a correction never hands over an account with more access than a student's. An email of another user, or of an open invitation with a role other than the student role, compared ignoring case, SHALL be refused with 409 `user-exists` or `invitation-exists`, and so SHALL any correction while an open invitation for the student's email grants such a role. When the email changes other than in capital letters and an invitation for the old email is open, pending or expired, it SHALL be revoked as INV-6 does, and a pending invitation for the new email with the student role, created by the caller (INV-2), takes its place, or an open invitation for the new email that grants only the student role is used as ENR-19 says; the response then has the link of that invitation (INV-9), and with email enabled the caller may ask for the invitation email (IEM-3). Without an open invitation for the old email only the email changes: an open invitation for the new email is left as it is, and the caller gives a new link afterwards as INV-22 says. An email that differs only in capital letters is stored as entered and leaves the invitation as it is. An enrollment that is not active is 409 `enrollment-not-active`, a student with a linked identity 409 `student-signed-in`, and an id no enrollment has 404 `not-found`. A correction, an acceptance of the student's invitation, an end of their enrollment or their disabling (INV-23), a new link (INV-22) and another correction take effect one after another, and so do a correction and another correction or a new student (ENR-19) with the same email, so that one user has it; parallel requests never end in a server error. A changed name and a changed email are audited (AUD-7); a correction that changes nothing records nothing, and a refused one changes and records nothing.

#### ENR-20.1 A coordinator corrects the name and the email

- GIVEN an active track, a coordinator of it without `USERS_MANAGE` or `USERS_INVITE`, and the active enrollment on it of a student who has not signed in, with a pending invitation
- WHEN the coordinator corrects the student's first name, last name and email, to an email no user or invitation has
- THEN the response has the enrollment with the corrected student and the link of a new pending invitation for the new email with the student role, created by the coordinator
- AND the old invitation is `REVOKED` by the coordinator, and its link is invalid (INV-10.2)
- AND the student's history has an entry of the profile change with the old and the new names, and one of the email change with the old and the new email, with the coordinator as the actor

#### ENR-20.2 A name alone leaves the invitation as it is

- GIVEN the active enrollment of a student who has not signed in, with a pending invitation, and a coordinator of its track
- WHEN the coordinator corrects the student's last name, then saves the same values again
- THEN the first response has the corrected last name and no link, and the invitation is still pending with its link
- AND the student's history has one new entry, of the profile change, and the second save records nothing

#### ENR-20.3 Without an open invitation only the email changes, and capital letters keep the invitation

- GIVEN the active enrollments of two students who have not signed in, the invitation of the first revoked by an administrator and that of the second pending, and a coordinator of their track
- WHEN the coordinator corrects the first student's email to one no user or invitation has, and the second's to the same email in other capital letters
- THEN the first student has the new email, no invitation is created and the response has no link
- AND the second student has the email as entered, and their invitation is still pending with its link
- AND each student's history has an entry of the email change

#### ENR-20.4 An open invitation for the new email is used

- GIVEN the active enrollment of a student who has not signed in, with an expired invitation, a coordinator of its track, and an expired invitation with the student role, created by an administrator for an email no user has
- WHEN the coordinator corrects the student's email to that email
- THEN the response has the link the administrator's invitation had, and that invitation is pending, still created by the administrator, with an expiry the link lifetime after the request
- AND the student's old invitation is `REVOKED` by the coordinator
- AND the student's history has an entry of the email change with the coordinator as the actor

#### ENR-20.5 A taken email changes nothing

- GIVEN the active enrollment of a student who has not signed in, with a pending invitation, a coordinator of its track, another user, and an open invitation with the mentor and student roles for an email no user has
- WHEN the coordinator corrects the student's first name together with the email of the user in other capital letters, and then with the email of that invitation
- THEN the responses are 409 `user-exists` and 409 `invitation-exists`
- AND the student's names, email and invitation are unchanged and nothing is recorded

#### ENR-20.6 A coordinator of another track is refused

- GIVEN the active enrollment of a student who has not signed in, and a coordinator of another track
- WHEN the coordinator corrects the student's name and email
- THEN the response is 403 `forbidden`
- AND nothing is changed or recorded

#### ENR-20.7 Students and requests outside the rule are refused

- GIVEN a coordinator of an active track and, on it, the active enrollment of a student who has signed in, the ended enrollment of a student who has not, the active enrollments of students who have not signed in: one disabled by an administrator, one whose student role an administrator removed, one to whom an administrator added the coordinator role, one with an open invitation from an administrator with the mentor and student roles, and one with a pending invitation; and an id no enrollment has
- WHEN the coordinator corrects the name and the email of each student, only the name of the one with the mentor invitation, the last one with a blank first name and then with a malformed email, and corrects the id
- THEN the responses are 409 `student-signed-in`, 409 `enrollment-not-active`, 409 `student-not-eligible` for the disabled student, the one without the role and the one with the coordinator role, 409 `invitation-exists`, 400 `validation-failed` naming the field, and 404 `not-found`
- AND nothing is changed or recorded

#### ENR-20.8 A correction at the moment of an acceptance never leaves a signed-in student with another email

- GIVEN the active enrollment of a student who has not signed in, with a pending invitation, and a coordinator of its track
- WHEN the coordinator corrects the student's email while an identity with the verified old email accepts the invitation, at the same moment
- THEN each response is 200 or the refusal of the later one, 409 `student-signed-in` for the correction or 404 `invitation-invalid` for the acceptance, never 500
- AND either the student is signed in with the old email and the invitation for it accepted, or the student has the new email, the old invitation is `REVOKED` and no identity is linked

#### ENR-20.9 Parallel requests with one email give it to one user

- GIVEN the active enrollments on two tracks of two students who have not signed in, a coordinator of each track, and an email no user or invitation has
- WHEN the first coordinator corrects the first student's email to it, while the second corrects the second student's email to it, and, in another case, while the second enrolls a new student with it on their track
- THEN one response is 200 and the other 409 `user-exists`, never 500
- AND one user has the email, and one pending invitation for it exists

### ENR-21 Correcting a new student on the track page

The client SHALL offer, to a user who may enroll on the track (ENR-1), on each active enrollment of an active track whose student has not signed in yet, the correction of the student in a dialog with their first name, last name and email, and, when email is enabled (IEM-10) and only once the email is changed other than in capital letters while the student has an open invitation, the sending of the invitation email, on when the student's open invitation has a latest email (IEM-9) and off otherwise. After a correction whose response has a link, it SHALL show the link view (INV-19), and after every correction the enrollments as they are now.

#### ENR-21.1 The email choice appears with a changed email and follows the invitation

- GIVEN email is enabled, and on an active track the active enrollments of three students who have not signed in, the invitation of the first open with a latest email, that of the second open without one, and that of the third revoked, and a coordinator of the track
- WHEN the coordinator opens the correction of each student, changes the email only in capital letters, then changes it to another email
- THEN before the second change no dialog offers the email choice
- AND after it the choice is on for the first student, off for the second, and not offered for the third

#### ENR-21.2 A taken email is reported and the values kept

- GIVEN the server refuses a correction with 409 `user-exists` or `invitation-exists`
- WHEN the client receives it
- THEN the dialog says, for `user-exists`, that the email belongs to another person in MentorHub and, for `invitation-exists`, that the email or the student's invitation is in use with other roles
- AND the entered names and email are kept

## Known limitations

- Apart from its cohort (COH-3), its end and its return, an enrollment cannot be changed or cancelled: a mistaken one, a wrong start date included, is ended and stays in the histories. The end date and the outcome of an ended enrollment are changed only by returning it and ending it again; between the two the student has access again, and their history has the entries of both changes of access (ENR-18).
- A caller with `ENROLLMENTS_READ`, a coordinator of any track included, sees the end date and the outcome of every ended enrollment, whether the student graduated, was expelled or withdrew, and a caller with `TRACKS_READ` sees them in the track's history (TRK-7).
- An ended enrollment shows no mentor, to coordinators and to the student alike: who led it is kept only in the histories (ENR-6). A returned enrollment gets its mentors assigned again.
- A user enrolled, or assigned or named as a mentor, at the moment an administrator disables them or removes their student or mentor role may keep an enrollment or an assignment that is already marked (ENR-4, TRK-4). Likewise, a mentor assigned at the moment the student is disabled or loses the student role may stay assigned.
- A coordinator removed from the track, or losing the role, at the moment they enroll a student, name or remove a mentor of the track, or assign or remove a mentor of an enrollment may still do it; the entry names that coordinator as the actor.
- Without `USERS_READ`, a caller with `ENROLLMENTS_READ` sees the names and emails of enrolled students, a caller who may enroll on a track those of every candidate, a caller with `TRACKS_READ` the students enrolled on a track and their mentors in its history (TRK-7), a student the names, emails and phones of the coordinators of their track and of their mentors, a caller with `ENROLLMENTS_READ` also the names and emails of the mentors of every enrollment and of every cohort, a caller who may assign or name mentors those of every candidate mentor, and a mentor the names and emails of the students they lead, their tracks and their cohorts.
- A student who holds another role when their enrollment ends stays active and still reads their own enrollments (ENR-5). Like a mentor or a coordinator who was a student before, they are enrolled again only once an administrator gives them the student role (USR-6).
- An administrator who changes a student's roles or status at the moment their enrollment ends, returns or starts may see the change overwritten by the access lifecycle, or the other way round; each change is audited.

## Out of scope

- Changing an enrollment other than its cohort and its end, cancelling it, and moving a student to another track.
- Correcting the phone of a student who has not signed in, and the email of a student who has signed in (USR-8).
- An end scheduled for a later date. Ending all the active enrollments of a cohort at once is described by cohorts (COH-11).
- The result of the job interview after the end.
- A page of one enrollment and a history of its own.
- The enrollments of a user shown on the user page; the user's history shows when they were enrolled (USR-10).
- Filters other than by cohort and by status in the enrollments on the track page.
