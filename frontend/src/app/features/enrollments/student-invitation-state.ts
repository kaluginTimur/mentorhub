import { Component, computed, inject, input } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import {
  lucideClock,
  lucideLoaderCircle,
  lucideCircleMinus,
  lucideSend,
  lucideTriangleAlert,
} from '@ng-icons/lucide';
import { StudentInvitation } from '../../core/api/models/student-invitation';
import { ClientConfigService } from '../../core/client-config.service';

/** "19 Dec 2026" or, with `time`, "19 Dec 2026 14:06", in the center's time zone (the date pipe cannot take a zone name). */
function formatIn(iso: string, timeZone: string | undefined, time: boolean): string {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone,
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    ...(time ? { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' as const } : {}),
  }).formatToParts(new Date(iso));
  const part = (type: string) => parts.find((p) => p.type === type)?.value ?? '';
  const date = `${part('day')} ${part('month')} ${part('year')}`;
  return time ? `${date} ${part('hour')}:${part('minute')}` : date;
}

/** The invitation of a student who has not signed in, in the student cell of the track's enrollments (ENR-7, ENR-4.6). */
@Component({
  selector: 'app-student-invitation-state',
  imports: [NgIcon],
  providers: [
    provideIcons({
      lucideClock,
      lucideLoaderCircle,
      lucideCircleMinus,
      lucideSend,
      lucideTriangleAlert,
    }),
  ],
  template: `
    <div role="group" aria-label="Invitation" class="mt-0.5 flex flex-col gap-0.5 text-xs/4">
      <p
        class="flex items-start gap-1.5"
        [class]="
          invitation().status === 'PENDING'
            ? 'text-muted-foreground'
            : 'font-medium text-mh-warning-soft-foreground'
        "
      >
        <ng-icon [name]="invitationIcon()" size="14" class="mt-px shrink-0" aria-hidden="true" />
        <span>{{ invitationLine() }}</span>
      </p>
      @if (email(); as e) {
        <p
          class="flex items-start gap-1.5"
          [class]="e.failed ? 'font-medium text-destructive' : 'text-muted-foreground'"
        >
          <ng-icon [name]="e.icon" size="14" class="mt-px shrink-0" aria-hidden="true" />
          <span>{{ e.line }}</span>
        </p>
        <p class="ms-5 text-muted-foreground">{{ e.requested }}</p>
      }
    </div>
  `,
})
export class StudentInvitationState {
  readonly invitation = input.required<StudentInvitation>();
  private readonly config = inject(ClientConfigService);

  protected readonly invitationIcon = computed(() => {
    switch (this.invitation().status) {
      case 'PENDING':
        return 'lucideClock';
      case 'EXPIRED':
        return 'lucideTriangleAlert';
      default:
        return 'lucideCircleMinus';
    }
  });

  protected readonly invitationLine = computed(() => {
    const { status, expiresAt } = this.invitation();
    const zone = this.config.timeZone();
    if (status === 'NONE' || !expiresAt) return 'No invitation open';
    const date = formatIn(expiresAt, zone, false);
    return status === 'PENDING' ? `Invitation pending until ${date}` : `Invitation expired ${date}`;
  });

  /** Only when email is enabled (IEM-10) and an email was requested for the invitation. */
  protected readonly email = computed(() => {
    const mail = this.invitation().lastEmail;
    if (!this.config.invitationEmails() || !mail) return null;
    const zone = this.config.timeZone();
    const at = (iso?: string) => (iso ? formatIn(iso, zone, true) : '');
    const requested = `Requested by ${mail.requestedBy.name}, ${at(mail.requestedAt)}${
      mail.status === 'SKIPPED' ? '. The invitation was no longer pending.' : ''
    }`;
    switch (mail.status) {
      case 'QUEUED':
        return { line: 'Sending email…', icon: 'lucideLoaderCircle', failed: false, requested };
      case 'SENT':
        return {
          line: `Email sent ${at(mail.finishedAt)}`,
          icon: 'lucideSend',
          failed: false,
          requested,
        };
      case 'FAILED':
        return {
          line: `Email failed ${at(mail.finishedAt)}`,
          icon: 'lucideTriangleAlert',
          failed: true,
          requested,
        };
      default:
        return { line: 'Email not sent', icon: 'lucideCircleMinus', failed: false, requested };
    }
  });
}
