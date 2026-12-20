# Audit

## Purpose

The record of who changed what in MentorHub, and when. Every audited change leaves one entry, written together with the change, that nobody can alter afterwards. Entries are read only through the history of one subject (a user, a track), under that subject's own access rules. This capability owns the rules of the record and the catalog of every audited action (AUD-7); the capability that owns an action states that it is audited and cites the catalog. How a history is shown belongs to the capability that owns the subject (for users, user administration; for tracks, tracks).

## Requirements

### AUD-1 A change and its entry are stored together

The system SHALL store the entry of an audited change together with the change: either both are stored, or neither is (decision 0005).

#### AUD-1.1 A change that fails leaves no entry

- GIVEN an audited change whose processing fails after the entry was prepared
- WHEN the failure happens
- THEN the change is not stored
- AND the entry is not stored

#### AUD-1.2 An entry cannot be written outside a change

- GIVEN no change is being stored
- WHEN a module tries to write an audit entry
- THEN the attempt is refused
- AND no entry is stored

### AUD-2 What an entry holds

The system SHALL record, in each entry, the time, the actor (none for a change made by the system), the action, the subject and the details (decision 0005).

#### AUD-2.1 An entry has the actor, the action, the subject and the details

- GIVEN an administrator changes a user's roles
- WHEN the entry of the change is read
- THEN it has the time, the administrator as the actor, the action, the user as the subject and the details, as AUD-7 says for that action

### AUD-3 Entries cannot be changed or deleted

The system SHALL keep the audit log append-only: a stored entry SHALL NOT be updated or deleted, by the application or by any statement against the log (decision 0005).

#### AUD-3.1 An entry cannot be updated or deleted

- GIVEN a stored entry
- WHEN anything tries to update it or to delete it
- THEN the attempt is rejected
- AND the entry is still stored, unchanged

### AUD-4 Only stored changes are audited

The system SHALL write an entry only for a change that was made: a refused request, a change that alters nothing and a read SHALL write none.

#### AUD-4.1 A refused change writes no entry

- GIVEN an audited operation that the system refuses (for example, an administrator disabling themselves)
- WHEN the administrator calls it
- THEN the response is the refusal
- AND no entry is written

#### AUD-4.2 A change that alters nothing writes no entry

- GIVEN a user who already has exactly the requested roles
- WHEN an administrator sets those roles
- THEN no entry is written

#### AUD-4.3 A read writes no entry

- GIVEN a pending invitation
- WHEN an administrator reads its link
- THEN no entry is written

### AUD-5 Details never copy secrets or protected content

The system SHALL NOT copy into an entry a secret or content that has its own visibility rules; the entry names the subject instead. The token of an invitation, and so its link, SHALL NOT appear in any entry (decision 0005).

#### AUD-5.1 The invitation token is not in any entry

- GIVEN an invitation that was created, given a new link, and had an email requested
- WHEN the entries about it are read
- THEN none contains the token or the link of the invitation

### AUD-6 Entries are read only through the history of a subject

The system SHALL offer no operation that reads the entries of several subjects at once. A history SHALL hold only the entries about its subject, newest first, under the access rules of that subject (decision 0005). It SHALL leave out, instead of failing, an entry it cannot interpret.

#### AUD-6.1 There is no global audit view

- GIVEN the API contract
- WHEN its operations are listed
- THEN none returns audit entries across subjects

#### AUD-6.2 A history holds only entries about its subject

- GIVEN entries about two different users
- WHEN the history of the first user is read
- THEN it holds only the entries about the first user

#### AUD-6.3 A history is newest first

- GIVEN a user with several entries made at different times
- WHEN their history is read
- THEN the entries come newest first

#### AUD-6.4 An action the version does not know is left out

- GIVEN an entry about a user with an action that the application does not know
- WHEN the history of the user is read
- THEN the entry is not in the history and the read does not fail

#### AUD-6.5 An entry whose details cannot be read is left out

- GIVEN an entry of a known action whose details cannot be read
- WHEN the history of its subject is read
- THEN the entry is not in the history and the read does not fail

### AUD-7 The catalog of audited actions

The system SHALL write exactly the entries of the catalog below, at the moment, for the actor and with the details named. A new audited action SHALL be added to this catalog, and to the contract of any view that shows it, in the same change. The roles in an entry are the roles the running version knows. Creating and restoring the development users at startup (DEV-1) and the outcome of sending an invitation email are not audited.

| Action | Subject | Written when | Actor | Details |
|---|---|---|---|---|
| `USER_DISABLED` | user | An administrator disables an active user, or the end of an enrollment disables its student (ENR-18) | the administrator, or the person who ended the enrollment | the reason, and the comment when there is one |
| `USER_ENABLED` | user | An administrator enables a disabled user, or a return or an enrollment enables a former student (ENR-18) | the administrator, or the person who returned or enrolled | the reason and the comment the user had been disabled with |
| `USER_ROLES_CHANGED` | user | An administrator sets roles that differ from the user's current roles, or the end, the return or the start of an enrollment removes or adds the student role (ENR-18) | the administrator, or the person who ended, returned or enrolled | the roles added and the roles removed |
| `USER_PROFILE_UPDATED` | user | An administrator saves another user's profile, a user saves their own, or a correction of a student who has not signed in (ENR-20) changes a name, and at least one value changes | the person who saved or corrected | each changed field (first name, last name, phone) with its old and new value |
| `USER_EMAIL_CHANGED` | user | A correction of a student who has not signed in changes their email, capital letters included (ENR-20) | the person who corrected | the old and the new email |
| `USER_BOOTSTRAPPED_ADMIN` | user | The administrator bootstrap changes anything | none (the system) | whether it created the user, linked the sign-in identity, enabled the user and added the administrator role |
| `USER_INVITATION_ACCEPTED` | user | A person accepts an invitation | the accepting user | the invitation, the person who created it, whether the user was created, the identity linked and the user enabled, and the roles added and removed |
| `USER_CREATED` | user | A new student is enrolled (ENR-19) | the person who enrolled | the profile (first name, last name, email) and the roles |
| `INVITATION_CREATED` | invitation | An administrator creates an invitation, a new student is enrolled (ENR-19), a new link for a student who has not signed in creates one (INV-22), or a correction of their email does (ENR-20) | the person who created it | the email and the roles |
| `INVITATION_LINK_REISSUED` | invitation | An administrator gives an open invitation a new link, or a caller gives one to a student who has not signed in (INV-22) | the person who gave it | the new expiry time |
| `INVITATION_EXTENDED` | invitation | Enrolling a new student, or correcting the email of a student who has not signed in, uses an open invitation for their email (ENR-19, ENR-20) | the person who enrolled or corrected | the new expiry time |
| `INVITATION_REVOKED` | invitation | An administrator revokes an open invitation, the end of an enrollment or the disabling of a user who has not signed in revokes it (INV-23), or a correction of their email does (ENR-20) | the administrator, or the person who ended the enrollment, disabled the user or corrected the email | none |
| `INVITATION_EMAIL_REQUESTED` | invitation | An invitation email is requested: with a new invitation, a new student or a corrected email included, with a new link, or by sending again | the person who asked | the reason: created, link reissued or resent |
| `TRACK_CREATED` | track | An administrator creates a track | the administrator | the code and the name |
| `TRACK_UPDATED` | track | An administrator saves a track and at least one value changes | the administrator | each changed field (code, name) with its old and new value |
| `TRACK_ARCHIVED` | track | An administrator archives an active track | the administrator | none |
| `TRACK_RESTORED` | track | An administrator restores an archived track | the administrator | none |
| `TRACK_COORDINATOR_ADDED` | track | An administrator names a user who is not yet a coordinator of the track | the administrator | the user |
| `TRACK_COORDINATOR_REMOVED` | track | An administrator removes a coordinator of the track | the administrator | the user |
| `USER_TRACK_COORDINATOR_ADDED` | user | Written with `TRACK_COORDINATOR_ADDED`, about the named user | the administrator | the track, with its code and name at that moment |
| `USER_TRACK_COORDINATOR_REMOVED` | user | Written with `TRACK_COORDINATOR_REMOVED`, about the removed user | the administrator | the track, with its code and name at that moment |
| `TRACK_MENTOR_ADDED` | track | A coordinator of the track or an administrator names a user who is not yet a mentor of the track | the person who named | the user |
| `TRACK_MENTOR_REMOVED` | track | A coordinator of the track or an administrator removes a mentor of the track | the person who removed | the user |
| `USER_TRACK_MENTOR_ADDED` | user | Written with `TRACK_MENTOR_ADDED`, about the named user | the person who named | the track, with its code and name at that moment |
| `USER_TRACK_MENTOR_REMOVED` | user | Written with `TRACK_MENTOR_REMOVED`, about the removed user | the person who removed | the track, with its code and name at that moment |
| `TRACK_STUDENT_ENROLLED` | track | A coordinator of the track or an administrator enrolls a student on it | the person who enrolled | the student and the start date, and the cohort with its name when enrolled into one |
| `USER_ENROLLED` | user | Written with `TRACK_STUDENT_ENROLLED`, about the enrolled student | the person who enrolled | the track, with its code and name at that moment, and the start date, and the cohort with its name when enrolled into one |
| `TRACK_STUDENT_SIGNED_IN` | track | Written with `USER_INVITATION_ACCEPTED` when the acceptance links the first sign-in identity of a user who has an active enrollment on the track (ENR-6) | the accepting user | the student |
| `TRACK_ENROLLMENT_ENDED` | track | A coordinator of the track or an administrator ends an enrollment on it (ENR-16) | the person who ended it | the student, the end date, the outcome, and the mentors of the enrollment and of its cohort at that moment, marked ones included |
| `USER_ENROLLMENT_ENDED` | user | Written with `TRACK_ENROLLMENT_ENDED`, about the student | the person who ended it | the track, with its code and name at that moment, the end date, the outcome, and the same mentors |
| `TRACK_ENROLLMENT_RETURNED` | track | A coordinator of the track or an administrator returns an ended enrollment on it to active (ENR-17) | the person who returned it | the student |
| `USER_ENROLLMENT_RETURNED` | user | Written with `TRACK_ENROLLMENT_RETURNED`, about the student | the person who returned it | the track, with its code and name at that moment |
| `TRACK_ENROLLMENT_MENTOR_ASSIGNED` | track | A coordinator of the track or an administrator assigns a user who is not yet a mentor of an enrollment on it, directly (ENR-9) | the person who assigned | the student and the mentor |
| `TRACK_ENROLLMENT_MENTOR_REMOVED` | track | A coordinator of the track or an administrator removes a mentor of an enrollment on it, assigned directly (ENR-9) | the person who removed | the student and the mentor |
| `USER_MENTOR_ASSIGNED` | user | Written with `TRACK_ENROLLMENT_MENTOR_ASSIGNED`, about the student | the person who assigned | the mentor, and the track with its code and name at that moment |
| `USER_MENTOR_REMOVED` | user | Written with `TRACK_ENROLLMENT_MENTOR_REMOVED`, about the student | the person who removed | the mentor, and the track with its code and name at that moment |
| `USER_STUDENT_ASSIGNED` | user | Written with `TRACK_ENROLLMENT_MENTOR_ASSIGNED`, about the mentor | the person who assigned | the student, and the track with its code and name at that moment |
| `USER_STUDENT_ENROLLMENT_ENDED` | user | Written with `TRACK_ENROLLMENT_ENDED`, about each mentor it names | the person who ended it | the student, the track with its code and name and the enrollment's cohort with its name, if any, at that moment, the end date and the outcome |
| `USER_STUDENT_REMOVED` | user | Written with `TRACK_ENROLLMENT_MENTOR_REMOVED`, about the mentor | the person who removed | the student, and the track with its code and name at that moment |
| `TRACK_COHORT_CREATED` | track | A coordinator of the track or an administrator creates a cohort on it | the person who created | the cohort's name and start date |
| `TRACK_COHORT_DELETED` | track | A coordinator of the track or an administrator deletes a cohort of it | the person who deleted | the cohort's name and start date |
| `TRACK_ENROLLMENT_COHORT_CHANGED` | track | An enrollment on the track is put into a cohort, moved to another or taken out: by creating a cohort, adding to one or taking out of one, not by enrolling | the person who changed it | the student, and the cohort left and the cohort joined, each with its name at that moment, or none |
| `USER_COHORT_CHANGED` | user | Written with `TRACK_ENROLLMENT_COHORT_CHANGED`, about the student | the person who changed it | the track with its code and name at that moment, and the cohort left and the cohort joined, each with its name at that moment, or none |
| `TRACK_COHORT_MENTOR_ASSIGNED` | track | A coordinator of the track or an administrator assigns a user who is not yet a mentor of that cohort | the person who assigned | the cohort with its name at that moment, and the mentor |
| `TRACK_COHORT_MENTOR_REMOVED` | track | A coordinator of the track or an administrator removes a mentor of a cohort of the track, deletes a cohort that has mentors, or makes a cohort finish (COH-9), once for each | the person who made the change | the cohort with its name at that moment, and the mentor |
| `USER_COHORT_MENTOR_ASSIGNED` | user | Written with `TRACK_COHORT_MENTOR_ASSIGNED`, about the mentor | the person who assigned | the cohort with its name, and the track with its code and name, at that moment |
| `USER_COHORT_MENTOR_REMOVED` | user | Written with `TRACK_COHORT_MENTOR_REMOVED`, about the mentor | the person who made the change | the cohort with its name, and the track with its code and name, at that moment |

#### AUD-7.1 The administrator bootstrap is audited without an actor

- GIVEN the bootstrap creates the user, links the sign-in identity and adds the administrator role
- WHEN the application admits the first sign-in of the bootstrap address
- THEN one entry is written as AUD-7 says for the bootstrap
- AND it has no actor

#### AUD-7.2 A bootstrap that changes nothing writes no entry

- GIVEN the bootstrap address belongs to an active administrator whose sign-in identity is already linked
- WHEN that administrator signs in
- THEN no entry is written

## Known limitations

- Entries written in one change have the same time and no defined order among themselves.
- A history is paged before entries are left out, so a page can hold fewer items than its size, and the total counts the entries that are left out.
- A history is a single list per subject: there is no filter by action and no search.

## Out of scope

- A global audit screen or any view across subjects, retention, and export. Each needs a decision on who may see which actions.
- A view of the entries about invitations.
- Audit entries for notes, feedback and assignments, which are planned with their features.
