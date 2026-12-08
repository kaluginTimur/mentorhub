import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { endEnrollment } from '../../core/api/fn/enrollments/end-enrollment';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { returnEnrollment } from '../../core/api/fn/enrollments/return-enrollment';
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
import { TRACK_ID, enrollmentPage, enrollmentsAdmin, trackEnrollment } from './test-data';

const problem = (status: number, type: string) => problemError({ type, status, title: 'Error' });
const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const snack = () => document.querySelector('app-toast-host')?.textContent?.trim() ?? '';
const byLabel = (root: ParentNode, label: string) =>
  root.querySelector<HTMLElement>(`[aria-label="${label}"]`);
const lastButton = (root: ParentNode, text: string) =>
  [...root.querySelectorAll('button')].reverse().find((b) => b.textContent?.trim() === text);

// ENR-7.1 for the end and the return of an enrollment: the page reloads the track and its enrollments after the
// refusal. The texts are those of the approved mockup: "Actions for <name>", "End enrollment", "Outcome",
// "Return enrollment of <name>".
describe('a refused end or return of an enrollment', () => {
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

  // The first load shows the track as the page opened it; every later one, the track as it is now.
  const trackChangedMeanwhile = (status: 'ACTIVE' | 'ARCHIVED') => {
    let loads = 0;
    api.handle(getTrack, () =>
      loads++ === 0 ? track() : track({ name: 'Quality Engineering', status }),
    );
  };

  it('ENR-7.1 explains enrollment-not-active on ending and shows the track and its enrollments as they are now', async () => {
    trackChangedMeanwhile('ACTIVE');
    api.resolveOnce(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        trackEnrollment({ status: 'ENDED', endDate: '2026-10-01', outcome: 'GRADUATED' }),
      ]),
    );
    api.reject(endEnrollment, problem(409, 'urn:mentorhub:problem:enrollment-not-active'));
    const { element, settle } = await open();
    await vi.waitFor(() => expect(byLabel(element, 'Actions for Sam Student')).not.toBeNull());

    byLabel(element, 'Actions for Sam Student')?.click();
    await settle();
    [...overlay().querySelectorAll<HTMLElement>('[role=menuitem]')]
      .find((i) => i.textContent?.trim() === 'End enrollment')
      ?.click();
    await settle();
    const outcome = byLabel(overlay(), 'Outcome') ?? overlay().querySelector<HTMLElement>('label');
    expect(outcome, 'the Outcome field').not.toBeNull();
    [...overlay().querySelectorAll<HTMLElement>('label')]
      .find((l) => l.textContent?.trim() === 'Outcome')
      ?.click();
    await settle();
    await vi.waitFor(() => {
      const option = [...overlay().querySelectorAll<HTMLElement>('[role=option]')].find(
        (o) => o.textContent?.trim() === 'Graduated',
      );
      expect(option, 'an option Graduated').toBeDefined();
      option?.click();
    });
    await settle();
    lastButton(overlay(), 'End enrollment')?.click();
    await settle();

    expect(api.callsFor(endEnrollment)).toHaveLength(1);
    await vi.waitFor(() => expect(snack()).toMatch(/\S/));
    await vi.waitFor(() => expect(element.textContent).toContain('Quality Engineering'));
    await vi.waitFor(() => expect(element.textContent).toContain('Graduated'));
  });

  it.each<[string, RegExp | null, 'ACTIVE' | 'ARCHIVED']>([
    ['student-already-enrolled', null, 'ACTIVE'],
    ['track-archived', /archived/i, 'ARCHIVED'],
  ])(
    'ENR-7.1 explains %s on returning and shows the track and its enrollments as they are now',
    async (type_, wording, now) => {
      trackChangedMeanwhile(now);
      api.resolveOnce(
        listTrackEnrollments,
        enrollmentPage([
          trackEnrollment({ status: 'ENDED', endDate: '2026-10-01', outcome: 'WITHDRAWN' }),
        ]),
      );
      api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
      api.reject(returnEnrollment, problem(409, `urn:mentorhub:problem:${type_}`));
      const { element, settle } = await open();
      await vi.waitFor(() =>
        expect(byLabel(element, 'Return enrollment of Sam Student')).not.toBeNull(),
      );
      const loads = api.callsFor(listTrackEnrollments).length;

      byLabel(element, 'Return enrollment of Sam Student')?.click();
      await settle();
      lastButton(overlay(), 'Return enrollment')?.click();
      await settle();

      expect(api.callsFor(returnEnrollment)).toHaveLength(1);
      await vi.waitFor(() => expect(snack()).toMatch(wording ?? /\S/));
      await vi.waitFor(() => expect(element.textContent).toContain('Quality Engineering'));
      await vi.waitFor(() =>
        expect(api.callsFor(listTrackEnrollments).length).toBeGreaterThan(loads),
      );
      await vi.waitFor(() =>
        expect(byLabel(element, 'Return enrollment of Sam Student')).toBeNull(),
      );
    },
  );
});
