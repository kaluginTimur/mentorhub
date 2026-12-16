# Enrollments

## Purpose

Who studies on which track. An enrollment links one student to one track from a start date; a coordinator of the track, or an administrator, records it, names the mentors who teach on the track, and assigns among them the mentors who lead the student, directly or through the student's cohort (COH-9). A mentor sees the students they lead. Coordinators and administrators see the students of every track, since the center interviews candidates across its tracks and everyone knows who went where; a student sees their own enrollment and whom to contact, their coordinators and mentors. An enrollment may be in a cohort of its track, an intake, as cohorts (COH) describe. An enrollment ends with its outcome and stays in the histories, keeping who led the student; an ended one may be returned. A student's access follows their study: it closes when the study ends and opens again when they return to it. Apart from that and its cohort, an enrollment cannot be changed or cancelled. Tracks and their coordinators are described by tracks (TRK), roles and permissions by authorization (PERM), recorded changes by audit (AUD). The API contract holds the fields, limits and response shapes.

## Requirements

### ENR-1 Who may do what

The system SHALL require `ENROLLMENTS_READ` to read the enrollments of a track. A user reads their own enrollments with no permission, only an active user (IDN-3). Enrolling a student on a track, ending and returning an enrollment on it, naming and removing the mentors of the track, assigning and removing the mentors of an enrollment on it, and listing the candidates for each, SHALL need `ENROLLMENTS_MANAGE`, which allows it on any track, or `ENROLLMENTS_MANAGE_COORDINATED` together with being a coordinator of that track at the time of the request (decision 0004). The track tells the caller whether they may enroll on it and name its mentors, by the permission and the relation alone, whatever its status.

#### ENR-1.1 Reading the enrollments of a track needs ENROLLMENTS_READ

- GIVEN a track with an enrollment, and an active user without `ENROLLMENTS_READ`, such as a mentor of the enrollment or the enrolled student
- WHEN the user lists the enrollments of the track, and lists them narrowed to themselves (ENR-15)
- THEN each response is 403 `forbidden`

#### ENR-1.2 A coordinator enrolls only on a track they coordinate

- GIVEN two active tracks, a coordinator of the first only, and an active user with the student role
- WHEN the coordinator lists the candidates for the second track and enrolls the user on it
- THEN each response is 403 `forbidden`
- AND the second track does not tell the coordinator that they may enroll on it
- AND the user is not enrolled and nothing is recorded

#### ENR-1.3 A coordinator removed from a track no longer enrolls on it

- GIVEN an active track, a coordinator who has been removed from it, and an active user with the student role
- WHEN the former coordinator lists the candidates for the track and enrolls the user on it
- THEN each response is 403 `forbidden`
- AND the user is not enrolled and nothing is recorded

#### ENR-1.4 An unknown track is not found

- GIVEN an administrator, a coordinator of a track, and an id that no track has
- WHEN each lists the enrollments of that id, lists them narrowed to a mentor (ENR-15), lists the candidates for it, enrolls a student on it, lists the candidates for its mentors, and names and removes a mentor of it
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

The system SHALL let a caller who may (ENR-1) enroll on an active track an active user who holds the student role and has no active enrollment, or a former student (ENR-18), from a start date the caller gives: any date, past or future, and in a cohort of the track when the caller gives one; a cohort that is not of the track, or an id no cohort has, is 409 `cohort-not-eligible`. The enrollment is `ACTIVE` from the moment it is recorded, whatever its start date, and keeps the student, the track, the start date, the cohort, who enrolled and when. A student has at most one active enrollment at a time, on any track. A user who coordinates the track, the caller included, is enrolled like anyone else. The entries of an enrollment into a cohort name the cohort (ENR-6), and enrolling into a finished cohort removes from it its mentors who are no longer mentors of the track (COH-9). When the student is later disabled or loses the student role, the enrollment stays. Enrolling a former student gives them access back (ENR-18). Parallel requests never end in a server error.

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

The system SHALL return, for a caller with `ENROLLMENTS_READ`, the enrollments of an active or an archived track, active and ended, ordered by the student's name and a page at a time (PLT-3). Each has the student's name and email, the start date, the status, for an ended one the end date and the outcome, the cohort with its name, and its mentors, those of the enrollment and those of its cohort (COH-9), who lead it or, for an ended one, led it (ENR-16), each once, with their names and emails; a mentor who leads it only through the cohort is marked so. The student is marked when disabled or no longer holding the student role, and a mentor when disabled or no longer holding the mentor role. The list may be narrowed to the enrollments one user leads or led (ENR-15), to the enrollments of one cohort, or to both; a cohort of another track, or an id no cohort has, narrows it to an empty answer, not an error.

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

### ENR-5 One's own enrollment

The system SHALL return, for any active caller, whatever roles they hold, the caller's own enrollments, active and ended, and nothing about anyone else's, the active one first and then the ended ones, latest end date first and, on the same end date, the one ended latest first (ENR-16): each with the track's code and name, the start date, the status, for an ended one the end date and the outcome, the name, email and phone of every coordinator of the track who is active and holds the coordinator role, and the same of every mentor of the enrollment or of its cohort (COH-9) who is active and holds the mentor role, each once, whether the enrollment is active or ended. A caller without an enrollment gets an empty answer, not an error.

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

#### ENR-5.5 A student sees their ended enrollments with their mentors

- GIVEN a student with an enrollment ended as `GRADUATED`, in a cohort with a mentor and with a mentor of its own, an enrollment ended later as `WITHDRAWN`, and an active enrollment on another track
- WHEN the student reads their own enrollments
- THEN the answer is the active enrollment, then the one ended later, then the first
- AND each ended enrollment has its end date and its outcome, and the first has the contacts of both its mentors

### ENR-6 The history of an enrollment

The system SHALL record an enrollment, its end and its return in the history of its track (TRK-7) and in the history of the student (USR-10), the assignment and removal of a mentor of an enrollment in those and in the history of the mentor, and the naming and removal of a mentor of a track in the history of the track and of the mentor, as the catalog of audited actions says (AUD-7).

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

- GIVEN an enrollment ended by a coordinator of its track and later returned by an administrator, after which the track's code and name were changed
- WHEN an administrator reads the history of the track and of the student
- THEN the track's history has an entry of the end, with the coordinator as the actor, the student, the end date and the outcome, and an entry of the return, with the administrator as the actor and the student
- AND the student's history has the two entries, each with its actor and the track with the code and the name it had then, the end also with the end date and the outcome
- AND when a mentor of the enrollment had been removed from the track before the return, the histories of the track, of the student and of that mentor each have an entry of the mentor's removal from the enrollment, with the administrator as the actor

### ENR-7 Enrollments and mentors on the track page

The client SHALL show on the track page (TRK-10), to a user with `ENROLLMENTS_READ`, the enrollments of the track as a paged list (PLT-9) with the student's name and email, the start date, for an ended one the end date and the outcome, the cohort, the mentors with the mark of those who lead it through the cohort, and the marks (ENR-4), those of the student only on an active enrollment, narrowed to a cohort chosen among the cohorts of the track (COH-8), and SHALL say when the track has no enrollment yet and when the chosen cohort has none. To a user who may enroll on the track (ENR-1) it SHALL offer "Enroll student" on an active track, in a dialog that offers the candidates with their search and their marks (ENR-3), a start date, today unless changed, and a cohort of the track, none unless chosen, on each active enrollment of an active track its end, in a dialog that asks for the end date, today unless changed, and the outcome, and says that the student loses access unless they hold another role (ENR-18), on each ended enrollment of an active track its return, after a confirmation, and on each active enrollment whose student is active and holds the student role the assignment of a mentor, in a dialog that offers the candidates with their search and the number of students and of cohorts each leads on the track (ENR-10), and the removal of a mentor of an active enrollment, not of one who leads it only through the cohort, after a confirmation that says when the mentor still leads it through the cohort. It SHALL say when the track has no mentor yet. It SHALL show with each mentor of the track the number of students they lead on it (ENR-15) and, to a user with `ENROLLMENTS_READ`, offer on request all the enrollments of the track that mentor leads or led (ENR-15), not a page of them, with the student's name and email, the start date, for an ended one the end date and the outcome, the marks, those of the student only on an active enrollment, and the mark of those the mentor leads only through a cohort, and SHALL say when the mentor leads no student. To a user who may name the mentors of the track (ENR-1) it SHALL offer, only on an active track, both the naming of a mentor in a dialog that offers the candidates with their search (ENR-14) and the removal of a mentor of the track after a confirmation.

#### ENR-7.1 A refused enrollment or mentor assignment is explained and the list reloaded

- GIVEN the server refuses an enrollment, its end or its return, the assignment of a mentor, the naming or removal of a mentor of the track, or the candidates for any of them, with 409 `track-archived`, `student-not-eligible`, `student-already-enrolled`, `cohort-not-eligible`, `enrollment-not-active`, `mentor-not-eligible`, `mentor-leads-enrollments` or `mentor-leads-cohorts`
- WHEN the client receives it
- THEN a message explains the refusal
- AND the track and its enrollments are shown as they are now

### ENR-8 My enrollment

The client SHALL offer the My enrollment link only to a user who has an enrollment. The page SHALL show the user's enrollments, the active one first (ENR-5): each with the track, the start date, for an ended one the end date and the outcome, and the coordinators and the mentors to contact with their emails and phones, and SHALL say when the user is not enrolled yet, when the track has no coordinator to contact, and when the enrollment has no mentor to contact.

### ENR-9 Mentors of an enrollment

The system SHALL let a caller who may (ENR-1) assign as a mentor of an active enrollment, directly, an active user who holds the mentor role and is a mentor of the enrollment's track (ENR-13), and remove any mentor of it. An enrollment may have any number of mentors, and a user may lead any number of enrollments, on any track they are a mentor of. Any eligible user is assigned, the student of the enrollment, the caller and a mentor of the enrollment's cohort included. A mentor is assigned only while the student is active and holds the student role: for any other student, on an active enrollment, assigning a user who is not a mentor of the enrollment and listing the candidates (ENR-10) are 409 `student-not-eligible`, while the mentors already assigned stay and may be removed. When a mentor is later disabled or loses the mentor role, the assignment stays and grants nothing. Assigning a mentor already assigned, even one no longer eligible, or removing a user who is not a mentor of the enrollment or an id no user has, changes and records nothing. Parallel requests never end in a server error. A mentor of the enrollment's cohort leads it too (COH-9) without being a mentor of the enrollment: assigning them is a change, and removing them from the enrollment changes nothing. The mentors of an ended enrollment are not changed: every assignment and removal, even one that would change nothing, and listing the candidates (ENR-10) are 409 `enrollment-not-active`, or 409 `track-archived` on an archived track (TRK-5), which comes first. Each change is audited (ENR-6).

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

#### ENR-9.6 The mentors of an ended enrollment are not changed

- GIVEN an ended enrollment with a mentor, and an active mentor of its track with the mentor role
- WHEN an administrator lists the candidates for its mentors, assigns the mentor of the track, assigns its mentor again, removes its mentor, and removes a user who is not its mentor
- THEN each response is 409 `enrollment-not-active`
- AND after the track is archived, each of the same requests is 409 `track-archived`
- AND the enrollment keeps its one mentor and nothing is recorded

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

- GIVEN an enrollment on an active track; a candidate for its mentors who is a mentor of a cohort of the track with one enrollment and of a finished cohort of the track, a mentor of another enrollment of the track in no cohort, and a mentor of an enrollment and of a cohort on another track; and a candidate who leads nothing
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

The system SHALL let a caller who may (ENR-1) name as a mentor of an active track an active user who holds the mentor role, and remove any mentor of it unless they are a mentor of an active enrollment on the track (ENR-9), which is 409 `mentor-leads-enrollments`, or else a mentor of a cohort of the track that has an active enrollment or no enrollment at all, which is 409 `mentor-leads-cohorts`. A mentor whose enrollments and cohorts on the track have all finished (ENR-16, COH-11) may be removed from it, and stays recorded as the mentor of those enrollments and cohorts, who led them (ENR-17), until such a cohort has an active enrollment again (COH-9). A track may have any number of mentors, and a user may be a mentor of any number of tracks, a coordinator or a student of the track included. When a mentor is later disabled or loses the mentor role, they stay a mentor of the track, marked (TRK-4), and are not assigned to its enrollments (ENR-9) or its cohorts (COH-9). Naming a mentor already named, even one no longer eligible, or removing a user who is not a mentor of the track or an id no user has, changes and records nothing. On an archived track, every naming and removal, even one that would change nothing, and listing the candidates SHALL be 409 `track-archived` (TRK-5). The mentors of a track and the mentors of its enrollments and of its cohorts (COH-9) change one after another, so a mentor of an active enrollment, or of a cohort with an active enrollment or with none, is always a mentor of its track. Parallel requests never end in a server error. Each change is audited (ENR-6).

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

#### ENR-13.10 A mentor whose students have all finished leaves the track and stays recorded as their mentor

- GIVEN an active track and a mentor of it whose only student on it has finished (ENR-16), and who is a mentor of no cohort
- WHEN an administrator removes the mentor from the track
- THEN the removal succeeds and is recorded (ENR-6), and the user is no longer a mentor of the track
- AND the finished student's enrollment still lists the user as its mentor, also when the enrollments of the track are narrowed to the user (ENR-15)

#### ENR-13.11 A mentor of a finished cohort leaves the track and stays recorded as its mentor

- GIVEN an active track with a cohort whose enrollments have all ended (COH-11), and a mentor of the track who is a mentor of that cohort and leads nothing else on the track
- WHEN an administrator removes the mentor from the track
- THEN the removal succeeds and is recorded (ENR-6), and the user is no longer a mentor of the track
- AND the cohorts of the track list the user as a mentor of the cohort, and the enrollments of the track narrowed to the user are the cohort's ended enrollments, led through the cohort (ENR-15)

### ENR-14 The candidates for the mentors of a track

The system SHALL let a caller who may name the mentors of a track (ENR-1) list the candidates for them without `USERS_READ`: the active users with the mentor role who are not its mentors, each with their name and email, ordered by name, a page at a time (PLT-3), and narrowed by a search for a part of the name or the email.

#### ENR-14.1 The candidates are the eligible mentors not yet named

- GIVEN an active track with a mentor, a coordinator of the track without `USERS_READ`, another active user with the mentor role, a disabled user with the mentor role, and an active user without it
- WHEN the coordinator lists the candidates for the mentors of the track
- THEN only the other active user with the mentor role is listed

### ENR-15 Students of the mentors of a track

The system SHALL return with each mentor of a track (TRK-4), marked or not, the number of active enrollments on the track that the user leads, as a mentor of the enrollment or of its cohort (COH-9), each counted once, whatever the marks of their students, and SHALL narrow the enrollments of a track (ENR-4), for a caller with `ENROLLMENTS_READ`, to those a given user leads in the same way or, ended, led (ENR-16), each still with all its mentors. A user who leads no enrollment on the track narrows it to an empty answer, not an error.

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

#### ENR-15.5 The ended enrollments of a mentor are listed but not counted

- GIVEN a track with a mentor of two enrollments, the first since ended, and of a cohort with one ended enrollment
- WHEN a coordinator views the track, and lists its enrollments narrowed to the mentor
- THEN the mentor has 1 student
- AND the list is the three enrollments, the ended ones with their end date and outcome

### ENR-16 Ending an enrollment

The system SHALL let a caller who may (ENR-1) end an active enrollment with an end date and an outcome the caller gives: the end date not after the center's current date and not before the start date, or, for an enrollment whose start date is still ahead, not before the current date; and the outcome `GRADUATED`, `EXPELLED` or `WITHDRAWN`. A missing or invalid one is 400 `validation-failed`. The enrollment is `ENDED` from the moment it is recorded, and keeps the end date, the outcome, who ended it and when, its cohort and its mentors. Ending an ended enrollment is 409 `enrollment-not-active`, or 409 `track-archived` on an archived track (TRK-5), which comes first. A user leads an enrollment, as a mentor of it or of its cohort (ENR-9, COH-9), only while it is active; the mentors of an ended enrollment and of its cohort are those who led it. So an ended enrollment is not among a mentor's students (ENR-11), is not counted among the students a mentor leads (ENR-10, ENR-15), is counted apart among the students of its cohort (COH-5), is not a candidate for a cohort (COH-6), and its mentors and its cohort are not changed (ENR-9, COH-3). The end closes the student's access (ENR-18), and the student may be enrolled again (ENR-2). An end, a return (ENR-17) and the changes of the enrollment's mentors and cohort take effect one after another, and parallel requests never end in a server error. The end is audited (ENR-6).

#### ENR-16.1 A coordinator ends an enrollment on their track

- GIVEN an enrollment in a cohort, with a mentor, on an active track, and a coordinator of the track
- WHEN the coordinator ends it with the current date as the end date and the outcome `GRADUATED`
- THEN the response is the enrollment with the status `ENDED`, the end date and the outcome
- AND the enrollments of the track list it so, with its cohort and its mentor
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
- AND the ended enrollment has the mentor only when the assignment succeeded, with one entry of it in each history

### ENR-17 Returning an ended enrollment

The system SHALL let a caller who may (ENR-1) return an ended enrollment on an active track to `ACTIVE`, whatever the student's status or roles: its end date and outcome are cleared, and it keeps its cohort and those of its mentors who are still mentors of the track (ENR-13); the others are removed from it, each removal audited as a removal of a mentor of the enrollment (ENR-6) with the person who returned it as the actor. A finished cohort it returns into loses its mentors who are no longer mentors of the track, as COH-9 says, each removal audited as COH-7 says, with the person who returned it as the actor. Returning the enrollment of a student who has another active enrollment is 409 `student-already-enrolled`, and returning one on an archived track 409 `track-archived` (TRK-5). The return gives the student's access back (ENR-18). Returning an active enrollment changes and records nothing. A return, an enrollment of the same student (ENR-2), a removal of a mentor from the track (ENR-13) and the archiving of the track (TRK-5) take effect one after another, so a student never has two active enrollments, an active enrollment never has a mentor from outside its track, a cohort with an active enrollment never has one either, and an archived track never has an active enrollment; parallel requests never end in a server error. The return is audited (ENR-6).

#### ENR-17.1 A coordinator returns an ended enrollment

- GIVEN an ended enrollment in a cohort with a mentor, on an active track, with two mentors of its own, the second since removed from the track, and a coordinator of the track
- WHEN the coordinator returns it
- THEN the response is the enrollment with the status `ACTIVE`, without an end date or an outcome, in its cohort
- AND the enrollments of the track list it with the first mentor and the mentor of the cohort only, and the second mentor's removal from it is recorded (ENR-6.4)
- AND the first mentor reads the enrollment among their students (ENR-11)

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

#### ENR-17.5 A return at the moment of a removal from the track never leaves an active enrollment with a mentor from outside the track

- GIVEN an ended enrollment with a mentor who is a mentor of the track and leads no active enrollment or cohort on it
- WHEN one administrator returns the enrollment while another removes the mentor from the track, at the same moment
- THEN neither response is 500
- AND the enrollment is active, and the user is either a mentor of the track and of the enrollment, or of neither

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

The system SHALL, when an enrollment ends (ENR-16, COH-11), remove the student role from its student, and disable a student who is then active and holds no role the running version knows (decision 0004), with the reason that matches the outcome: `GRADUATED` for `GRADUATED`, `EXPELLED` for `EXPELLED`, `LEFT_PROGRAM` for `WITHDRAWN`. A former student is a user with an ended enrollment and no active one, who holds no role the running version knows other than the student role, and is active or disabled with one of these three reasons. Returning an enrollment (ENR-17) or enrolling a former student (ENR-2) gives the student role back to a student who lacks it and enables one disabled with one of these reasons, clearing the reason and the comment; a student disabled with another reason stays disabled until an administrator enables them (USR-5). These changes are made with the end, the return or the enrollment, by whoever makes it, without `USERS_MANAGE` (PERM-1), and are audited with that person as the actor (AUD-7). The ends, returns and enrollments of one student take effect one after another, so a student with an active enrollment is never left disabled by the end of another, and parallel requests never end in a server error. Only the role and the status change; the student's data is kept.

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

## Known limitations

- Apart from its cohort (COH-3), its end and its return, an enrollment cannot be changed or cancelled: a mistaken one, a wrong start date included, is ended and stays in the histories. The end date and the outcome of an ended enrollment are changed only by returning it and ending it again; between the two the student has access again, and their history has the entries of both changes of access (ENR-18).
- A caller with `ENROLLMENTS_READ`, a coordinator of any track included, sees the end date and the outcome of every ended enrollment, whether the student graduated, was expelled or withdrew, and a caller with `TRACKS_READ` sees them in the track's history (TRK-7).
- The mentors of the cohort of an ended enrollment are the cohort's mentors now: one assigned to the cohort after the end shows as having led the enrollment, and one removed from the cohort since does not.
- Adding, enrolling or returning one student into a finished cohort removes from it its mentors who are no longer mentors of the track (COH-9), and with them the record that they led its other ended enrollments; the histories keep it.
- A user enrolled, or assigned or named as a mentor, at the moment an administrator disables them or removes their student or mentor role may keep an enrollment or an assignment that is already marked (ENR-4, TRK-4). Likewise, a mentor assigned at the moment the student is disabled or loses the student role may stay assigned.
- A coordinator removed from the track, or losing the role, at the moment they enroll a student, name or remove a mentor of the track, or assign or remove a mentor of an enrollment may still do it; the entry names that coordinator as the actor.
- Without `USERS_READ`, a caller with `ENROLLMENTS_READ` sees the names and emails of enrolled students, a caller who may enroll on a track those of every candidate, a caller with `TRACKS_READ` the students enrolled on a track and their mentors in its history (TRK-7), a student the names, emails and phones of the coordinators of their track and of their mentors, a caller with `ENROLLMENTS_READ` also the names and emails of the mentors of every enrollment and of every cohort, a caller who may assign or name mentors those of every candidate mentor, and a mentor the names and emails of the students they lead, their tracks and their cohorts.
- A student who holds another role when their enrollment ends stays active and still reads their own enrollments (ENR-5). Like a mentor or a coordinator who was a student before, they are enrolled again only once an administrator gives them the student role (USR-6).
- An administrator who changes a student's roles or status at the moment their enrollment ends, returns or starts may see the change overwritten by the access lifecycle, or the other way round; each change is audited.

## Out of scope

- Changing an enrollment other than its cohort and its end, cancelling it, and moving a student to another track.
- An end scheduled for a later date. Ending all the active enrollments of a cohort at once is described by cohorts (COH-11).
- The result of the job interview after the end.
- A page of one enrollment and a history of its own.
- The enrollments of a user shown on the user page; the user's history shows when they were enrolled (USR-10).
- Search, sorting, and filters other than by mentor and by cohort in the enrollments of a track, a filter by status included.
