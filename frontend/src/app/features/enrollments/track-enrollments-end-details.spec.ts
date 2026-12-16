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
import { ClientConfigService } from '../../core/client-config.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { todayIn } from '../../shared/date/today';
import { track } from '../tracks/test-data';
import { TrackPage } from '../tracks/track-page';
import {
  ENROLLMENT_ID,
  TRACK_ID,
  enrollmentPage,
  enrollmentsAdmin,
  trackEnrollment,
} from './test-data';

const overlay = () =>
  (document.querySelector('.cdk-overlay-container') as HTMLElement | null) ??
  document.createElement('div');
const snack = () => document.querySelector('app-toast-host')?.textContent?.trim() ?? '';
const byLabel = (root: ParentNode, label: string) =>
  root.querySelector<HTMLElement>(`[aria-label="${label}"]`);
const lastButton = (root: ParentNode, text: string) =>
  [...root.querySelectorAll('button')].reverse().find((b) => b.textContent?.trim() === text);

describe('ending and returning an enrollment from the track page', () => {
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
    TestBed.inject(ClientConfigService).apply({
      issuer: 'http://localhost:8180/realms/mentorhub',
      clientId: 'mentorhub',
      scope: 'openid',
      invitationEmails: false,
      timeZone: 'Pacific/Kiritimati',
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

  async function openEndDialog() {
    const page = await open();
    await vi.waitFor(() => expect(byLabel(page.element, 'Actions for Sam Student')).not.toBeNull());
    byLabel(page.element, 'Actions for Sam Student')?.click();
    await page.settle();
    [...overlay().querySelectorAll<HTMLElement>('[role=menuitem]')]
      .find((i) => i.textContent?.trim() === 'End enrollment')
      ?.click();
    await page.settle();
    return page;
  }

  it('ends with the chosen outcome and the current date of the center, and says so', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    api.resolve(
      endEnrollment,
      trackEnrollment({ status: 'ENDED', endDate: '2026-12-08', outcome: 'WITHDRAWN' }),
    );
    const { settle } = await openEndDialog();
    expect(overlay().textContent).toContain('End the enrollment of Sam Student?');
    [...overlay().querySelectorAll<HTMLElement>('label')]
      .find((l) => l.textContent?.trim() === 'Outcome')
      ?.click();
    await settle();
    await vi.waitFor(() => {
      const option = [...overlay().querySelectorAll<HTMLElement>('[role=option]')].find(
        (o) => o.textContent?.trim() === 'Withdrawn',
      );
      expect(option).toBeDefined();
      option?.click();
    });
    await settle();

    lastButton(overlay(), 'End enrollment')?.click();
    await settle();

    expect(api.callsFor(endEnrollment)).toEqual([
      {
        id: ENROLLMENT_ID,
        body: { endDate: todayIn('Pacific/Kiritimati'), outcome: 'WITHDRAWN' },
      },
    ]);
    await vi.waitFor(() => expect(snack()).toContain('Enrollment of Sam Student ended'));
  });

  it('warns in the end dialog that the student loses access unless they hold another role', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));

    await openEndDialog();

    expect(overlay().textContent).toContain(
      'The student loses access unless they hold another role.',
    );
  });

  it('sends nothing and asks for an outcome when none is chosen', async () => {
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    const { settle } = await openEndDialog();

    lastButton(overlay(), 'End enrollment')?.click();
    await settle();

    expect(api.callsFor(endEnrollment)).toHaveLength(0);
    expect(overlay().textContent).toContain('Choose an outcome');
  });

  it('shows an ended row with its outcome and end date and only the return action', async () => {
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        trackEnrollment({ status: 'ENDED', endDate: '2026-10-05', outcome: 'EXPELLED' }),
      ]),
    );
    const { element } = await open();
    await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));

    expect(element.textContent).toContain('Expelled');
    expect(element.textContent).toContain('Oct');
    expect(byLabel(element, 'Return enrollment of Sam Student')).not.toBeNull();
    expect(byLabel(element, 'Actions for Sam Student')).toBeNull();
  });

  it('returns after a confirmation and says so; cancelling returns nothing', async () => {
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        trackEnrollment({ status: 'ENDED', endDate: '2026-10-05', outcome: 'GRADUATED' }),
      ]),
    );
    api.resolve(returnEnrollment, trackEnrollment());
    const { element, settle } = await open();
    await vi.waitFor(() =>
      expect(byLabel(element, 'Return enrollment of Sam Student')).not.toBeNull(),
    );

    byLabel(element, 'Return enrollment of Sam Student')?.click();
    await settle();
    expect(overlay().textContent).toContain('Return the enrollment of Sam Student?');
    lastButton(overlay(), 'Cancel')?.click();
    await settle();
    expect(api.callsFor(returnEnrollment)).toHaveLength(0);

    byLabel(element, 'Return enrollment of Sam Student')?.click();
    await settle();
    lastButton(overlay(), 'Return enrollment')?.click();
    await settle();

    expect(api.callsFor(returnEnrollment)).toEqual([{ id: ENROLLMENT_ID }]);
    await vi.waitFor(() => expect(snack()).toContain('Enrollment of Sam Student returned'));
  });
});
