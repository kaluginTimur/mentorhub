# 0008. The center's time zone

## Context

MentorHub keeps calendar dates of the center: the start and the end date of an enrollment, the start date of a cohort. Rules compare them with the center's current date: an end date is not after it, and an enrollment whose start date is still ahead is ended from it (ENR-16). The backend had no notion of a time zone, so "today" was the host's date, while a dialog's "today" is the browser's: around midnight the two differ, and the server refuses the date the dialog proposed. Meetings will later bring instants that users in different places see differently. The application serves one training center (C-1).

## Decision

- **One time zone for the center**, an IANA id in the server's configuration: `mentorhub.center.time-zone`. The application does not start without a valid one; the dev and Compose configurations set `Asia/Yekaterinburg`.
- **The server takes the current date and time only from a `Clock` bean in that zone**, never from `LocalDate.now()`, `Instant.now()` or the like without it. Tests replace the `Clock` with a fixed one where a rule depends on the date.
- **The client gets the zone in `ClientConfig` (`timeZone`)** and computes "today" in it for every default date, not from the browser's date.
- **A calendar date is stored as a `date` and sent as a date** (`format: date`), never as an instant cut to a day.
- **An instant (when something was recorded) is stored in UTC** and shown by the client in the browser's zone. A user's own zone, if one is added, changes only how instants are shown, never the calendar dates.

## Why

- The server stays the only judge of rules about dates, and the client proposes the date the server accepts.
- A date does not depend on where the server runs: moving the deployment or running tests on another machine shifts nothing.
- Cost: one more required setting for every deployment. A coordinator in another zone sees the center's "today", not their own, which is right for a date that is a fact of the center.

## Rejected alternatives

- **The JVM's or the host's zone.** The center's date would depend on the deployment (containers usually run in UTC, tests in the developer's zone) and change silently with it; the client would not know it.
- **Always UTC.** For a center in UTC+05, "today" would begin at 05:00 local time: before that, today's date would be refused as an end date and a start date of today would still be ahead.
- **The client decides the date** (its date sent, or its zone in a header). A rule such as "not after today" would no longer be the server's: any client could pass it by claiming another zone, and one end date would mean different days by who entered it.
- **The zone in the database, changed by an administrator.** Needs a screen, a permission, an audit and a rule for the dates already entered, for a setting changed perhaps never. The setting can move into data later without changing this decision's meaning.
- **A zone per track or cohort.** Only a center working across zones needs it, and MentorHub serves one center (C-1).
