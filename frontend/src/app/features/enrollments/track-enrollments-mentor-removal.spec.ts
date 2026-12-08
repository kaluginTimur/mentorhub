import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { listTrackCohorts } from '../../core/api/fn/cohorts/list-track-cohorts';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { getTrack } from '../../core/api/fn/tracks/get-track';
import { getTrackHistory } from '../../core/api/fn/tracks/get-track-history';
import { listTrackCoordinatorCandidates } from '../../core/api/fn/tracks/list-track-coordinator-candidates';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { track } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import {
  TRACK_ID,
  enrollmentMentor,
  enrollmentPage,
  enrollmentsAdmin,
  trackEnrollment,
} from './test-data';

// Removing a mentor is offered for an active enrollment of a track that can be changed (ENR-7, ENR-9.6).
const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const nameOf = (e: Element) => (e.getAttribute('aria-label') ?? e.textContent ?? '').trim();
const buttonNamed = (root: ParentNode, wanted: string | RegExp) =>
  [...root.querySelectorAll('button')].find((b) =>
    typeof wanted === 'string' ? nameOf(b) === wanted : wanted.test(nameOf(b)),
  );

describe('the removal of a mentor from an enrollment', () => {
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
    api.resolve(getTrackHistory, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackCoordinatorCandidates, { items: [] });
    api.resolve(listTrackCohorts, { items: [] });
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

  async function popoverOf() {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(`/tracks/${TRACK_ID}`);
    await harness.fixture.whenStable();
    harness.detectChanges();
    const element = harness.routeNativeElement as HTMLElement;
    await vi.waitFor(() => expect(buttonNamed(element, 'Mia Mentor')).toBeDefined());
    buttonNamed(element, 'Mia Mentor')?.click();
    await harness.fixture.whenStable();
    harness.detectChanges();
    await harness.fixture.whenStable();
    expect(overlay().textContent).toContain('Mia Mentor');
  }

  it('is not offered for an ended enrollment', async () => {
    api.resolve(getTrack, track());
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        trackEnrollment({
          status: 'ENDED',
          endDate: '2026-10-05',
          outcome: 'EXPELLED',
          mentors: [enrollmentMentor()],
        }),
      ]),
    );
    await popoverOf();
    expect(buttonNamed(overlay(), /^Remove\b/)).toBeUndefined();
  });

  it('is not offered on an archived track', async () => {
    api.resolve(getTrack, track({ status: 'ARCHIVED' }));
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([trackEnrollment({ mentors: [enrollmentMentor()] })]),
    );
    await popoverOf();
    expect(buttonNamed(overlay(), /^Remove\b/)).toBeUndefined();
  });
});
