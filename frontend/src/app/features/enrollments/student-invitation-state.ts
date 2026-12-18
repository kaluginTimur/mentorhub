import { DatePipe } from '@angular/common';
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

/** The invitation of a student who has not signed in, in the student cell of the track's enrollments (ENR-7, ENR-4.6). Instants show in the browser's zone (decision 0008). */
@Component({
  selector: 'app-student-invitation-state',
  imports: [NgIcon, DatePipe],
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
        <span>
          @if (invitation().status === 'NONE' || !invitation().expiresAt) {
            No invitation open
          } @else {
            Invitation {{ invitation().status === 'PENDING' ? 'pending until' : 'expired' }}
            <time [attr.datetime]="invitation().expiresAt">{{
              invitation().expiresAt | date: 'd MMM y'
            }}</time>
          }
        </span>
      </p>
      @if (email(); as e) {
        <p
          class="flex items-start gap-1.5"
          [class]="e.failed ? 'font-medium text-destructive' : 'text-muted-foreground'"
        >
          <ng-icon [name]="e.icon" size="14" class="mt-px shrink-0" aria-hidden="true" />
          <span>
            {{ e.line }}
            @if (e.at) {
              <time [attr.datetime]="e.at">{{ e.at | date: 'd MMM y HH:mm' }}</time>
            }
          </span>
        </p>
        <p class="ms-5 text-muted-foreground">
          Requested by {{ e.requestedBy }},
          <time [attr.datetime]="e.requestedAt">{{ e.requestedAt | date: 'd MMM y HH:mm' }}</time
          >{{ e.skipped ? '. The invitation was no longer pending.' : '' }}
        </p>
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

  /** Only when email is enabled (IEM-10) and an email was requested for the invitation. */
  protected readonly email = computed(() => {
    const mail = this.invitation().lastEmail;
    if (!this.config.invitationEmails() || !mail) return null;
    const common = {
      requestedBy: mail.requestedBy.name,
      requestedAt: mail.requestedAt,
      skipped: mail.status === 'SKIPPED',
      at: mail.status === 'SENT' || mail.status === 'FAILED' ? mail.finishedAt : undefined,
    };
    switch (mail.status) {
      case 'QUEUED':
        return { ...common, line: 'Sending email…', icon: 'lucideLoaderCircle', failed: false };
      case 'SENT':
        return {
          ...common,
          line: 'Email sent',
          icon: 'lucideSend',
          failed: false,
        };
      case 'FAILED':
        return {
          ...common,
          line: 'Email failed',
          icon: 'lucideTriangleAlert',
          failed: true,
        };
      default:
        return { ...common, line: 'Email not sent', icon: 'lucideCircleMinus', failed: false };
    }
  });
}
