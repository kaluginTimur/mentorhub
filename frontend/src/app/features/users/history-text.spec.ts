import { HistoryEntry } from '../../core/api/models/history-entry';
import { describeEntry } from './history-text';

const base = { id: 'h1', occurredAt: '2026-10-17T10:12:00Z', actor: null };

describe('describeEntry', () => {
  it.each<[Omit<HistoryEntry, 'id' | 'occurredAt' | 'actor'>, string]>([
    [{ action: 'USER_DISABLED', reason: 'GRADUATED' }, 'Disabled: Graduated'],
    [
      { action: 'USER_DISABLED', reason: 'OTHER', comment: 'Moved away' },
      'Disabled: Other — Moved away',
    ],
    [{ action: 'USER_ENABLED' }, 'Enabled'],
    [
      { action: 'USER_ROLES_CHANGED', rolesAdded: ['MENTOR'], rolesRemoved: ['STUDENT'] },
      'Roles changed: added Mentor; removed Student',
    ],
    [
      { action: 'USER_ROLES_CHANGED', rolesAdded: ['ADMIN', 'MENTOR'] },
      'Roles changed: added Administrator, Mentor',
    ],
    [{ action: 'USER_ROLES_CHANGED', rolesRemoved: ['STUDENT'] }, 'Roles changed: removed Student'],
    [
      {
        action: 'USER_PROFILE_UPDATED',
        changes: [
          { field: 'phone', oldValue: '+77011234567', newValue: '+77017654321' },
          { field: 'lastName', oldValue: null, newValue: 'Petrova' },
        ],
      },
      'Profile updated: phone +77011234567 → +77017654321, last name (empty) → Petrova',
    ],
    [
      {
        action: 'USER_EMAIL_CHANGED',
        emailChange: { from: 'nina@example.com', to: 'nina.new@example.com' },
      },
      'Email changed: nina@example.com → nina.new@example.com',
    ],
    [
      {
        action: 'USER_BOOTSTRAPPED_ADMIN',
        bootstrap: { adminAdded: true, enabled: false, identityLinked: false, userCreated: false },
      },
      'Granted administrator access by bootstrap',
    ],
    [
      {
        action: 'USER_BOOTSTRAPPED_ADMIN',
        bootstrap: { adminAdded: true, enabled: true, identityLinked: true, userCreated: true },
      },
      'Granted administrator access by bootstrap (created the user, linked the sign-in identity, enabled the user)',
    ],
    [
      {
        action: 'USER_BOOTSTRAPPED_ADMIN',
        bootstrap: { adminAdded: false, enabled: true, identityLinked: false, userCreated: false },
      },
      'Bootstrap (enabled the user)',
    ],
    [
      {
        action: 'USER_INVITATION_ACCEPTED',
        invitation: {
          invitationId: 'i1',
          invitedBy: { id: 'a1', name: 'Ada Admin' },
          userCreated: true,
          identityLinked: true,
          enabled: false,
        },
        rolesAdded: ['MENTOR', 'STUDENT'],
      },
      'Joined by invitation from Ada Admin; roles added: Mentor, Student',
    ],
    [
      {
        action: 'USER_INVITATION_ACCEPTED',
        invitation: {
          invitationId: 'i1',
          invitedBy: { id: 'a1', name: 'Ada Admin' },
          userCreated: false,
          identityLinked: true,
          enabled: true,
        },
        rolesAdded: ['MENTOR'],
        rolesRemoved: ['ADMIN'],
      },
      'Reactivated by invitation from Ada Admin; roles added: Mentor; roles removed: Administrator',
    ],
    [
      {
        action: 'USER_CREATED',
        profile: { email: 'sam@example.com', firstName: 'Sam', lastName: null },
        rolesAdded: ['STUDENT'],
      },
      'Created by enrollment; roles added: Student',
    ],
    [
      {
        action: 'USER_INVITATION_ACCEPTED',
        invitation: {
          invitationId: 'i1',
          invitedBy: null,
          userCreated: true,
          identityLinked: true,
          enabled: false,
        },
      },
      'Joined by invitation',
    ],
  ])('describes %j', (partial, text) => {
    expect(describeEntry({ ...base, ...partial } satisfies HistoryEntry)).toBe(text);
  });

  // USR-11: the sentence of a coordinator named or removed names the track as "<code> · <name>", as stored.
  it('names the track of a coordinator named or removed', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    const added = describeEntry({ ...base, action: 'USER_TRACK_COORDINATOR_ADDED', track });
    const removed = describeEntry({ ...base, action: 'USER_TRACK_COORDINATOR_REMOVED', track });
    expect(added).toContain('QA · Quality Assurance');
    expect(removed).toContain('QA · Quality Assurance');
    expect(added).not.toBe(removed);
  });

  it('names the track of an enrollment as "<code> · <name>", as stored', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    expect(
      describeEntry({ ...base, action: 'USER_ENROLLED', track, startDate: '2026-09-01' }),
    ).toContain('QA · Quality Assurance');
  });

  // The date reads as in the enrollments list ("29 Jun 2026"), not as stored.
  it('shows the start date of an enrollment as the enrollments list does', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    const text = describeEntry({
      ...base,
      action: 'USER_ENROLLED',
      track,
      startDate: '2026-06-29',
    });
    expect(text).toContain('from 29 Jun 2026');
    expect(text).not.toContain('2026-06-29');
  });

  it('copes with missing optional lists', () => {
    expect(describeEntry({ ...base, action: 'USER_ROLES_CHANGED' })).toBe('Roles changed');
    expect(describeEntry({ ...base, action: 'USER_PROFILE_UPDATED' })).toBe('Profile updated');
  });

  describe('the cohorts', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    const spring = { id: 'c1', name: 'Spring 2026' };
    const autumn = { id: 'c2', name: 'Autumn 2026' };

    it('names the cohort of an enrollment', () => {
      const text = describeEntry({
        ...base,
        action: 'USER_ENROLLED',
        track,
        startDate: '2026-09-01',
        cohort: spring,
      });

      expect(text).toContain('Spring 2026');
      expect(text).toContain('QA · Quality Assurance');
    });

    it.each<[string, typeof spring | null, typeof spring | null, string[]]>([
      ['moved', spring, autumn, ['Spring 2026', 'Autumn 2026']],
      ['put in', null, autumn, ['Autumn 2026']],
      ['taken out', spring, null, ['Spring 2026']],
    ])('names the track and the cohorts when %s', (_name, from, to, names) => {
      const text = describeEntry({
        ...base,
        action: 'USER_COHORT_CHANGED',
        track,
        cohortChange: { from, to },
      });

      expect(text).toContain('QA · Quality Assurance');
      for (const name of names) {
        expect(text).toContain(name);
      }
    });

    it('tells moved, put in and taken out apart', () => {
      const text = (from: typeof spring | null, to: typeof spring | null) =>
        describeEntry({
          ...base,
          action: 'USER_COHORT_CHANGED',
          track,
          cohortChange: { from, to },
        });

      expect(new Set([text(spring, autumn), text(null, autumn), text(spring, null)]).size).toBe(3);
    });
  });

  describe('the mentors', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    const spring = { id: 'c1', name: 'Spring 2026' };

    it('names the cohort and the track of a cohort mentor assigned or removed, told apart', () => {
      const entry = { ...base, track, cohort: spring };
      const assigned = describeEntry({ ...entry, action: 'USER_COHORT_MENTOR_ASSIGNED' });
      const removed = describeEntry({ ...entry, action: 'USER_COHORT_MENTOR_REMOVED' });

      for (const text of [assigned, removed]) {
        expect(text).toContain('Spring 2026');
        expect(text).toContain('QA · Quality Assurance');
      }
      expect(assigned).not.toBe(removed);
    });

    it('tells a direct assignment from a cohort one', () => {
      const direct = describeEntry({
        ...base,
        action: 'USER_STUDENT_ASSIGNED',
        track,
        user: { id: 's1', name: 'Sam Student' },
      });
      const viaCohort = describeEntry({
        ...base,
        action: 'USER_COHORT_MENTOR_ASSIGNED',
        track,
        cohort: spring,
      });

      expect(direct).toContain('directly');
      expect(viaCohort).not.toContain('directly');
    });
  });

  it('tells the end of an enrollment with its date and outcome, and its return', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    expect(
      describeEntry({
        ...base,
        action: 'USER_ENROLLMENT_ENDED',
        track,
        endDate: '2026-06-29',
        outcome: 'EXPELLED',
      }),
    ).toBe('Ended the enrollment on QA · Quality Assurance on 29 Jun 2026: Expelled');
    expect(describeEntry({ ...base, action: 'USER_ENROLLMENT_RETURNED', track })).toBe(
      'Enrollment on QA · Quality Assurance returned to active',
    );
  });
  // ENR-6.4: the end names the mentors who led the enrollment, and each of them has the end in their own history.
  describe('ENR-6.4 the end of an enrollment names its mentors', () => {
    const track = { id: 't1', code: 'QA', name: 'Quality Assurance' };
    const mia = { id: 'm1', name: 'Mia Mentor' };
    const max = { id: 'm2', name: 'Max Mentor' };

    it("ENR-6.4 names the mentors in the end of the student's own enrollment", () => {
      expect(
        describeEntry({
          ...base,
          action: 'USER_ENROLLMENT_ENDED',
          track,
          endDate: '2026-06-29',
          outcome: 'EXPELLED',
          mentors: [mia, max],
        }),
      ).toBe(
        'Ended the enrollment on QA · Quality Assurance on 29 Jun 2026: Expelled; mentors: Mia Mentor, Max Mentor',
      );
    });

    it('ENR-6.4 adds nothing for an end without mentors', () => {
      expect(
        describeEntry({
          ...base,
          action: 'USER_ENROLLMENT_ENDED',
          track,
          endDate: '2026-06-29',
          outcome: 'EXPELLED',
          mentors: [],
        }),
      ).toBe('Ended the enrollment on QA · Quality Assurance on 29 Jun 2026: Expelled');
    });

    it('ENR-6.4 tells a mentor that the enrollment of a student they led ended, with its cohort', () => {
      expect(
        describeEntry({
          ...base,
          action: 'USER_STUDENT_ENROLLMENT_ENDED',
          track,
          user: { id: 's1', name: 'Sam Student' },
          cohort: { id: 'c1', name: 'Spring 2026' },
          endDate: '2026-06-29',
          outcome: 'GRADUATED',
        }),
      ).toBe(
        'The enrollment of Sam Student on QA · Quality Assurance, in the cohort Spring 2026, ended on 29 Jun 2026: Graduated',
      );
    });

    it('ENR-6.4 leaves the cohort out of an end of an enrollment in none', () => {
      expect(
        describeEntry({
          ...base,
          action: 'USER_STUDENT_ENROLLMENT_ENDED',
          track,
          user: { id: 's1', name: 'Sam Student' },
          endDate: '2026-06-29',
          outcome: 'WITHDRAWN',
        }),
      ).toBe(
        'The enrollment of Sam Student on QA · Quality Assurance ended on 29 Jun 2026: Withdrawn',
      );
    });
  });
});
