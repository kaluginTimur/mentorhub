import { HistoryEntry } from '../../core/api/models/history-entry';
import { ProfileField } from '../../core/api/models/profile-field';
import { OUTCOME_LABELS } from '../../shared/enrollment-outcome/outcome-labels';
import { formatCalendarDate } from '../../shared/date/date-format';
import { trackLabel } from '../../shared/track-label/track-label';
import { REASON_LABELS, ROLE_LABELS } from './labels';

const FIELD_LABELS: Record<ProfileField, string> = {
  firstName: 'first name',
  lastName: 'last name',
  phone: 'phone',
};

const value = (v: string | null): string => (v ? v : '(empty)');

const mentorsSuffix = (entry: { mentors?: { name: string }[] | null }): string =>
  entry.mentors && entry.mentors.length > 0
    ? `; mentors: ${entry.mentors.map((m) => m.name).join(', ')}`
    : '';

const trackName = (entry: HistoryEntry): string =>
  entry.track ? trackLabel(entry.track) : 'a track';

export function describeEntry(entry: HistoryEntry): string {
  switch (entry.action) {
    case 'USER_DISABLED': {
      const reason = entry.reason ? REASON_LABELS[entry.reason] : 'No reason';
      return entry.comment ? `Disabled: ${reason} — ${entry.comment}` : `Disabled: ${reason}`;
    }
    case 'USER_ENABLED':
      return 'Enabled';
    case 'USER_ROLES_CHANGED': {
      const parts: string[] = [];
      const added = (entry.rolesAdded ?? []).map((r) => ROLE_LABELS[r]);
      const removed = (entry.rolesRemoved ?? []).map((r) => ROLE_LABELS[r]);
      if (added.length > 0) {
        parts.push(`added ${added.join(', ')}`);
      }
      if (removed.length > 0) {
        parts.push(`removed ${removed.join(', ')}`);
      }
      return parts.length > 0 ? `Roles changed: ${parts.join('; ')}` : 'Roles changed';
    }
    case 'USER_PROFILE_UPDATED': {
      const changes = (entry.changes ?? []).map(
        (c) => `${FIELD_LABELS[c.field]} ${value(c.oldValue)} → ${value(c.newValue)}`,
      );
      return changes.length > 0 ? `Profile updated: ${changes.join(', ')}` : 'Profile updated';
    }
    case 'USER_BOOTSTRAPPED_ADMIN': {
      const b = entry.bootstrap;
      const extras = [
        b?.userCreated ? 'created the user' : '',
        b?.identityLinked ? 'linked the sign-in identity' : '',
        b?.enabled ? 'enabled the user' : '',
      ].filter(Boolean);
      const base =
        b?.adminAdded === false ? 'Bootstrap' : 'Granted administrator access by bootstrap';
      return extras.length > 0 ? `${base} (${extras.join(', ')})` : base;
    }
    case 'USER_INVITATION_ACCEPTED': {
      const inviter = entry.invitation?.invitedBy?.name;
      const base = entry.invitation?.enabled ? 'Reactivated by invitation' : 'Joined by invitation';
      const parts = [inviter ? `${base} from ${inviter}` : base];
      const added = (entry.rolesAdded ?? []).map((r) => ROLE_LABELS[r]);
      const removed = (entry.rolesRemoved ?? []).map((r) => ROLE_LABELS[r]);
      if (added.length > 0) {
        parts.push(`roles added: ${added.join(', ')}`);
      }
      if (removed.length > 0) {
        parts.push(`roles removed: ${removed.join(', ')}`);
      }
      return parts.join('; ');
    }
    case 'USER_CREATED': {
      const added = (entry.rolesAdded ?? []).map((r) => ROLE_LABELS[r]);
      return added.length > 0
        ? `Created by enrollment; roles added: ${added.join(', ')}`
        : 'Created by enrollment';
    }
    case 'USER_TRACK_COORDINATOR_ADDED':
      return `Named a coordinator of ${trackName(entry)}`;
    case 'USER_TRACK_COORDINATOR_REMOVED':
      return `Removed as a coordinator of ${trackName(entry)}`;
    case 'USER_TRACK_MENTOR_ADDED':
      return `Named a mentor of ${trackName(entry)}`;
    case 'USER_TRACK_MENTOR_REMOVED':
      return `Removed as a mentor of ${trackName(entry)}`;
    case 'USER_ENROLLED':
      return `Enrolled on ${trackName(entry)}${entry.startDate ? ` from ${formatCalendarDate(entry.startDate)}` : ''}${entry.cohort ? `, into the cohort ${entry.cohort.name}` : ''}`;
    case 'USER_ENROLLMENT_ENDED':
      return `Ended the enrollment on ${trackName(entry)}${entry.endDate ? ` on ${formatCalendarDate(entry.endDate)}` : ''}${entry.outcome ? `: ${OUTCOME_LABELS[entry.outcome]}` : ''}${mentorsSuffix(entry)}`;
    case 'USER_ENROLLMENT_RETURNED':
      return `Enrollment on ${trackName(entry)} returned to active`;
    case 'USER_MENTOR_ASSIGNED':
      return `${entry.mentor?.name ?? 'A mentor'} assigned directly as a mentor on ${trackName(entry)}`;
    case 'USER_MENTOR_REMOVED':
      return `${entry.mentor?.name ?? 'A mentor'} removed directly as a mentor on ${trackName(entry)}`;
    case 'USER_STUDENT_ASSIGNED':
      return `Assigned directly as a mentor of ${entry.user?.name ?? 'a student'} on ${trackName(entry)}`;
    case 'USER_STUDENT_REMOVED':
      return `Removed directly as a mentor of ${entry.user?.name ?? 'a student'} on ${trackName(entry)}`;
    case 'USER_COHORT_MENTOR_ASSIGNED':
      return `Assigned as a mentor of the cohort ${entry.cohort?.name ?? ''} on ${trackName(entry)}`;
    case 'USER_COHORT_MENTOR_REMOVED':
      return `Removed as a mentor of the cohort ${entry.cohort?.name ?? ''} on ${trackName(entry)}`;
    case 'USER_COHORT_CHANGED': {
      const { from, to } = entry.cohortChange ?? { from: null, to: null };
      if (from && to) {
        return `Moved from the cohort ${from.name} to the cohort ${to.name} on ${trackName(entry)}`;
      }
      if (to) {
        return `Put into the cohort ${to.name} on ${trackName(entry)}`;
      }
      return from
        ? `Taken out of the cohort ${from.name} on ${trackName(entry)}`
        : `Cohort changed on ${trackName(entry)}`;
    }
    case 'USER_STUDENT_ENROLLMENT_ENDED':
      return `The enrollment of ${entry.user?.name ?? 'a student'} on ${trackName(entry)}${entry.cohort ? `, in the cohort ${entry.cohort.name},` : ''} ended${entry.endDate ? ` on ${formatCalendarDate(entry.endDate)}` : ''}${entry.outcome ? `: ${OUTCOME_LABELS[entry.outcome]}` : ''}`;
    case 'USER_EMAIL_CHANGED': {
      const change = entry.emailChange;
      return change ? `Email changed: ${change.from} → ${change.to}` : 'Email changed';
    }
    default: {
      const unreachable: never = entry.action;
      return unreachable;
    }
  }
}
