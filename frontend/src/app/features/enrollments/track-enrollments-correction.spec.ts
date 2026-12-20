import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { correctEnrollmentStudent } from '../../core/api/fn/enrollments/correct-enrollment-student';
import { listEnrollmentCandidates } from '../../core/api/fn/enrollments/list-enrollment-candidates';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { getTrack } from '../../core/api/fn/tracks/get-track';
import { getTrackHistory } from '../../core/api/fn/tracks/get-track-history';
import { listTrackCoordinatorCandidates } from '../../core/api/fn/tracks/list-track-coordinator-candidates';
import { ClientConfig } from '../../core/api/models/client-config';
import { CorrectedEnrolledStudent } from '../../core/api/models/corrected-enrolled-student';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { StudentInvitation } from '../../core/api/models/student-invitation';
import { Track } from '../../core/api/models/track';
import { TrackEnrollment } from '../../core/api/models/track-enrollment';
import { TrackStatus } from '../../core/api/models/track-status';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { ClientConfigService } from '../../core/client-config.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { problemError } from '../../core/testing/problem-error';
import { track } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import {
  TRACK_ID,
  enrolledStudent,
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
    [canEnroll]="true"
    [trackStatus]="trackStatus()"
  />`,
})
class Host {
  readonly trackId = TRACK_ID;
  readonly trackStatus = signal<TrackStatus>('ACTIVE');
}

const problem = (status: number, type: string) => problemError({ type, status, title: 'Error' });
const text = (el: Element | null | undefined) =>
  (el?.textContent ?? '').replace(/\s+/g, ' ').trim();
const buttonByText = (root: ParentNode, label: string) =>
  [...root.querySelectorAll('button')].find((b) => text(b) === label);
const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const snack = () => text(document.querySelector('app-toast-host'));
const menuItem = (testId: string) =>
  [...overlay().querySelectorAll<HTMLElement>('[role=menuitem]')].find(
    (i) => i.getAttribute('data-testid') === testId,
  );
const fieldLabelled = (root: ParentNode, label: string) => {
  const el = [...root.querySelectorAll('label')].find((l) => text(l) === label);
  const id = el?.getAttribute('for');
  return (
    (id ? root.querySelector<HTMLInputElement>(`#${id}`) : null) ??
    root.querySelector<HTMLInputElement>(`[aria-label="${label}"]`)
  );
};
const emailBox = () =>
  [...overlay().querySelectorAll('label')]
    .find((l) => text(l) === 'Send the invitation email')
    ?.querySelector<HTMLElement>('button[role=checkbox], input[type=checkbox]');

function type(field: HTMLInputElement | null, value: string) {
  expect(field, 'the field').not.toBeNull();
  if (field) {
    field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
    field.dispatchEvent(new Event('change', { bubbles: true }));
  }
}

const notSignedIn = (name: string, invitation?: StudentInvitation): TrackEnrollment => {
  const [firstName = name, ...rest] = name.split(' ');
  const lastName = rest.join(' ');
  return trackEnrollment({
    id: `e-${name}`,
    student: enrolledStudent({
      id: `s-${name}`,
      name,
      firstName,
      ...(lastName && name !== 'Mono' ? { lastName } : { lastName: undefined }),
      email: `${name.toLowerCase().replace(/\s+/g, '.')}@example.com`,
      signedIn: false,
    }),
    ...(invitation ? { invitation } : {}),
  });
};

const withEmail: StudentInvitation = {
  status: 'PENDING',
  expiresAt: '2026-12-24T12:00:00Z',
  lastEmail: {
    status: 'SENT',
    requestedAt: '2026-12-19T09:05:00Z',
    requestedBy: { id: 'c1', name: 'Cora Coordinator' },
  },
};
const withoutEmail: StudentInvitation = { status: 'PENDING', expiresAt: '2026-12-24T12:00:00Z' };
const closed: StudentInvitation = { status: 'NONE' };

const adminState = () => {
  const me = signal<MeUser | null>(enrollmentsAdmin());
  return {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };
};

// ENR-21: the correction of a student who has not signed in, from the action menu of the enrollments list.
describe('TrackEnrollments, correcting a student who has not signed in', () => {
  const api = createApiStub();

  beforeEach(() => {
    api.reset();
    api.resolve(listEnrollmentCandidates, { items: [], page: 0, size: 25, totalItems: 0 });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '', component: Host }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: adminState() },
      ],
    });
  });

  afterEach(() => {
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  async function open(rows: TrackEnrollment[], emailEnabled = true) {
    api.resolve(listTrackEnrollments, enrollmentPage(rows));
    TestBed.inject(ClientConfigService).apply({ invitationEmails: emailEnabled } as ClientConfig);
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/', Host);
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

  async function openCorrection(element: HTMLElement, settle: () => Promise<void>, name: string) {
    await vi.waitFor(() => expect(element.textContent).toContain(name));
    element.querySelector<HTMLElement>(`[aria-label="Actions for ${name}"]`)?.click();
    await settle();
    expect(menuItem('enrollment-menu-correct'), 'the Correct student item').toBeDefined();
    expect(text(menuItem('enrollment-menu-correct'))).toBe('Correct student');
    menuItem('enrollment-menu-correct')?.click();
    await settle();
    expect(text(overlay())).toContain('Correct student');
    expect(fieldLabelled(overlay(), 'Email'), 'the Email field').not.toBeNull();
  }

  it('ENR-21.1 offers the email choice with a changed email and follows the invitation', async () => {
    const { element, settle } = await open([
      notSignedIn('Pia Pending', withEmail),
      notSignedIn('Sam Silent', withoutEmail),
      notSignedIn('Noa None', closed),
    ]);

    const expected: [string, string | undefined][] = [
      ['Pia Pending', 'true'],
      ['Sam Silent', 'false'],
      ['Noa None', undefined],
    ];
    for (const [name, choice] of expected) {
      await openCorrection(element, settle, name);
      const current = fieldLabelled(overlay(), 'Email')?.value ?? '';
      expect(current, 'the current email').toBe(
        `${name.toLowerCase().replace(/\s+/g, '.')}@example.com`,
      );

      type(fieldLabelled(overlay(), 'Email'), current.toUpperCase());
      await settle();
      expect(emailBox(), `${name}: no choice for capital letters only`).toBeUndefined();

      type(fieldLabelled(overlay(), 'Email'), `new.${current}`);
      await settle();
      expect(emailBox()?.getAttribute('aria-checked'), `${name}: the choice`).toBe(choice);

      buttonByText(overlay(), 'Cancel')?.click();
      await settle();
      expect(buttonByText(overlay(), 'Save'), 'the dialog is closed').toBeUndefined();
    }
  });

  it.each([
    ['user-exists', 'This email belongs to another person in MentorHub.'],
    ['invitation-exists', "This email or the student's invitation is in use with other roles."],
  ])('ENR-21.2 reports %s and keeps the values', async (type_, message) => {
    api.reject(correctEnrollmentStudent, problem(409, `urn:mentorhub:problem:${type_}`));
    const { element, settle } = await open([notSignedIn('Pia Pending', withEmail)]);
    await openCorrection(element, settle, 'Pia Pending');
    type(fieldLabelled(overlay(), 'First name'), 'Pia');
    type(fieldLabelled(overlay(), 'Last name'), 'Newman');
    type(fieldLabelled(overlay(), 'Email'), 'taken@example.com');
    await settle();

    buttonByText(overlay(), 'Save')?.click();
    await settle();

    await vi.waitFor(() => expect(text(overlay())).toContain(message));
    expect(api.callsFor(correctEnrollmentStudent)).toHaveLength(1);
    expect(fieldLabelled(overlay(), 'First name')?.value).toBe('Pia');
    expect(fieldLabelled(overlay(), 'Last name')?.value).toBe('Newman');
    expect(fieldLabelled(overlay(), 'Email')?.value).toBe('taken@example.com');
    expect(buttonByText(overlay(), 'Save'), 'the dialog stays open').toBeDefined();
  });

  it('sends the three values and the email choice, shows the link view and reloads the enrollments', async () => {
    const corrected: CorrectedEnrolledStudent = {
      enrollment: notSignedIn('Pia Pending', withEmail),
      link: 'http://localhost:4200/invite/Xf3kq9WvT0bD2mJ7sL1pR8yZ4cN6hA5eG0uI3oK9wQe',
      expiresAt: '2026-12-27T12:00:00Z',
      invitationReused: false,
    };
    api.resolve(correctEnrollmentStudent, corrected);
    const { element, settle } = await open([
      notSignedIn('Pia Pending', withEmail),
      notSignedIn('Mono', closed),
    ]);
    for (const [name, first, last] of [
      ['Mono', 'Mono', ''],
      ['Pia Pending', 'Pia', 'Pending'],
    ]) {
      await openCorrection(element, settle, name!);
      expect(fieldLabelled(overlay(), 'First name')?.value, `${name}: first name`).toBe(first);
      expect(fieldLabelled(overlay(), 'Last name')?.value, `${name}: last name`).toBe(last);
      expect(fieldLabelled(overlay(), 'Email')?.value, `${name}: email`).toBe(
        `${name!.toLowerCase().replace(/\s+/g, '.')}@example.com`,
      );
      if (name === 'Mono') {
        buttonByText(overlay(), 'Cancel')?.click();
        await settle();
      }
    }
    type(fieldLabelled(overlay(), 'First name'), 'Pia');
    type(fieldLabelled(overlay(), 'Last name'), 'Newman');
    type(fieldLabelled(overlay(), 'Email'), 'pia.new@example.com');
    await settle();
    const loads = api.callsFor(listTrackEnrollments).length;

    buttonByText(overlay(), 'Save')?.click();
    await settle();

    await vi.waitFor(() => expect(api.callsFor(correctEnrollmentStudent)).toHaveLength(1));
    expect(api.callsFor(correctEnrollmentStudent)[0]?.body).toEqual({
      firstName: 'Pia',
      lastName: 'Newman',
      email: 'pia.new@example.com',
      sendEmail: true,
    });
    await vi.waitFor(() => expect(text(overlay())).toContain('Invitation link'));
    expect(fieldLabelled(overlay(), 'Invitation link')?.value).toBe(corrected.link);
    await vi.waitFor(() =>
      expect(api.callsFor(listTrackEnrollments).length).toBeGreaterThan(loads),
    );
  });

  it('sends no sendEmail when the choice is not offered', async () => {
    api.resolve(correctEnrollmentStudent, { enrollment: notSignedIn('Noa None', closed) });
    const { element, settle } = await open([notSignedIn('Noa None', closed)], false);
    await openCorrection(element, settle, 'Noa None');
    type(fieldLabelled(overlay(), 'Email'), 'noa.new@example.com');
    await settle();

    buttonByText(overlay(), 'Save')?.click();
    await settle();

    await vi.waitFor(() => expect(api.callsFor(correctEnrollmentStudent)).toHaveLength(1));
    expect(api.callsFor(correctEnrollmentStudent)[0]?.body).not.toHaveProperty('sendEmail');
  });
});

// ENR-7.1 for a correction: the track page reloads the track and its enrollments.
describe('a refused correction', () => {
  const api = createApiStub();

  const trackChangedMeanwhile = (now: Track) => {
    let loads = 0;
    api.handle(getTrack, () => (loads++ === 0 ? track() : now));
  };

  beforeEach(() => {
    api.reset();
    api.resolve(getTrackHistory, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackCoordinatorCandidates, { items: [] });
    api.resolve(listEnrollmentCandidates, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackEnrollments, enrollmentPage([notSignedIn('Sam Student', closed)]));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'tracks/:id', component: TrackPage }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: adminState() },
      ],
    });
  });

  afterEach(() => {
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  it.each(['enrollment-not-active', 'student-signed-in', 'student-not-eligible'])(
    'ENR-7.1 explains %s on a correction and shows the track and its enrollments as they are now',
    async (type_) => {
      trackChangedMeanwhile(track({ name: 'Quality Engineering' }));
      api.reject(correctEnrollmentStudent, problem(409, `urn:mentorhub:problem:${type_}`));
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
      await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
      element.querySelector<HTMLElement>('[aria-label="Actions for Sam Student"]')?.click();
      await settle();
      expect(menuItem('enrollment-menu-correct'), 'the Correct student item').toBeDefined();
      menuItem('enrollment-menu-correct')?.click();
      await settle();
      type(fieldLabelled(overlay(), 'Email'), 'sam.new@example.com');
      await settle();

      buttonByText(overlay(), 'Save')?.click();
      await settle();

      expect(api.callsFor(correctEnrollmentStudent)).toHaveLength(1);
      await vi.waitFor(() => expect(snack()).toMatch(/\S/));
      await vi.waitFor(() => expect(element.textContent).toContain('Quality Engineering'));
      await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
    },
  );
});
