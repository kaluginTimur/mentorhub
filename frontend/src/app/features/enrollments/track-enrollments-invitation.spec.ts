import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { ClientConfig } from '../../core/api/models/client-config';
import { InvitationEmail } from '../../core/api/models/invitation-email';
import { InvitationEmailStatus } from '../../core/api/models/invitation-email-status';
import { MeUser } from '../../core/api/models/me-user';
import { Permission } from '../../core/api/models/permission';
import { StudentInvitation } from '../../core/api/models/student-invitation';
import { TrackEnrollment } from '../../core/api/models/track-enrollment';
import { TrackStatus } from '../../core/api/models/track-status';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { ClientConfigService } from '../../core/client-config.service';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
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
    [canEnroll]="canEnroll()"
    [trackStatus]="trackStatus()"
  />`,
})
class Host {
  readonly trackId = TRACK_ID;
  readonly canEnroll = signal(true);
  readonly trackStatus = signal<TrackStatus>('ACTIVE');
}

const text = (el: Element | null | undefined) =>
  (el?.textContent ?? '').replace(/\s+/g, ' ').trim();
const rowOf = (root: ParentNode, name: string) =>
  [...root.querySelectorAll('li, tr')].find((r) => r.textContent?.includes(name));
// The group's accessible name, from `aria-label` or `aria-labelledby`.
const nameOf = (el: Element) =>
  el.getAttribute('aria-label') ??
  (el.getAttribute('aria-labelledby') ?? '')
    .split(' ')
    .map((id) => text(document.getElementById(id)))
    .join(' ')
    .trim();
const invitationOf = (root: ParentNode, name: string) =>
  [...(rowOf(root, name)?.querySelectorAll('[role=group]') ?? [])].find(
    (g) => nameOf(g) === 'Invitation',
  );

// An instant as the date pipe shows it, 'd MMM y HH:mm' in the browser's zone (decision 0008).
const browserTime = (iso: string) => {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-US', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    })
      .formatToParts(new Date(iso))
      .map((p) => [p.type, p.value]),
  );
  return `${parts['day']} ${parts['month']} ${parts['year']} ${parts['hour']}:${parts['minute']}`;
};

const mail = (status: InvitationEmailStatus, finishedAt?: string): InvitationEmail => ({
  status,
  requestedAt: '2026-12-19T09:05:00Z',
  requestedBy: { id: 'c1', name: 'Cora Coordinator' },
  ...(finishedAt ? { finishedAt } : {}),
});

const notSignedIn = (name: string, invitation?: StudentInvitation): TrackEnrollment =>
  trackEnrollment({
    id: `e-${name}`,
    student: enrolledStudent({
      id: `s-${name}`,
      name,
      email: `${name.toLowerCase().replace(/\s+/g, '.')}@example.com`,
      signedIn: false,
    }),
    ...(invitation ? { invitation } : {}),
  });

// ENR-7: the state of the invitation of a student who has not signed in, in the rows of the track page. The
// texts are those of the approved mockup, variant A.
describe('TrackEnrollments, the invitation of a student who has not signed in', () => {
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

  async function open(emailEnabled: boolean) {
    // The center's time zone is set, but an instant is shown in the browser's zone (decision 0008).
    // The center's zone differs from the browser's, so the two cannot be mistaken for each other.
    const browserZone = new Intl.DateTimeFormat().resolvedOptions().timeZone;
    const centerZone =
      browserZone === 'Pacific/Kiritimati' ? 'Pacific/Pago_Pago' : 'Pacific/Kiritimati';
    TestBed.inject(ClientConfigService).apply({
      invitationEmails: emailEnabled,
      timeZone: centerZone,
    } as ClientConfig);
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

  it('shows a pending, an expired and a missing invitation under the mark', async () => {
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        notSignedIn('Pia Pending', { status: 'PENDING', expiresAt: '2026-12-26T09:00:00Z' }),
        notSignedIn('Ed Expired', { status: 'EXPIRED', expiresAt: '2026-12-12T09:00:00Z' }),
        notSignedIn('Noa None', { status: 'NONE' }),
      ]),
    );

    const { element } = await open(true);

    await vi.waitFor(() => expect(element.textContent).toContain('Pia Pending'));
    await vi.waitFor(() => expect(invitationOf(element, 'Pia Pending')).toBeDefined());
    expect(text(rowOf(element, 'Pia Pending'))).toContain('Not signed in yet');
    expect(text(invitationOf(element, 'Pia Pending'))).toContain(
      'Invitation pending until 26 Dec 2026',
    );
    expect(text(invitationOf(element, 'Ed Expired'))).toContain('Invitation expired 12 Dec 2026');
    expect(text(invitationOf(element, 'Noa None'))).toContain('No invitation open');
    // No latest email: no email line and no "Requested by" line.
    for (const name of ['Pia Pending', 'Ed Expired', 'Noa None']) {
      expect(text(invitationOf(element, name))).not.toMatch(/Sending email|Email|Requested by/);
    }
  });

  it('shows the latest email of the invitation, who requested it and when, in the browser time zone', async () => {
    const pending = (lastEmail: InvitationEmail): StudentInvitation => ({
      status: 'PENDING',
      expiresAt: '2026-12-26T09:00:00Z',
      lastEmail,
    });
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        notSignedIn('Quinn Queued', pending(mail('QUEUED'))),
        notSignedIn('Sid Sent', pending(mail('SENT', '2026-12-19T09:06:00Z'))),
        notSignedIn('Fay Failed', {
          ...pending({
            ...mail('FAILED', '2026-12-19T04:32:00Z'),
            requestedAt: '2026-12-19T04:31:00Z',
          }),
        }),
        notSignedIn('Noa None', { status: 'NONE' }),
        notSignedIn('Sue Skipped', {
          status: 'EXPIRED',
          expiresAt: '2026-12-10T09:00:00Z',
          lastEmail: {
            ...mail('SKIPPED', '2026-12-09T18:59:30Z'),
            requestedAt: '2026-12-09T18:59:00Z',
          },
        }),
      ]),
    );

    const { element } = await open(true);

    await vi.waitFor(() => expect(element.textContent).toContain('Quinn Queued'));
    await vi.waitFor(() => expect(invitationOf(element, 'Quinn Queued')).toBeDefined());
    const queued = text(invitationOf(element, 'Quinn Queued'));
    expect(queued).toContain('Sending email…');
    expect(queued).toContain(
      `Requested by Cora Coordinator, ${browserTime('2026-12-19T09:05:00Z')}`,
    );
    const sent = text(invitationOf(element, 'Sid Sent'));
    expect(sent).toContain(`Email sent ${browserTime('2026-12-19T09:06:00Z')}`);
    expect(sent).toContain(`Requested by Cora Coordinator, ${browserTime('2026-12-19T09:05:00Z')}`);
    const failed = text(invitationOf(element, 'Fay Failed'));
    expect(failed).toContain(`Email failed ${browserTime('2026-12-19T04:32:00Z')}`);
    expect(failed).toContain(
      `Requested by Cora Coordinator, ${browserTime('2026-12-19T04:31:00Z')}`,
    );
    const skipped = text(invitationOf(element, 'Sue Skipped'));
    expect(skipped).toContain('Email not sent');
    expect(skipped).toContain(
      `Requested by Cora Coordinator, ${browserTime('2026-12-09T18:59:00Z')}. The invitation was no longer pending.`,
    );
    expect(text(invitationOf(element, 'Noa None'))).toContain('No invitation open');
    expect(text(invitationOf(element, 'Noa None'))).not.toMatch(/Email|Requested by/);
  });

  it('shows only the invitation line when email is disabled', async () => {
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        notSignedIn('Fay Failed', {
          status: 'PENDING',
          expiresAt: '2026-12-26T09:00:00Z',
          lastEmail: mail('FAILED', '2026-12-19T09:32:00Z'),
        }),
      ]),
    );

    const { element } = await open(false);

    await vi.waitFor(() => expect(element.textContent).toContain('Fay Failed'));
    await vi.waitFor(() => expect(invitationOf(element, 'Fay Failed')).toBeDefined());
    const group = text(invitationOf(element, 'Fay Failed'));
    expect(group).toContain('Invitation pending until 26 Dec 2026');
    expect(group).not.toMatch(/Email|Sending email|Requested by/);
  });

  it('shows no invitation to a user who may not enroll, on a signed-in student or on an ended enrollment', async () => {
    api.resolve(
      listTrackEnrollments,
      enrollmentPage([
        notSignedIn('Pia Pending', { status: 'PENDING', expiresAt: '2026-12-26T09:00:00Z' }),
        trackEnrollment({
          id: 'e-sam',
          student: enrolledStudent({ id: 's-sam', name: 'Sam Student', email: 'sam@example.com' }),
        }),
        {
          ...notSignedIn('Eve Ended'),
          status: 'ENDED',
          endDate: '2026-11-01',
          outcome: 'WITHDRAWN',
        },
      ]),
    );
    const { host, element, settle } = await open(true);
    await vi.waitFor(() => expect(element.textContent).toContain('Pia Pending'));
    await vi.waitFor(() => expect(invitationOf(element, 'Pia Pending')).toBeDefined());
    // The control: the viewer who may enroll sees it, and only on the row that has an invitation.
    expect(invitationOf(element, 'Sam Student')).toBeUndefined();
    expect(invitationOf(element, 'Eve Ended')).toBeUndefined();

    host.canEnroll.set(false);
    await settle();

    expect(text(rowOf(element, 'Pia Pending'))).toContain('Not signed in yet');
    expect(invitationOf(element, 'Pia Pending')).toBeUndefined();
    expect(element.textContent).not.toContain('Invitation pending');
  });
});
