import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { deleteCohort } from '../../core/api/fn/cohorts/delete-cohort';
import { removeCohortMentor } from '../../core/api/fn/cohorts/remove-cohort-mentor';
import { listNewCohortCandidates } from '../../core/api/fn/cohorts/list-new-cohort-candidates';
import { listTrackCohorts } from '../../core/api/fn/cohorts/list-track-cohorts';
import { endEnrollment } from '../../core/api/fn/enrollments/end-enrollment';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { removeEnrollmentMentor } from '../../core/api/fn/enrollments/remove-enrollment-mentor';
import { returnEnrollment } from '../../core/api/fn/enrollments/return-enrollment';
import { Cohort } from '../../core/api/models/cohort';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import {
  TRACK_ID,
  cohortMentor,
  enrollmentMentor,
  enrollmentPage,
  enrollmentsAdmin,
  trackEnrollment,
} from './test-data';
import { TrackEnrollments } from './track-enrollments';

@Component({
  imports: [TrackEnrollments],
  template: `<app-track-enrollments [trackId]="trackId" [canEnroll]="true" trackStatus="ACTIVE" />`,
})
class Host {
  readonly trackId = TRACK_ID;
}

const ACTIONS = 'Actions for Sam Student';
const RETURN = 'Return enrollment of Sam Student';
const overlay = () => document.querySelector('.cdk-overlay-container') as HTMLElement;
const byText = (root: ParentNode, selector: string, text: string) =>
  [...root.querySelectorAll<HTMLElement>(selector)]
    .reverse()
    .find((e) => e.textContent?.trim() === text)!;
// as a keyboard user does: the control has the focus when it is pressed
const press = (element: HTMLElement) => {
  element.focus();
  element.click();
};

const cohort: Cohort = {
  id: '51111111-1111-4111-8111-111111111111',
  name: 'Spring 2026',
  startDate: '2026-03-01',
  enrollmentCount: 0,
  endedEnrollmentCount: 0,
  mentors: [],
};
const escape = async (settle: () => Promise<void>) => {
  document.activeElement!.dispatchEvent(
    new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }),
  );
  await settle();
};

describe('the focus after a dialog of the enrollments of a track', () => {
  const api = createApiStub();
  const me = signal<MeUser | null>(enrollmentsAdmin());
  const currentUser = {
    user: me,
    load: vi.fn(),
    hasPermission: (p: Permission) => me()?.permissions.includes(p) ?? false,
  };
  const active = () => enrollmentPage([trackEnrollment()]);
  const ended = () =>
    enrollmentPage([
      trackEnrollment({ status: 'ENDED', endDate: '2026-10-01', outcome: 'GRADUATED' }),
    ]);

  beforeEach(() => {
    api.reset();
    api.resolve(listTrackCohorts, { items: [] });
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
  });

  async function open(url = '/') {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, Host);
    const element = harness.routeNativeElement as HTMLElement;
    const settle = async () => {
      await harness.fixture.whenStable();
      harness.detectChanges();
      await harness.fixture.whenStable();
    };
    const control = (label: string) =>
      element.querySelector<HTMLElement>(`[aria-label="${label}"]`)!;
    await settle();
    await vi.waitFor(() => expect(element.textContent).toContain('Sam Student'));
    const openEndDialog = async () => {
      press(control(ACTIONS));
      await settle();
      press(byText(overlay(), '[role=menuitem]', 'End enrollment'));
      await settle();
    };
    const choose = async (menu: string, item: string) => {
      await vi.waitFor(() => expect(control(menu)).not.toBeNull());
      press(control(menu));
      await settle();
      press(byText(overlay(), '[role=menuitem]', item));
      await settle();
      await vi.waitFor(() =>
        expect(overlay().querySelector('cdk-dialog-container')).not.toBeNull(),
      );
    };
    const heading = () => element.querySelector('h2');
    return { element, settle, control, openEndDialog, choose, heading };
  }

  async function returnIt(control: (label: string) => HTMLElement, settle: () => Promise<void>) {
    press(control(RETURN));
    await settle();
    press(byText(overlay(), 'button', 'Return enrollment'));
    await settle();
  }

  it('goes to the Return button of the row after its enrollment ended', async () => {
    api.resolveOnce(listTrackEnrollments, active());
    api.resolve(listTrackEnrollments, ended());
    api.resolve(endEnrollment, undefined);
    const { settle, control, openEndDialog } = await open();

    await openEndDialog();
    byText(overlay(), 'label', 'Outcome').click();
    await settle();
    await vi.waitFor(() => byText(overlay(), '[role=option]', 'Graduated').click());
    await settle();
    press(byText(overlay(), 'button', 'End enrollment'));
    await settle();

    await vi.waitFor(() => expect(document.activeElement).toBe(control(RETURN)));
  });

  it('goes back to the Actions button of the row when the end is cancelled', async () => {
    api.resolve(listTrackEnrollments, active());
    const { settle, control, openEndDialog } = await open();

    await openEndDialog();
    press(byText(overlay(), 'button', 'Cancel'));
    await settle();

    await vi.waitFor(() => expect(document.activeElement).toBe(control(ACTIONS)));
  });

  it('goes to the Actions button of the row after its enrollment was returned', async () => {
    api.resolveOnce(listTrackEnrollments, ended());
    api.resolve(listTrackEnrollments, active());
    api.resolve(returnEnrollment, undefined);
    const { settle, control } = await open();

    await returnIt(control, settle);

    await vi.waitFor(() => expect(document.activeElement).toBe(control(ACTIONS)));
  });

  it('goes to the heading of the list when the filter no longer shows the row', async () => {
    api.resolveOnce(listTrackEnrollments, ended());
    api.resolve(listTrackEnrollments, enrollmentPage([]));
    api.resolve(returnEnrollment, undefined);
    const { element, settle, control } = await open('/?status=ENDED');

    await returnIt(control, settle);

    await vi.waitFor(() => expect(document.activeElement).toBe(element.querySelector('h2')));
  });

  it.each([
    [ACTIONS, 'Assign mentor'],
    ['Track actions', 'Create cohort'],
    ['Track actions', 'Enroll student'],
  ])('goes back to "%s" when "%s" is left with Escape', async (menu, item) => {
    api.resolve(listTrackEnrollments, active());
    api.resolve(listNewCohortCandidates, { items: [], totalItems: 0, page: 0, size: 25 });
    const { settle, control, choose } = await open();

    await choose(menu, item);
    await escape(settle);

    await vi.waitFor(() => expect(document.activeElement).toBe(control(menu)));
  });

  it('goes to the heading of the list when the deleted cohort takes its menu with it', async () => {
    api.resolveOnce(listTrackCohorts, { items: [cohort] });
    api.resolve(listTrackCohorts, { items: [] });
    api.resolve(listTrackEnrollments, enrollmentPage([trackEnrollment()]));
    api.resolve(deleteCohort, undefined);
    const { settle, choose, heading } = await open(`/?cohort=${cohort.id}`);

    await choose(`Actions for ${cohort.name}`, 'Delete');
    press(byText(overlay(), 'button', 'Delete'));
    await settle();

    await vi.waitFor(() => expect(document.activeElement).toBe(heading()));
  });

  // Removing a mentor closes the popover, so the focus goes to what opened it.
  describe('after a mentor was removed in a popover', () => {
    const otto = { id: 'o', name: 'Otto Other', email: 'otto@example.com' };
    const rowWith = (...mentors: ReturnType<typeof enrollmentMentor>[]) =>
      enrollmentPage([trackEnrollment({ mentors })]);
    const cohortWith = (...mentors: ReturnType<typeof cohortMentor>[]) => ({
      items: [{ ...cohort, mentors }],
    });
    const rowTrigger = '[data-slot="popover-trigger"][aria-label="Mia Mentor"]';
    const cohortTrigger = `[aria-label^="Mentors of ${cohort.name}: "]`;
    const ofCohort = `Remove Mia Mentor as a mentor of ${cohort.name}`;

    async function remove(
      { element, settle }: Awaited<ReturnType<typeof open>>,
      trigger: string,
      name: string,
      answer: 'Remove' | 'Cancel',
    ) {
      const opener = element.querySelector<HTMLElement>(trigger)!;
      press(opener);
      await settle();
      const button = () => overlay().querySelector<HTMLElement>(`[aria-label="${name}"]`);
      await vi.waitFor(() => expect(button()).not.toBeNull());
      press(button()!);
      await settle();
      await vi.waitFor(() =>
        expect(overlay().querySelector('cdk-dialog-container')).not.toBeNull(),
      );
      press(byText(overlay().querySelector('cdk-dialog-container')!, 'button', answer));
      await settle();
      await vi.waitFor(() => expect(overlay().querySelector('cdk-dialog-container')).toBeNull());
      return opener;
    }

    it.each([
      ['Cancel', 'row', rowTrigger, 'Remove Mia Mentor'],
      ['Cancel', 'cohort', cohortTrigger, ofCohort],
      // the row's button stays, now with the other mentor's name
      ['Remove', 'row', rowTrigger, 'Remove Mia Mentor'],
      ['Remove', 'cohort', cohortTrigger, ofCohort],
    ] as const)(
      'goes back, on %s, to the button that opened the popover of the %s',
      async (answer, _, trigger, name) => {
        const [mentors, kept] = [
          [enrollmentMentor(), enrollmentMentor(otto)],
          enrollmentMentor(otto),
        ];
        api.resolveOnce(listTrackEnrollments, rowWith(...mentors));
        api.resolve(listTrackEnrollments, rowWith(kept));
        api.resolveOnce(listTrackCohorts, cohortWith(cohortMentor(), cohortMentor(otto)));
        api.resolve(listTrackCohorts, cohortWith(cohortMentor(otto)));
        api.resolve(removeEnrollmentMentor, undefined);
        api.resolve(removeCohortMentor, undefined);
        const page = await open();

        const opener = await remove(page, trigger, name, answer);

        await vi.waitFor(() => expect(document.activeElement).toBe(opener));
        expect(opener.isConnected).toBe(true);
      },
    );

    async function removeTheOnlyOne(
      trigger: string,
      name: string,
      rows: ReturnType<typeof rowWith>[],
      url?: string,
    ) {
      api.resolveOnce(listTrackEnrollments, rows[0]);
      api.resolve(listTrackEnrollments, rows[1]);
      api.resolveOnce(listTrackCohorts, cohortWith(cohortMentor()));
      api.resolve(listTrackCohorts, cohortWith());
      api.resolve(removeEnrollmentMentor, undefined);
      api.resolve(removeCohortMentor, undefined);
      const page = await open(url);

      await remove(page, trigger, name, 'Remove');
      return page;
    }

    it('goes to the Actions button of the row when its last mentor takes the button away', async () => {
      const { control } = await removeTheOnlyOne(rowTrigger, 'Remove Mia Mentor', [
        rowWith(enrollmentMentor()),
        rowWith(),
      ]);

      await vi.waitFor(() => expect(document.activeElement).toBe(control(ACTIONS)));
    });

    it('goes to the Actions button of the row when the only mentor behind "+1" is removed', async () => {
      const { control } = await removeTheOnlyOne(
        '[data-slot="popover-trigger"][aria-label^="1 more mentor"]',
        'Remove Otto Other',
        [rowWith(enrollmentMentor(), enrollmentMentor(otto)), rowWith(enrollmentMentor())],
      );

      await vi.waitFor(() => expect(document.activeElement).toBe(control(ACTIONS)));
    });

    it('goes to the button of the cohort when its last mentor takes the button away', async () => {
      const { element } = await removeTheOnlyOne(cohortTrigger, ofCohort, [rowWith(), rowWith()]);

      await vi.waitFor(() =>
        expect(document.activeElement).toBe(
          element.querySelector(`[data-cohort-id="${cohort.id}"]`),
        ),
      );
    });

    it('goes to the menu of the chosen cohort when a name leaves the "Mentors:" line', async () => {
      const { control } = await removeTheOnlyOne(
        'app-cohort-mentors-line [aria-label="Mia Mentor"]',
        ofCohort,
        [rowWith(), rowWith()],
        `/?cohort=${cohort.id}`,
      );

      await vi.waitFor(() =>
        expect(document.activeElement).toBe(control(`Actions for ${cohort.name}`)),
      );
    });
  });
});
