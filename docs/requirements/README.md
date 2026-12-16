# Requirements

Living requirements: what the system does, one file per capability. The format is in the **Requirements** section of `docs/development/docs.md`.

The prefix of a capability is the stable key of its ids. The order below is logical: foundations first, then the features built on them.

| Capability | Prefix | Summary |
|---|---|---|
| [Identity](identity.md) | IDN | Who may enter: validated tokens, linked identities, active users, the administrator bootstrap, the current user |
| [Authorization](authorization.md) | PERM | Roles and their permissions, and how a refused action responds |
| [Platform](platform.md) | PLT | What every API and client relies on: error responses, paging, client configuration |
| [Audit](audit.md) | AUD | What is recorded, how the record is protected, how it is read, and the catalog of actions |
| [User administration](user-administration.md) | USR | Viewing and changing users, their profiles and roles |
| [Invitations](invitations.md) | INV | Inviting a person, invitation links, accepting an invitation |
| [Invitation emails](invitation-emails.md) | IEM | Sending invitations by email and tracking their delivery |
| [Tracks](tracks.md) | TRK | The tracks of the center, archiving them, their coordinators and their history |
| [Enrollments](enrollments.md) | ENR | Enrolling a student on a track, ending an enrollment and returning it, the students of a track, a student's own enrollment, the mentors of a track and of an enrollment and the students of each, a mentor's students, and a student's access following their study |
| [Cohorts](cohorts.md) | COH | The intakes of a track, creating them with their enrollments, adding and taking out enrollments, ending them, deleting an empty one, and their history |
| [Development mode](development-mode.md) | DEV | What a local development run does: personas, the sample center data restored on every start, simulated failures |
