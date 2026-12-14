import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { listMentorCandidates } from '../../core/api/fn/enrollments/list-mentor-candidates';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { getTrack } from '../../core/api/fn/tracks/get-track';
import { getTrackHistory } from '../../core/api/fn/tracks/get-track-history';
import { listTrackCoordinatorCandidates } from '../../core/api/fn/tracks/list-track-coordinator-candidates';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { problemError } from '../../core/testing/problem-error';
import { track } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import {
  ENROLLMENT_ID,
  TRACK_ID,
  enrolledStudent,
  enrollmentPage,
  enrollmentsAdmin,
  trackEnrollment,
} from './test-data';

const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const snack = () => document.querySelector('app-toast-host')?.textContent?.trim() ?? '';

describe('assigning a mentor to a student who is not eligible', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };

  beforeEach(() => {
    api.reset();
    me.set(enrollmentsAdmin());
    api.resolve(getTrack, track());
    api.resolve(getTrackHistory, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackCoordinatorCandidates, { items: [] });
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

  async function openPage() {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(`/tracks/${TRACK_ID}`);
    const element = harness.routeNativeElement as HTMLElement;
    const settle = async () => {
      await harness.fixture.whenStable();
      harness.detectChanges();
      await harness.fixture.whenStable();
    };
    await settle();
    return { element, settle };
  }

  it.each([
    ['a disabled student', { disabled: true }],
    ['a student without the student role', { studentRole: false }],
  ])(
    'leaves "Assign mentor" out of the menu of %s and keeps the other items',
    async (_, student) => {
      api.resolve(
        listTrackEnrollments,
        enrollmentPage([trackEnrollment({ student: enrolledStudent(student) })]),
      );
      const { element, settle } = await openPage();
      await vi.waitFor(() =>
        expect(element.querySelector('[aria-label="Actions for Sam Student"]')).not.toBeNull(),
      );

      element.querySelector<HTMLElement>('[aria-label="Actions for Sam Student"]')?.click();
      await settle();

      const items = [...overlay().querySelectorAll('[role=menuitem]')].map((i) =>
        i.textContent?.trim(),
      );
      expect(items).toContain('End enrollment');
      expect(items).not.toContain('Assign mentor');
    },
  );

  it('closes the dialog and explains the student when the candidates are refused with student-not-eligible', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment({ id: ENROLLMENT_ID })]));
    api.reject(
      listMentorCandidates,
      problemError({
        type: 'urn:mentorhub:problem:student-not-eligible',
        status: 409,
        title: 'Error',
      }),
    );
    const { element, settle } = await openPage();
    await vi.waitFor(() =>
      expect(element.querySelector('[aria-label="Actions for Sam Student"]')).not.toBeNull(),
    );

    element.querySelector<HTMLElement>('[aria-label="Actions for Sam Student"]')?.click();
    await settle();
    [...overlay().querySelectorAll<HTMLElement>('[role=menuitem]')]
      .find((i) => i.textContent?.trim() === 'Assign mentor')
      ?.click();
    await settle();

    await vi.waitFor(() => expect(snack()).toMatch(/disabled/i));
    expect(overlay().querySelector('app-assign-mentor-dialog')).toBeNull();
  });
});
