import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { enrollNewStudent } from '../../core/api/fn/enrollments/enroll-new-student';
import { getEnrollmentInvitationLink } from '../../core/api/fn/enrollments/get-enrollment-invitation-link';
import { listEnrollmentCandidates } from '../../core/api/fn/enrollments/list-enrollment-candidates';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { reissueEnrollmentInvitationLink } from '../../core/api/fn/enrollments/reissue-enrollment-invitation-link';
import { getTrack } from '../../core/api/fn/tracks/get-track';
import { getTrackHistory } from '../../core/api/fn/tracks/get-track-history';
import { listTrackCoordinatorCandidates } from '../../core/api/fn/tracks/list-track-coordinator-candidates';
import { ClientConfig } from '../../core/api/models/client-config';
import { MeUser } from '../../core/api/models/me-user';
import { NewStudentEnrollment } from '../../core/api/models/new-student-enrollment';
import { Permission } from '../../core/api/models/permission';
import { Track } from '../../core/api/models/track';
import { TrackStatus } from '../../core/api/models/track-status';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { ClientConfigService } from '../../core/client-config.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { problemError } from '../../core/testing/problem-error';
import { track } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import {
  ENROLLMENT_ID,
  TRACK_ID,
  enrolledStudent,
  enrollmentCandidate,
  enrollmentPage,
  enrollmentsAdmin,
  trackEnrollment,
} from './test-data';
import { TrackEnrollments } from './track-enrollments';

@Component({
  imports: [TrackEnrollments],
  template: `<app-track-enrollments
    [trackId]="trackId"
    [trackName]="'Quality Assurance'"
    [canEnroll]="canEnroll()"
    [trackStatus]="trackStatus()"
  />`,
})
class Host {
  readonly trackId = TRACK_ID;
  readonly canEnroll = signal(true);
  readonly trackStatus = signal<TrackStatus>('ACTIVE');
}

const problem = (status: number, type: string) => problemError({ type, status, title: 'Error' });
const today = () => new Intl.DateTimeFormat('en-CA').format(new Date());
const text = (el: Element | null | undefined) =>
  (el?.textContent ?? '').replace(/\s+/g, ' ').trim();
const buttonByText = (root: ParentNode, label: string) =>
  [...root.querySelectorAll('button')].find((b) => text(b) === label);
const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const snack = () => text(document.querySelector('app-toast-host'));
const rowOf = (root: ParentNode, name: string) =>
  [...root.querySelectorAll('li, tr')].find((r) => r.textContent?.includes(name));
const menuItems = () => [...overlay().querySelectorAll<HTMLElement>('[role=menuitem]')];
const menuItem = (testId: string) =>
  menuItems().find((i) => i.getAttribute('data-testid') === testId);

const fieldLabelled = (root: ParentNode, label: string) => {
  const el = [...root.querySelectorAll('label')].find((l) => text(l) === label);
  const id = el?.getAttribute('for');
  return (
    (id ? root.querySelector<HTMLInputElement>(`#${id}`) : null) ??
    root.querySelector<HTMLInputElement>(`[aria-label="${label}"]`)
  );
};

function type(field: HTMLInputElement | null, value: string) {
  expect(field, 'the field').not.toBeNull();
  if (field) {
    field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
    field.dispatchEvent(new Event('change', { bubbles: true }));
  }
}

const radiogroup = () => overlay().querySelector<HTMLElement>('[role=radiogroup]');
const radios = () => [
  ...(radiogroup()?.querySelectorAll<HTMLElement>('[role=radio], input[type=radio]') ?? []),
];
const radioName = (r: HTMLElement) =>
  r.getAttribute('aria-label') ?? text(r.closest('label') ?? r.parentElement);
const radio = (label: string) => radios().find((r) => radioName(r) === label);
const isChecked = (r: HTMLElement | undefined) =>
  r?.getAttribute('aria-checked') === 'true' || (r as HTMLInputElement | undefined)?.checked;
const emailBox = () =>
  [...overlay().querySelectorAll('label')]
    .find((l) => text(l) === 'Send the invitation email')
    ?.querySelector<HTMLElement>('button[role=checkbox], input[type=checkbox]');

const created = (overrides: Partial<NewStudentEnrollment> = {}): NewStudentEnrollment => ({
  enrollment: trackEnrollment({
    student: enrolledStudent({
      id: 'nina-id',
      name: 'Nina Newman',
      email: 'nina@example.com',
      signedIn: false,
    }),
  }),
  link: 'http://localhost:4200/invite/Xf3kq9WvT0bD2mJ7sL1pR8yZ4cN6hA5eG0uI3oK9wQe',
  expiresAt: '2026-12-24T12:00:00Z',
  invitationReused: false,
  ...overrides,
});

const notSignedIn = (overrides = {}) =>
  trackEnrollment({ student: enrolledStudent({ signedIn: false, ...overrides }) });

describe('TrackEnrollments, a new student and the invitation of a student who has not signed in', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };

  beforeEach(() => {
    api.reset();
    api.resolve(listTrackEnrollments, enrollmentPage([]));
    api.resolve(listEnrollmentCandidates, {
      items: [enrollmentCandidate()],
      page: 0,
      size: 25,
      totalItems: 1,
    });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '', component: Host }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: currentUser },
      ],
    });
  });

  afterEach(() => {
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
    vi.unstubAllGlobals();
  });

  async function open() {
    const harness = await RouterTestingHarness.create();
    const host = await harness.navigateByUrl('/', Host);
    await harness.fixture.whenStable();
    harness.detectChanges();
    const element = harness.routeNativeElement as HTMLElement;
    const settle = async () => {
      await harness.fixture.whenStable();
      harness.detectChanges();
      await harness.fixture.whenStable();
    };
    return { host, element, settle };
  }

  async function openDialog() {
    const opened = await open();
    await vi.waitFor(() => expect(buttonByText(opened.element, 'Enroll student')).toBeDefined());
    buttonByText(opened.element, 'Enroll student')?.click();
    await opened.settle();
    return opened;
  }

  async function chooseNewStudent(settle: () => Promise<void>) {
    expect(radio('New student'), 'the New student radio').toBeDefined();
    radio('New student')?.click();
    await settle();
  }

  async function fillNewStudent(settle: () => Promise<void>) {
    await chooseNewStudent(settle);
    type(fieldLabelled(overlay(), 'First name'), 'Nina');
    type(fieldLabelled(overlay(), 'Last name'), 'Newman');
    type(fieldLabelled(overlay(), 'Email'), 'nina@example.com');
    await settle();
  }

  const enableEmail = () =>
    TestBed.inject(ClientConfigService).apply({ invitationEmails: true } as ClientConfig);

  describe('the dialog', () => {
    it('asks who to enroll, an existing student being the default', async () => {
      await openDialog();

      expect(text(overlay())).toContain('Enroll a student');
      expect(
        radiogroup()?.getAttribute('aria-label') ??
          text(overlay().querySelector(`#${radiogroup()?.getAttribute('aria-labelledby')}`)),
      ).toBe('Who to enroll');
      expect(radios().map(radioName)).toEqual(['Existing student', 'New student']);
      expect(isChecked(radio('Existing student'))).toBe(true);
      expect(isChecked(radio('New student'))).toBe(false);
      expect(fieldLabelled(overlay(), 'Student')).not.toBeNull();
      expect(fieldLabelled(overlay(), 'First name')).toBeNull();
    });

    it('shows the first name, the last name and the email of a new student and focuses the first name', async () => {
      const { settle } = await openDialog();

      await chooseNewStudent(settle);

      expect(isChecked(radio('New student'))).toBe(true);
      expect(fieldLabelled(overlay(), 'First name')).not.toBeNull();
      expect(fieldLabelled(overlay(), 'Last name')).not.toBeNull();
      expect(fieldLabelled(overlay(), 'Email')).not.toBeNull();
      expect(fieldLabelled(overlay(), 'Student')).toBeNull();
      expect(buttonByText(overlay(), 'Cancel')).toBeDefined();
      expect(buttonByText(overlay(), 'Enroll')).toBeDefined();
      await vi.waitFor(() =>
        expect(document.activeElement).toBe(fieldLabelled(overlay(), 'First name')),
      );
    });

    it('keeps the values of each mode when the other is chosen, and shares the start date', async () => {
      const { settle } = await openDialog();
      await fillNewStudent(settle);
      type(fieldLabelled(overlay(), 'Start date'), '2026-10-05');
      await settle();

      radio('Existing student')?.click();
      await settle();
      expect(fieldLabelled(overlay(), 'Start date')?.value, 'shared').toBe('2026-10-05');
      radio('New student')?.click();
      await settle();

      expect(fieldLabelled(overlay(), 'First name')?.value).toBe('Nina');
      expect(fieldLabelled(overlay(), 'Last name')?.value).toBe('Newman');
      expect(fieldLabelled(overlay(), 'Email')?.value).toBe('nina@example.com');
    });

    it('has no email checkbox without email, and says that no email is sent', async () => {
      const { settle } = await openDialog();

      await chooseNewStudent(settle);

      expect(emailBox()).toBeUndefined();
      expect(text(overlay())).toContain(
        'No email is sent from MentorHub. After enrolling you get a link to pass on to the student.',
      );
    });

    it('offers to send the invitation email, on by default, when email is enabled', async () => {
      enableEmail();
      const { settle } = await openDialog();

      await chooseNewStudent(settle);

      expect(emailBox()?.getAttribute('aria-checked')).toBe('true');
      expect(text(overlay())).toContain('The student signs in with this address.');
    });

    it('enrolls the new student from today and shows the link view, no email being requested without email', async () => {
      api.handle(enrollNewStudent, () => {
        api.resolve(listTrackEnrollments, enrollmentPage([created().enrollment]));
        return created();
      });
      const { element, settle } = await openDialog();
      await fillNewStudent(settle);

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      await vi.waitFor(() => expect(api.callsFor(enrollNewStudent)).toHaveLength(1));
      const call = api.callsFor(enrollNewStudent)[0];
      expect(call?.id).toBe(TRACK_ID);
      expect(call?.body).toMatchObject({
        firstName: 'Nina',
        lastName: 'Newman',
        email: 'nina@example.com',
        startDate: today(),
      });
      expect(call?.body.sendEmail ?? false).toBe(false);
      expect(api.callsFor(listEnrollmentCandidates).length).toBeGreaterThan(0);
      await vi.waitFor(() => expect(text(overlay())).toContain('Invitation link'));
      expect(text(overlay())).toContain('Nina Newman is enrolled on Quality Assurance.');
      expect(text(overlay())).toContain(
        'Send this link to nina@example.com. It expires on 24 Dec 2026. You can copy it again from the enrollments list while the student has not signed in.',
      );
      expect(fieldLabelled(overlay(), 'Invitation link')?.value).toBe(created().link);
      expect(
        overlay().querySelector('button[aria-label="Copy invitation link"]'),
        'Copy link',
      ).not.toBeNull();
      expect(snack()).toContain('Student enrolled');
      await vi.waitFor(() => expect(element.textContent).toContain('Nina Newman'));

      buttonByText(overlay(), 'Done')?.click();
      await settle();
      expect(text(overlay())).not.toContain('Invitation link');
    });

    it('requests the invitation email and says so in the link view when the choice is on', async () => {
      enableEmail();
      api.resolve(enrollNewStudent, created());
      const { settle } = await openDialog();
      await fillNewStudent(settle);

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      await vi.waitFor(() =>
        expect(api.callsFor(enrollNewStudent)[0]?.body).toMatchObject({ sendEmail: true }),
      );
      await vi.waitFor(() =>
        expect(text(overlay())).toContain(
          'An email with this link is on its way to nina@example.com. It expires on 24 Dec 2026. You can also copy the link, and copy it again from the enrollments list while the student has not signed in.',
        ),
      );
    });

    it('sends sendEmail false when the choice is turned off', async () => {
      enableEmail();
      api.resolve(enrollNewStudent, created());
      const { settle } = await openDialog();
      await fillNewStudent(settle);
      emailBox()?.click();
      await settle();

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      await vi.waitFor(() =>
        expect(api.callsFor(enrollNewStudent)[0]?.body).toMatchObject({ sendEmail: false }),
      );
    });

    it('says that an existing invitation was used and until when it is valid', async () => {
      api.resolve(enrollNewStudent, created({ invitationReused: true }));
      const { settle } = await openDialog();
      await fillNewStudent(settle);

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      await vi.waitFor(() =>
        expect(text(overlay().querySelector('[role=status]'))).toBe(
          'An invitation for this email already existed, so it was used instead of a new one. Its link has not changed and is now valid until 24 Dec 2026.',
        ),
      );
    });

    it('enrolls nobody while the first name or the email is missing', async () => {
      const { settle } = await openDialog();
      await chooseNewStudent(settle);

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      expect(api.callsFor(enrollNewStudent)).toHaveLength(0);
    });

    it.each([
      [
        'user-exists',
        'This person is already in MentorHub. If they can be enrolled, choose them under "Existing student".',
      ],
      [
        'invitation-exists',
        'This person is already invited with other roles. They can be enrolled once they accept the invitation or an administrator revokes it.',
      ],
    ])('ENR-7.2 reports %s under the email and keeps the values', async (type_, message) => {
      api.reject(enrollNewStudent, problem(409, `urn:mentorhub:problem:${type_}`));
      const { settle } = await openDialog();
      await fillNewStudent(settle);
      type(fieldLabelled(overlay(), 'Start date'), '2026-10-05');
      await settle();

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      await vi.waitFor(() => expect(text(overlay().querySelector('[role=alert]'))).toBe(message));
      expect(fieldLabelled(overlay(), 'Email')?.getAttribute('aria-invalid')).toBe('true');
      expect(fieldLabelled(overlay(), 'First name')?.value).toBe('Nina');
      expect(fieldLabelled(overlay(), 'Last name')?.value).toBe('Newman');
      expect(fieldLabelled(overlay(), 'Email')?.value).toBe('nina@example.com');
      expect(fieldLabelled(overlay(), 'Start date')?.value).toBe('2026-10-05');
      expect(buttonByText(overlay(), 'Enroll'), 'the dialog stays open').toBeDefined();
    });
  });

  describe('the rows', () => {
    it('marks an active student who has not signed in yet, and no one else', async () => {
      api.resolve(
        listTrackEnrollments,
        enrollmentPage([
          notSignedIn({ id: 'n1', name: 'Nina Newman', email: 'nina@example.com' }),
          trackEnrollment({
            id: 'e2',
            student: enrolledStudent({ id: 's2', name: 'Sam Student', email: 'sam@example.com' }),
          }),
          trackEnrollment({
            id: 'e3',
            status: 'ENDED',
            endDate: '2026-11-01',
            outcome: 'WITHDRAWN',
            student: enrolledStudent({
              id: 's3',
              name: 'Eve Ended',
              email: 'eve@example.com',
              signedIn: false,
            }),
          }),
        ]),
      );

      const { element } = await open();

      await vi.waitFor(() => expect(element.textContent).toContain('Nina Newman'));
      expect(rowOf(element, 'Nina Newman')?.textContent).toContain('Not signed in yet');
      expect(rowOf(element, 'Sam Student')?.textContent).not.toContain('Not signed in yet');
      expect(rowOf(element, 'Eve Ended')?.textContent).not.toContain('Not signed in yet');
    });

    it('marks a student who has not signed in yet to a user who may not enroll', async () => {
      api.resolve(
        listTrackEnrollments,
        enrollmentPage([notSignedIn({ name: 'Nina Newman', email: 'nina@example.com' })]),
      );
      const { host, element, settle } = await open();
      host.canEnroll.set(false);
      await settle();

      await vi.waitFor(() => expect(element.textContent).toContain('Nina Newman'));
      expect(rowOf(element, 'Nina Newman')?.textContent).toContain('Not signed in yet');
    });

    async function openMenu(element: HTMLElement, settle: () => Promise<void>, name: string) {
      await vi.waitFor(() => expect(element.textContent).toContain(name));
      element.querySelector<HTMLElement>(`[aria-label="Actions for ${name}"]`)?.click();
      await settle();
    }

    it('adds "Copy link" and "New link" between "Assign mentor" and "End enrollment" to a student who has not signed in', async () => {
      api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()]));
      const { element, settle } = await open();

      await openMenu(element, settle, 'Sam Student');

      const labels = menuItems().map((i) => text(i));
      expect(labels.indexOf('Copy link')).toBe(labels.indexOf('Assign mentor') + 1);
      expect(labels.indexOf('New link')).toBe(labels.indexOf('Copy link') + 1);
      expect(labels.indexOf('End enrollment')).toBe(labels.indexOf('New link') + 1);
      expect(menuItem('enrollment-menu-copy-link')).toBeDefined();
      expect(menuItem('enrollment-menu-new-link')).toBeDefined();
    });

    it('offers no link to a student who has signed in', async () => {
      api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
      const { element, settle } = await open();

      await openMenu(element, settle, 'Sam Student');

      expect(menuItem('enrollment-menu-assign-mentor')).toBeDefined();
      expect(menuItem('enrollment-menu-copy-link')).toBeUndefined();
      expect(menuItem('enrollment-menu-new-link')).toBeUndefined();
    });

    it('offers no link on an archived track or to a user who may not enroll', async () => {
      api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()]));
      const { host, element, settle } = await open();
      host.canEnroll.set(false);
      await settle();
      expect(element.querySelector('[aria-label="Actions for Sam Student"]')).toBeNull();
      host.canEnroll.set(true);
      host.trackStatus.set('ARCHIVED');
      await settle();
      expect(element.querySelector('[aria-label="Actions for Sam Student"]')).toBeNull();
    });

    it('keeps the links for a disabled student while "Assign mentor" goes', async () => {
      api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn({ disabled: true })]));
      const { element, settle } = await open();

      await openMenu(element, settle, 'Sam Student');

      expect(menuItem('enrollment-menu-assign-mentor')).toBeUndefined();
      expect(menuItem('enrollment-menu-copy-link')).toBeDefined();
      expect(menuItem('enrollment-menu-new-link')).toBeDefined();
    });

    it('copies the link of the invitation of the enrollment and says so', async () => {
      const writeText = vi.fn().mockResolvedValue(undefined);
      vi.stubGlobal('ClipboardItem', undefined);
      vi.stubGlobal('navigator', { clipboard: { writeText } });
      api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()]));
      api.resolve(getEnrollmentInvitationLink, {
        link: 'http://localhost:4200/invite/Xf3abc',
        email: 'sam@example.com',
        expiresAt: '2026-12-24T12:00:00Z',
      });
      const { element, settle } = await open();
      await openMenu(element, settle, 'Sam Student');

      menuItem('enrollment-menu-copy-link')?.click();
      await settle();

      await vi.waitFor(() =>
        expect(writeText).toHaveBeenCalledWith('http://localhost:4200/invite/Xf3abc'),
      );
      expect(api.callsFor(getEnrollmentInvitationLink)).toEqual([{ id: ENROLLMENT_ID }]);
      await vi.waitFor(() => expect(snack()).toContain('Link copied'));
    });

    it('INV-17.1 opens the copy view with the link selected when the clipboard is not allowed', async () => {
      vi.stubGlobal('ClipboardItem', undefined);
      vi.stubGlobal('navigator', {});
      api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()]));
      api.resolve(getEnrollmentInvitationLink, {
        link: 'http://localhost:4200/invite/Xf3abc',
        email: 'sam@example.com',
        expiresAt: '2026-12-24T12:00:00Z',
      });
      const { element, settle } = await open();
      await openMenu(element, settle, 'Sam Student');

      menuItem('enrollment-menu-copy-link')?.click();
      await settle();

      await vi.waitFor(() =>
        expect(fieldLabelled(overlay(), 'Invitation link')?.value).toBe(
          'http://localhost:4200/invite/Xf3abc',
        ),
      );
      expect(text(overlay())).toContain('sam@example.com');
      expect(text(overlay())).toContain('24 Dec 2026');
      const input = fieldLabelled(overlay(), 'Invitation link');
      expect(input?.selectionStart).toBe(0);
      expect(input?.selectionEnd).toBe('http://localhost:4200/invite/Xf3abc'.length);
      expect(snack()).not.toContain('Link copied');
    });

    it.each([
      [409, 'invitation-closed', /closed/i],
      [404, 'not-found', /closed/i],
      [409, 'invitation-expired', /expired/i],
    ])(
      'INV-17.3 shows the message and reloads the enrollments on "Copy link" with %i %s',
      async (status, type_, wording) => {
        vi.stubGlobal('ClipboardItem', undefined);
        vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn() } });
        api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()]));
        api.reject(getEnrollmentInvitationLink, problem(status, `urn:mentorhub:problem:${type_}`));
        const { element, settle } = await open();
        await openMenu(element, settle, 'Sam Student');
        expect(api.callsFor(listTrackEnrollments)).toHaveLength(1);

        menuItem('enrollment-menu-copy-link')?.click();
        await settle();

        await vi.waitFor(() => expect(snack()).toMatch(wording));
        await vi.waitFor(() => expect(api.callsFor(listTrackEnrollments)).toHaveLength(2));
      },
    );

    describe('New link', () => {
      beforeEach(() => api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()])));

      async function askForNewLink() {
        const opened = await open();
        await openMenu(opened.element, opened.settle, 'Sam Student');
        menuItem('enrollment-menu-new-link')?.click();
        await opened.settle();
        return opened;
      }

      async function openMenu(element: HTMLElement, settle: () => Promise<void>, name: string) {
        await vi.waitFor(() => expect(element.textContent).toContain(name));
        element.querySelector<HTMLElement>(`[aria-label="Actions for ${name}"]`)?.click();
        await settle();
      }

      it.each([
        [
          'an open invitation',
          null,
          'The previous link will stop working. The new link is shown to you, to pass on to Sam Student.',
        ],
        [
          'an expired invitation',
          'invitation-expired',
          'The previous link will stop working. The new link is shown to you, to pass on to Sam Student.',
        ],
        [
          'no open invitation',
          'invitation-closed',
          'No invitation is open for this student, so a new invitation is created. Its link is shown to you, to pass on to Sam Student.',
        ],
      ])('asks for a confirmation that fits %s', async (_case, refusal, wording) => {
        if (refusal) {
          api.reject(getEnrollmentInvitationLink, problem(409, `urn:mentorhub:problem:${refusal}`));
        } else {
          api.resolve(getEnrollmentInvitationLink, {
            link: 'http://localhost:4200/invite/Xf3abc',
            email: 'sam@example.com',
            expiresAt: '2026-12-24T12:00:00Z',
          });
        }

        await askForNewLink();

        await vi.waitFor(() =>
          expect(text(overlay())).toContain('Get a new link for sam@example.com?'),
        );
        expect(text(overlay())).toContain(wording);
        expect(api.callsFor(reissueEnrollmentInvitationLink)).toHaveLength(0);
      });

      it('gives a new link after the confirmation and shows it in the link view', async () => {
        api.reject(
          getEnrollmentInvitationLink,
          problem(409, 'urn:mentorhub:problem:invitation-expired'),
        );
        api.resolve(reissueEnrollmentInvitationLink, {
          link: 'http://localhost:4200/invite/NewToken',
          email: 'sam@example.com',
          expiresAt: '2026-12-24T12:00:00Z',
          invitationCreated: false,
        });
        const { settle } = await askForNewLink();
        await vi.waitFor(() => expect(buttonByText(overlay(), 'Get a new link')).toBeDefined());

        buttonByText(overlay(), 'Get a new link')?.click();
        await settle();

        await vi.waitFor(() =>
          expect(api.callsFor(reissueEnrollmentInvitationLink)[0]?.id).toBe(ENROLLMENT_ID),
        );
        await vi.waitFor(() =>
          expect(fieldLabelled(overlay(), 'Invitation link')?.value).toBe(
            'http://localhost:4200/invite/NewToken',
          ),
        );
      });

      it('gives nothing when the confirmation is cancelled', async () => {
        api.reject(
          getEnrollmentInvitationLink,
          problem(409, 'urn:mentorhub:problem:invitation-closed'),
        );
        const { settle } = await askForNewLink();
        await vi.waitFor(() => expect(buttonByText(overlay(), 'Cancel')).toBeDefined());

        buttonByText(overlay(), 'Cancel')?.click();
        await settle();

        expect(api.callsFor(reissueEnrollmentInvitationLink)).toHaveLength(0);
        expect(text(overlay())).not.toContain('Get a new link for');
      });
    });
  });
});

// ENR-7.1 for a new student and for a new link: the track page reloads the track and its enrollments.
describe('a refused new student or new link', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };

  const trackChangedMeanwhile = (now: Track) => {
    let loads = 0;
    api.handle(getTrack, () => (loads++ === 0 ? track() : now));
  };

  beforeEach(() => {
    api.reset();
    me.set(enrollmentsAdmin());
    api.resolve(getTrackHistory, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackCoordinatorCandidates, { items: [] });
    api.resolve(listEnrollmentCandidates, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn()]));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'tracks/:id', component: TrackPage }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: currentUser },
      ],
    });
  });

  afterEach(() => {
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  async function open() {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(`/tracks/${TRACK_ID}`);
    await harness.fixture.whenStable();
    harness.detectChanges();
    const element = harness.routeNativeElement as HTMLElement;
    const settle = async () => {
      await harness.fixture.whenStable();
      harness.detectChanges();
      await harness.fixture.whenStable();
    };
    return { element, settle };
  }

  it.each<[string, RegExp | null, Track]>([
    ['track-archived', /archived/i, track({ name: 'Quality Engineering', status: 'ARCHIVED' })],
    ['cohort-not-eligible', null, track({ name: 'Quality Engineering' })],
  ])(
    'ENR-7.1 explains %s on enrolling a new student and shows the track and its enrollments as they are now',
    async (type_, wording, now) => {
      trackChangedMeanwhile(now);
      api.reject(enrollNewStudent, problem(409, `urn:mentorhub:problem:${type_}`));
      const { element, settle } = await open();
      await vi.waitFor(() => expect(buttonByText(element, 'Enroll student')).toBeDefined());
      buttonByText(element, 'Enroll student')?.click();
      await settle();
      radio('New student')?.click();
      await settle();
      type(fieldLabelled(overlay(), 'First name'), 'Nina');
      type(fieldLabelled(overlay(), 'Email'), 'nina@example.com');
      await settle();

      buttonByText(overlay(), 'Enroll')?.click();
      await settle();

      expect(api.callsFor(enrollNewStudent)).toHaveLength(1);
      await vi.waitFor(() => expect(snack()).toMatch(wording ?? /\S/));
      await vi.waitFor(() => expect(element.textContent).toContain('Quality Engineering'));
      await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
    },
  );

  it.each<[string, RegExp | null, Track]>([
    ['track-archived', /archived/i, track({ name: 'Quality Engineering', status: 'ARCHIVED' })],
    ['enrollment-not-active', null, track({ name: 'Quality Engineering' })],
    ['student-signed-in', null, track({ name: 'Quality Engineering' })],
    ['student-not-eligible', null, track({ name: 'Quality Engineering' })],
  ])(
    'ENR-7.1 explains %s on a new link and shows the track and its enrollments as they are now',
    async (type_, wording, now) => {
      trackChangedMeanwhile(now);
      api.resolve(getEnrollmentInvitationLink, {
        link: 'http://localhost:4200/invite/Xf3abc',
        email: 'sam@example.com',
        expiresAt: '2026-12-24T12:00:00Z',
      });
      api.reject(reissueEnrollmentInvitationLink, problem(409, `urn:mentorhub:problem:${type_}`));
      const { element, settle } = await open();
      await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
      element.querySelector<HTMLElement>('[aria-label="Actions for Sam Student"]')?.click();
      await settle();
      menuItem('enrollment-menu-new-link')?.click();
      await settle();
      await vi.waitFor(() => expect(buttonByText(overlay(), 'Get a new link')).toBeDefined());

      buttonByText(overlay(), 'Get a new link')?.click();
      await settle();

      expect(api.callsFor(reissueEnrollmentInvitationLink)).toHaveLength(1);
      await vi.waitFor(() => expect(snack()).toMatch(wording ?? /\S/));
      await vi.waitFor(() => expect(element.textContent).toContain('Quality Engineering'));
      await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
    },
  );
});
