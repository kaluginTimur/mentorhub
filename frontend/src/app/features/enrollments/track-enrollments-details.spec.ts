import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { listTrackCohorts } from '../../core/api/fn/cohorts/list-track-cohorts';
import { listEnrollmentCandidates } from '../../core/api/fn/enrollments/list-enrollment-candidates';
import { listMyEnrollments } from '../../core/api/fn/enrollments/list-my-enrollments';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { getTrack } from '../../core/api/fn/tracks/get-track';
import { getTrackHistory } from '../../core/api/fn/tracks/get-track-history';
import { listTrackCoordinatorCandidates } from '../../core/api/fn/tracks/list-track-coordinator-candidates';
import { signal } from '@angular/core';
import { Cohort } from '../../core/api/models/cohort';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { problemError } from '../../core/testing/problem-error';
import { track, trackAdmin } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import { MyEnrollmentPage } from './my-enrollment-page';
import {
  TRACK_ID,
  contact,
  enrollmentPage,
  enrollmentsAdmin,
  myEnrollment,
  trackEnrollment,
} from './test-data';
import { TrackEnrollments } from './track-enrollments';

@Component({
  imports: [TrackEnrollments],
  template: `<app-track-enrollments
    [trackId]="trackId"
    [canEnroll]="false"
    trackStatus="ACTIVE"
  />`,
})
class Host {
  readonly trackId = TRACK_ID;
}

const buttonByText = (root: ParentNode, text: string) =>
  [...root.querySelectorAll('button')].find((b) => b.textContent?.trim() === text);

describe('the enrollments of a track, as a paged list', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };

  beforeEach(() => {
    api.reset();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '', component: Host }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: currentUser },
      ],
    });
  });

  async function open(url = '/') {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, Host);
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

  it('offers Retry when the list fails to load, and loads it again', async () => {
    api.rejectOnce(
      listTrackEnrollments,
      problemError({ type: 'about:blank', status: 500, title: 'Error' }),
    );
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    const { element, settle } = await open();
    await vi.waitFor(() => expect(buttonByText(element, 'Retry')).toBeDefined());
    expect(element.textContent).not.toContain('No students enrolled yet');

    buttonByText(element, 'Retry')?.click();
    await settle();

    await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
    expect(api.callsFor(listTrackEnrollments)).toHaveLength(2);
  });

  it('moves to the next page, asks for it and keeps it in the address', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()], { totalItems: 60 }));
    const { element, settle } = await open();
    await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));

    (element.querySelector('button[aria-label="Next page"]') as HTMLButtonElement).click();
    await settle();

    const router = TestBed.inject(Router);
    expect(router.parseUrl(router.url).queryParams['enrollmentsPage']).toBe('1');
    await vi.waitFor(() =>
      expect(api.callsFor(listTrackEnrollments)).toContainEqual(
        expect.objectContaining({ id: TRACK_ID, page: 1 }),
      ),
    );
  });

  // PLT-9.2 applies to every paged list: a page past the last says so and does not claim the list is empty.
  it('says there are no items on a page past the last one, and lets the user move back', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([], { page: 5, totalItems: 60 }));
    const { element } = await open('/?enrollmentsPage=5');

    await vi.waitFor(() => expect(element.textContent).toMatch(/on this page/i));
    expect(element.textContent).not.toContain('No students enrolled yet');
    expect(element.querySelector('button[aria-label="Previous page"]')).not.toBeNull();
  });

  it('says there are no items on a page past the last one also for a small total, and lets the user move back', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([], { page: 2, totalItems: 3 }));
    const { element, settle } = await open('/?enrollmentsPage=2');

    await vi.waitFor(() => expect(element.textContent).toMatch(/on this page/i));
    expect(element.textContent).not.toContain('No students enrolled yet');
    const previous = element.querySelector<HTMLButtonElement>('button[aria-label="Previous page"]');
    expect(previous, 'a way back').not.toBeNull();

    previous?.click();
    await settle();

    const router = TestBed.inject(Router);
    expect(Number(router.parseUrl(router.url).queryParams['enrollmentsPage'])).toBeLessThan(2);
  });

  it('says No students enrolled yet, with no paginator, when the track has no enrollment', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([]));
    const { element } = await open();

    await vi.waitFor(() => expect(element.textContent).toContain('No students enrolled yet'));
    expect(element.textContent).not.toMatch(/on this page/i);
    expect(element.querySelector('app-paginator')).toBeNull();
  });
});

// ENR-7 and PLT-9 on the track page: the search, the status and the order, which no scenario pins.
describe('the search, the status and the order of the enrollments', () => {
  const COHORT_ID = '51111111-1111-4111-8111-111111111111';
  const cohort: Cohort = {
    id: COHORT_ID,
    name: 'Spring 2026',
    startDate: '2026-03-01',
    enrollmentCount: 1,
    endedEnrollmentCount: 0,
    mentors: [],
  };
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };
  /** What the last request for a page of the list asked for, the count of all left aside. */
  const asked = () =>
    api
      .callsFor(listTrackEnrollments)
      .filter((p) => p.size === 25)
      .at(-1);
  const url = () => TestBed.inject(Router).url;

  beforeEach(() => {
    api.reset();
    api.resolve(listTrackCohorts, { items: [cohort] });
    api.handle(listTrackEnrollments, (p) =>
      enrollmentPage([trackEnrollment()], { totalItems: p.q || p.status || p.cohortId ? 30 : 40 }),
    );
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '', component: Host }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: currentUser },
      ],
    });
  });

  afterEach(() => document.querySelector('.cdk-overlay-container')?.replaceChildren());

  async function open(address = '/') {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(address, Host);
    const settle = async () => {
      await harness.fixture.whenStable();
      harness.detectChanges();
      await harness.fixture.whenStable();
    };
    await settle();
    const element = harness.routeNativeElement as HTMLElement;
    const search = () => element.querySelector<HTMLInputElement>('#enrollments-search')!;
    const header = (name: string) =>
      [...element.querySelectorAll('th')].find((th) => th.textContent?.trim() === name)!;
    const all = () => element.querySelector('[data-testid="cohort-all"]')?.textContent;
    return { harness, element, settle, search, header, all };
  }

  it('takes them from the address, with a page and a cohort', async () => {
    const { search, header, all } = await open(
      `/?q=sam&status=ENDED&sort=START_DATE&direction=DESC&cohort=${COHORT_ID}&enrollmentsPage=1`,
    );

    expect(asked()).toEqual({
      id: TRACK_ID,
      page: 1,
      size: 25,
      cohortId: COHORT_ID,
      q: 'sam',
      status: 'ENDED',
      sort: 'START_DATE',
      direction: 'DESC',
    });
    expect(search().value).toBe('sam');
    expect(header('Start date').getAttribute('aria-sort')).toBe('descending');
    expect(header('Student').getAttribute('aria-sort')).toBeNull();
    // the count of all the enrollments does not follow the search and the status
    expect(all()).toContain('40 enrollments');
  });

  it('reads unknown values as the defaults', async () => {
    const { header } = await open('/?status=LEFT&sort=email&direction=up');

    expect(asked()).toEqual({ id: TRACK_ID, page: 0, size: 25 });
    expect(header('Student').getAttribute('aria-sort')).toBe('ascending');
  });

  it('keeps a press on a header in the address and shows the first page', async () => {
    const { header, settle } = await open('/?q=sam&enrollmentsPage=1');

    header('End date').querySelector('button')?.click();
    await settle();

    expect(url()).toBe('/?q=sam&sort=END_DATE&direction=DESC');
    expect(asked()).toEqual(
      expect.objectContaining({ page: 0, sort: 'END_DATE', direction: 'DESC' }),
    );

    header('Student').querySelector('button')?.click();
    await settle();

    expect(url()).toBe('/?q=sam');
  });

  it('searches, keeps the status and the cohort, and shows the first page', async () => {
    const { search, settle, all } = await open(`/?cohort=${COHORT_ID}&enrollmentsPage=1`);

    search().value = 'Ann ';
    search().dispatchEvent(new Event('input'));
    await vi.waitFor(() => expect(url()).toContain('q=Ann'));
    await settle();

    expect(url()).not.toContain('enrollmentsPage');
    expect(asked()).toEqual(expect.objectContaining({ q: 'Ann', page: 0, cohortId: COHORT_ID }));
    expect(all()).toContain('40 enrollments');
  });

  it('keeps them when the cohort changes and when the page is reloaded after an action', async () => {
    const { harness, element, settle } = await open(
      '/?q=sam&status=ACTIVE&sort=END_DATE&enrollmentsPage=1',
    );
    const kept = { q: 'sam', status: 'ACTIVE', sort: 'END_DATE', cohortId: COHORT_ID, page: 0 };

    element.querySelector<HTMLElement>('[data-testid="cohort-item"]')?.click();
    await settle();
    expect(asked()).toEqual(expect.objectContaining(kept));

    const before = api.callsFor(listTrackEnrollments).length;
    harness.routeDebugElement
      ?.query((d) => d.componentInstance instanceof TrackEnrollments)
      .injector.get(TrackEnrollments)
      .reload();
    await settle();
    expect(api.callsFor(listTrackEnrollments).length).toBeGreaterThan(before);
    expect(asked()).toEqual(expect.objectContaining(kept));
  });

  async function choose(trigger: string, option: string, settle: () => Promise<void>) {
    document.querySelector<HTMLElement>(trigger)!.click();
    await settle();
    [...document.querySelectorAll<HTMLElement>('hlm-select-item')]
      .find((o) => o.textContent?.trim() === option)!
      .click();
    await settle();
  }

  it('keeps a status chosen in the filter in the address and shows the first page', async () => {
    const { settle } = await open('/?q=sam&enrollmentsPage=1');

    await choose('#enrollments-status', 'Ended', settle);

    expect(url()).toBe('/?q=sam&status=ENDED');
    expect(asked()).toEqual(expect.objectContaining({ q: 'sam', status: 'ENDED', page: 0 }));
  });

  // the select that stands for the column headers on a phone
  it('keeps an order chosen in Sort by in the address and shows the first page', async () => {
    const { settle } = await open('/?q=sam&enrollmentsPage=1');

    await choose('#enrollments-sort', 'End: newest', settle);

    expect(url()).toBe('/?q=sam&sort=END_DATE&direction=DESC');
    expect(asked()).toEqual(
      expect.objectContaining({ page: 0, sort: 'END_DATE', direction: 'DESC' }),
    );
  });

  it('says nothing matches, and Clear filters keeps the cohort and the order', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([]));
    const { element, settle, search } = await open(
      `/?q=zz&status=ENDED&sort=START_DATE&cohort=${COHORT_ID}`,
    );
    expect(element.textContent).toContain('No students match the filters.');
    expect(element.textContent).not.toContain('No students in Spring 2026 yet.');

    buttonByText(element, 'Clear filters')?.click();
    await settle();

    expect(url()).toBe(`/?sort=START_DATE&cohort=${COHORT_ID}`);
    expect(search().value).toBe('');
    expect(document.activeElement).toBe(search());
    expect(element.textContent).toContain('No students in Spring 2026 yet.');
    expect(buttonByText(element, 'Clear filters')).toBeUndefined();
  });
});

describe('the track page without ENROLLMENTS_READ', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(trackAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };

  beforeEach(() => {
    api.reset();
    me.set(trackAdmin({ permissions: ['TRACKS_READ', 'TRACKS_MANAGE'] }));
    api.resolve(getTrack, track());
    api.resolve(getTrackHistory, { items: [], page: 0, size: 25, totalItems: 0 });
    api.resolve(listTrackCoordinatorCandidates, { items: [] });
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    api.resolve(listEnrollmentCandidates, { items: [], page: 0, size: 25, totalItems: 0 });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'tracks/:id', component: TrackPage }]),
        provideApiStub(api),
        { provide: CurrentUserService, useValue: currentUser },
      ],
    });
  });

  it('shows no enrollments and does not ask for them', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(`/tracks/${TRACK_ID}`);
    await harness.fixture.whenStable();
    harness.detectChanges();
    const element = harness.routeNativeElement as HTMLElement;

    await vi.waitFor(() => expect(element.textContent).toContain('Quality Assurance'));
    expect(element.textContent).not.toContain('Sam Student');
    expect(buttonByText(element, 'Enroll student')).toBeUndefined();
    expect(api.callsFor(listTrackEnrollments)).toHaveLength(0);
  });
});

describe('My enrollment without a phone', () => {
  const api = createApiStub();

  beforeEach(() => {
    api.reset();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'my-enrollment', component: MyEnrollmentPage }]),
        provideApiStub(api),
        {
          provide: CurrentUserService,
          useValue: { user: signal(null), hasPermission: () => false },
        },
      ],
    });
  });

  it('shows the coordinator without a phone and never the word null', async () => {
    api.resolve(listMyEnrollments, {
      items: [myEnrollment({ coordinators: [contact({ phone: null })] })],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/my-enrollment');
    await harness.fixture.whenStable();
    harness.detectChanges();
    const element = harness.routeNativeElement as HTMLElement;

    await vi.waitFor(() => expect(element.textContent).toContain('Clara Coordinator'));
    expect(element.textContent).toContain('clara@example.com');
    expect(element.textContent).not.toContain('null');
    expect(element.textContent).not.toContain('undefined');
  });
});
