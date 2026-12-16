import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { endCohort } from '../../core/api/fn/cohorts/end-cohort';
import { listTrackCohorts } from '../../core/api/fn/cohorts/list-track-cohorts';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { getTrack } from '../../core/api/fn/tracks/get-track';
import { getTrackHistory } from '../../core/api/fn/tracks/get-track-history';
import { listTrackCoordinatorCandidates } from '../../core/api/fn/tracks/list-track-coordinator-candidates';
import { Cohort } from '../../core/api/models/cohort';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { Track } from '../../core/api/models/track';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { ClientConfigService } from '../../core/client-config.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { problemError } from '../../core/testing/problem-error';
import { todayIn } from '../../shared/date/today';
import { track } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import { TRACK_ID, enrollmentPage, enrollmentsAdmin, trackEnrollment } from './test-data';

// Ending a cohort from the track page (COH-8.2 to COH-8.4). The texts, ids and data-testids are those of
// "What the tests rely on" in the plan.

const SPRING = '51111111-1111-4111-8111-111111111111';
const EMPTY = '53333333-3333-4333-8333-333333333333';
const FINISHED = '54444444-4444-4444-8444-444444444444';
const ZONE = 'Pacific/Kiritimati';

const byId = (id: string) => document.querySelector<HTMLElement>(`[data-testid="${id}"]`);
const allById = (id: string) => [
  ...document.querySelectorAll<HTMLElement>(`[data-testid="${id}"]`),
];
const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const snack = () => document.querySelector('app-toast-host')?.textContent?.trim() ?? '';
const lastButton = (root: ParentNode, text: string) =>
  [...root.querySelectorAll('button')].reverse().find((b) => b.textContent?.trim() === text);
const problem = (status: number, type: string) => problemError({ type, status, title: 'Error' });

const cohort = (overrides: Partial<Cohort> = {}): Cohort => ({
  id: SPRING,
  name: 'Spring 2026',
  startDate: '2026-03-01',
  enrollmentCount: 2,
  endedEnrollmentCount: 1,
  mentors: [],
  ...overrides,
});

describe('ending a cohort from the track page', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };

  // The first load shows the track as the page opened it; every later one, the track as it is now.
  const trackChangedMeanwhile = (now: Track) => {
    let loads = 0;
    api.handle(getTrack, () => (loads++ === 0 ? track() : now));
  };

  beforeEach(() => {
    api.reset();
    me.set(enrollmentsAdmin());
    api.resolve(getTrack, track());
    api.resolve(getTrackHistory, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackCoordinatorCandidates, { items: [] });
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    api.resolve(listTrackCohorts, {
      items: [
        cohort(),
        cohort({ id: EMPTY, name: 'Empty', enrollmentCount: 0, endedEnrollmentCount: 0 }),
        cohort({ id: FINISHED, name: 'Finished', enrollmentCount: 0, endedEnrollmentCount: 2 }),
      ],
    });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'tracks/:id', component: TrackPage }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: currentUser },
      ],
    });
    TestBed.inject(ClientConfigService).apply({
      issuer: 'http://localhost:8180/realms/mentorhub',
      clientId: 'mentorhub',
      scope: 'openid',
      invitationEmails: false,
      timeZone: ZONE,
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

  async function openMenu(cohortId: string, settle: () => Promise<void>) {
    await vi.waitFor(() => expect(allById('cohort-item').length).toBeGreaterThan(0));
    allById('cohort-item')
      .find((i) => i.dataset['cohortId'] === cohortId)
      ?.click();
    await settle();
    await vi.waitFor(() => expect(byId('cohort-actions-menu')).not.toBeNull());
    byId('cohort-actions-menu')?.click();
    await settle();
  }

  async function openEndDialog(settle: () => Promise<void>) {
    await openMenu(SPRING, settle);
    await vi.waitFor(() => expect(byId('cohort-menu-end'), 'the End cohort item').not.toBeNull());
    expect(byId('cohort-menu-end')?.textContent?.trim()).toBe('End cohort');
    byId('cohort-menu-end')?.click();
    await settle();
  }

  async function chooseOutcome(label: string, settle: () => Promise<void>) {
    const trigger = document.getElementById('end-cohort-outcome');
    expect(trigger, 'the outcome select').not.toBeNull();
    trigger?.click();
    await settle();
    await vi.waitFor(() => {
      const option = [...overlay().querySelectorAll<HTMLElement>('[role=option]')].find(
        (o) => o.textContent?.trim() === label,
      );
      expect(option, `an option ${label}`).toBeDefined();
      option?.click();
    });
    await settle();
  }

  function setDate(value: string) {
    const field = document.getElementById('end-cohort-date') as HTMLInputElement | null;
    expect(field, 'the end date field').not.toBeNull();
    if (field) {
      field.value = value;
      field.dispatchEvent(new Event('input', { bubbles: true }));
      field.dispatchEvent(new Event('change', { bubbles: true }));
    }
  }

  it('COH-8.3 names how many enrollments the end covers and sends nothing until the user confirms', async () => {
    api.resolve(endCohort, cohort({ enrollmentCount: 0, endedEnrollmentCount: 3 }));
    const { settle } = await open();

    await openEndDialog(settle);

    expect(overlay().textContent).toContain('End cohort Spring 2026?');
    expect(overlay().textContent).toContain('2 active enrollments will be ended');
    expect(
      (document.getElementById('end-cohort-date') as HTMLInputElement | null)?.value,
      'today by default',
    ).toBe(todayIn(ZONE));
    expect(api.callsFor(endCohort), 'nothing is sent yet').toHaveLength(0);

    await chooseOutcome('Graduated', settle);
    lastButton(overlay(), 'End cohort')?.click();
    await settle();

    expect(api.callsFor(endCohort)).toEqual([
      {
        id: TRACK_ID,
        cohortId: SPRING,
        body: { endDate: todayIn(ZONE), outcome: 'GRADUATED' },
      },
    ]);
  });

  it('says that the students of the cohort lose access unless they hold another role', async () => {
    const { settle } = await open();

    await openEndDialog(settle);

    expect(overlay().textContent).toContain('2 active enrollments will be ended');
    expect(overlay().textContent).toContain('Students lose access unless they hold another role.');
  });

  it('COH-8.3 sends nothing when the user cancels', async () => {
    api.resolve(endCohort, cohort({ enrollmentCount: 0, endedEnrollmentCount: 3 }));
    const { settle } = await open();

    await openEndDialog(settle);
    await chooseOutcome('Graduated', settle);
    lastButton(overlay(), 'Cancel')?.click();
    await settle();

    expect(api.callsFor(endCohort)).toHaveLength(0);
  });

  it('COH-8.3 says "1 active enrollment will be ended" for a single one', async () => {
    api.resolve(listTrackCohorts, { items: [cohort({ enrollmentCount: 1 })] });
    const { settle } = await open();

    await openEndDialog(settle);

    expect(overlay().textContent).toContain('1 active enrollment will be ended');
  });

  it('offers End cohort only on a cohort with an active enrollment', async () => {
    const { settle } = await open();

    await openMenu(EMPTY, settle);

    await vi.waitFor(() => expect(byId('cohort-menu-add-students')).not.toBeNull());
    expect(byId('cohort-menu-end')).toBeNull();
    expect(byId('cohort-menu-assign-mentors'), 'mentors on an empty cohort').not.toBeNull();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle();

    await openMenu(FINISHED, settle);

    await vi.waitFor(() => expect(byId('cohort-menu-add-students')).not.toBeNull());
    expect(byId('cohort-menu-end'), 'no end on a finished cohort').toBeNull();
    expect(byId('cohort-menu-assign-mentors'), 'no mentors on a finished cohort').toBeNull();
    expect(byId('cohort-menu-delete'), 'no delete on a finished cohort').toBeNull();
  });

  it('COH-8.4 keeps the dialog open with what the user gave and explains a refused end date', async () => {
    const before = { cohorts: 0, enrollments: 0 };
    api.reject(
      endCohort,
      problemError({
        type: 'urn:mentorhub:problem:validation-failed',
        status: 400,
        title: 'Error',
        errors: [{ field: 'endDate', message: 'Not before the start date.' }],
      }),
    );
    const { settle } = await open();
    await openEndDialog(settle);
    setDate('2026-03-05');
    await settle();
    await chooseOutcome('Expelled', settle);
    before.cohorts = api.callsFor(listTrackCohorts).length;
    before.enrollments = api.callsFor(listTrackEnrollments).length;

    lastButton(overlay(), 'End cohort')?.click();
    await settle();

    await vi.waitFor(() => expect(api.callsFor(endCohort)).toHaveLength(1));
    await vi.waitFor(() => {
      const error = document.getElementById('end-cohort-date-error');
      expect(error, 'the message under the date').not.toBeNull();
      expect(error?.getAttribute('role')).toBe('alert');
      expect(error?.textContent?.trim()).toBe(
        'This date does not suit every active enrollment of the cohort.',
      );
    });
    expect((document.getElementById('end-cohort-date') as HTMLInputElement).value).toBe(
      '2026-03-05',
    );
    expect(overlay().textContent).toContain('End cohort Spring 2026?');
    expect(overlay().textContent).toContain('Expelled');
    expect(api.callsFor(listTrackCohorts)).toHaveLength(before.cohorts);
    expect(api.callsFor(listTrackEnrollments)).toHaveLength(before.enrollments);
  });

  it.each([
    ['404', 404, 'urn:mentorhub:problem:not-found'],
    ['track-archived', 409, 'urn:mentorhub:problem:track-archived'],
    ['cohort-not-active', 409, 'urn:mentorhub:problem:cohort-not-active'],
  ])(
    'COH-8.2 explains a %s refusal on ending a cohort and shows the track, its cohorts and its enrollments as they are now',
    async (_name, status, type) => {
      trackChangedMeanwhile(track({ name: 'Quality Engineering' }));
      api.reject(endCohort, problem(status, type));
      const { element, settle } = await open();
      await vi.waitFor(() => expect(allById('cohort-item').length).toBeGreaterThan(0));
      const cohortLoads = api.callsFor(listTrackCohorts).length;
      const enrollmentLoads = api.callsFor(listTrackEnrollments).length;

      await openEndDialog(settle);
      await chooseOutcome('Graduated', settle);
      lastButton(overlay(), 'End cohort')?.click();
      await settle();

      expect(api.callsFor(endCohort)).toHaveLength(1);
      await vi.waitFor(() => expect(snack()).toMatch(/\S/));
      await vi.waitFor(() => expect(element.textContent).toContain('Quality Engineering'));
      await vi.waitFor(() => {
        expect(api.callsFor(listTrackCohorts).length).toBeGreaterThan(cohortLoads);
        expect(api.callsFor(listTrackEnrollments).length).toBeGreaterThan(enrollmentLoads);
      });
    },
  );
});
