import { Component, computed, inject, signal } from '@angular/core';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCircleAlert } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmCheckbox } from '@spartan-ng/helm/checkbox';
import {
  HlmDialogDescription,
  HlmDialogFooter,
  HlmDialogHeader,
  HlmDialogTitle,
} from '@spartan-ng/helm/dialog';
import { HlmInput } from '@spartan-ng/helm/input';
import { HlmLabel } from '@spartan-ng/helm/label';
import { CorrectedEnrolledStudent } from '../../core/api/models/corrected-enrolled-student';
import { InvitationLink } from '../../core/api/models/invitation-link';
import { ClientConfigService } from '../../core/client-config.service';
import { LinkView } from '../invitations/link-view';

export interface CorrectStudentInput {
  firstName: string;
  lastName: string;
  email: string;
  /** Null when the email choice is not offered. */
  sendEmail: boolean | null;
}

export interface CorrectStudentFieldError {
  field: 'firstName' | 'lastName' | 'email';
  message: string;
}

export interface CorrectStudentDialogData {
  studentName: string;
  firstName: string;
  lastName: string;
  email: string;
  /** The student has an open invitation: a changed email replaces it (ENR-21). */
  hasOpenInvitation: boolean;
  /** The open invitation has a latest email (IEM-9): the email choice starts on. */
  hadEmail: boolean;
  /**
   * Saves the correction. Resolves the response, true when the dialog may close (refused and
   * explained), false to stay open, or the message of a field.
   */
  correct: (
    input: CorrectStudentInput,
  ) => Promise<CorrectedEnrolledStudent | boolean | CorrectStudentFieldError>;
}

const EMAIL_LIMIT = 254;
const EMAIL_FORMAT = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Corrects the name and email of a student who has not signed in (ENR-21). */
@Component({
  selector: 'app-correct-student-dialog',
  imports: [
    HlmDialogHeader,
    HlmDialogTitle,
    HlmDialogDescription,
    HlmDialogFooter,
    HlmButton,
    HlmInput,
    HlmLabel,
    HlmCheckbox,
    LinkView,
    NgIcon,
  ],
  providers: [provideIcons({ lucideCircleAlert })],
  template: `
    @if (created(); as c) {
      <app-link-view
        [link]="linkOf(c)"
        wording="enrollments"
        [enrolledText]="'The student is corrected: ' + c.enrollment.student.name + '.'"
        [reused]="c.invitationReused ?? false"
        [emailRequested]="requested()"
        (done)="ref.close(true)"
      />
    } @else {
      <div class="flex flex-col gap-5">
        <div hlmDialogHeader>
          <h2
            hlmDialogTitle
            class="pe-10 font-display text-lg font-semibold tracking-tight break-words"
          >
            Correct student
          </h2>
          <p hlmDialogDescription>
            {{ data.studentName }} has not signed in yet, so the name and the email can still be
            corrected.
          </p>
        </div>

        <form novalidate (submit)="onSubmit($event)" class="space-y-4">
          <div class="grid gap-4 sm:grid-cols-2">
            <div class="flex flex-col gap-2.5">
              <label hlmLabel for="correct-first-name">First name</label>
              <input
                hlmInput
                id="correct-first-name"
                autocomplete="off"
                [forceInvalid]="!!firstNameError()"
                [value]="firstName()"
                [attr.aria-invalid]="firstNameError() ? 'true' : null"
                [attr.aria-describedby]="firstNameError() ? 'correct-first-name-error' : null"
                (input)="firstName.set($any($event.target).value); serverErrors.set({})"
              />
              @if (firstNameError(); as message) {
                <p
                  id="correct-first-name-error"
                  class="flex items-start gap-1.5 text-xs text-destructive"
                  role="alert"
                >
                  <ng-icon
                    name="lucideCircleAlert"
                    size="14"
                    class="mt-px shrink-0"
                    aria-hidden="true"
                  /><span>{{ message }}</span>
                </p>
              }
            </div>
            <div class="flex flex-col gap-2.5">
              <div class="flex items-baseline gap-1.5">
                <label hlmLabel for="correct-last-name">Last name</label>
                <span id="correct-last-name-hint" class="text-sm leading-none text-muted-foreground"
                  >(optional)</span
                >
              </div>
              <input
                hlmInput
                id="correct-last-name"
                autocomplete="off"
                [forceInvalid]="!!lastNameError()"
                [value]="lastName()"
                [attr.aria-invalid]="lastNameError() ? 'true' : null"
                [attr.aria-describedby]="
                  lastNameError()
                    ? 'correct-last-name-hint correct-last-name-error'
                    : 'correct-last-name-hint'
                "
                (input)="lastName.set($any($event.target).value); serverErrors.set({})"
              />
              @if (lastNameError(); as message) {
                <p
                  id="correct-last-name-error"
                  class="flex items-start gap-1.5 text-xs text-destructive"
                  role="alert"
                >
                  <ng-icon
                    name="lucideCircleAlert"
                    size="14"
                    class="mt-px shrink-0"
                    aria-hidden="true"
                  /><span>{{ message }}</span>
                </p>
              }
            </div>
          </div>
          <div class="flex flex-col gap-2.5">
            <label hlmLabel for="correct-email">Email</label>
            <input
              hlmInput
              id="correct-email"
              type="email"
              autocomplete="off"
              [forceInvalid]="!!emailError()"
              [value]="email()"
              [attr.aria-invalid]="emailError() ? 'true' : null"
              [attr.aria-describedby]="emailError() ? 'correct-email-error' : null"
              (input)="email.set($any($event.target).value); serverErrors.set({})"
            />
            @if (emailError(); as message) {
              <p
                id="correct-email-error"
                class="flex items-start gap-1.5 text-xs text-destructive"
                role="alert"
              >
                <ng-icon
                  name="lucideCircleAlert"
                  size="14"
                  class="mt-px shrink-0"
                  aria-hidden="true"
                /><span>{{ message }}</span>
              </p>
            } @else if (data.hasOpenInvitation && emailChanged()) {
              <p class="text-xs text-muted-foreground">
                The open invitation is closed and a new one is made for this email. You get its
                link.
              </p>
            }
          </div>
          @if (choiceShown()) {
            <div class="flex flex-col gap-1.5">
              <label
                hlmLabel
                for="correct-send-email"
                class="flex cursor-pointer items-center gap-2.5 font-normal"
              >
                <hlm-checkbox
                  inputId="correct-send-email"
                  [checked]="sendEmail()"
                  (checkedChange)="sendEmail.set($event)"
                />
                <span>Send the invitation email</span>
              </label>
              <p class="ps-7 text-xs text-muted-foreground">
                The email has the link to sign in. You also get the link to copy.
              </p>
            </div>
          }

          <div hlmDialogFooter>
            <button hlmBtn variant="outline" type="button" (click)="ref.close()">Cancel</button>
            <button hlmBtn type="submit" [disabled]="saving()">Save</button>
          </div>
        </form>
      </div>
    }
  `,
})
export class CorrectStudentDialog {
  protected readonly data = injectBrnDialogContext<CorrectStudentDialogData>();
  protected readonly ref = inject<BrnDialogRef<boolean>>(BrnDialogRef);
  private readonly emailEnabled = inject(ClientConfigService).invitationEmails();

  protected readonly firstName = signal(this.data.firstName);
  protected readonly lastName = signal(this.data.lastName);
  protected readonly email = signal(this.data.email);
  protected readonly sendEmail = signal(this.data.hadEmail);
  protected readonly serverErrors = signal<
    Partial<Record<CorrectStudentFieldError['field'], string>>
  >({});
  protected readonly saving = signal(false);
  private readonly submitted = signal(false);
  protected readonly created = signal<CorrectedEnrolledStudent | null>(null);
  protected readonly requested = signal(false);

  /** A change in capital letters only keeps the invitation (ENR-20). */
  protected readonly emailChanged = computed(
    () => this.email().trim().toLowerCase() !== this.data.email.toLowerCase(),
  );
  protected readonly choiceShown = computed(
    () => this.emailEnabled && this.data.hasOpenInvitation && this.emailChanged(),
  );

  protected readonly firstNameError = computed(() => {
    if (this.serverErrors().firstName) {
      return this.serverErrors().firstName;
    }
    return this.submitted() && this.firstName().trim() === '' ? 'Enter a first name' : '';
  });
  protected readonly lastNameError = computed(() => this.serverErrors().lastName ?? '');
  protected readonly emailError = computed(() => {
    if (this.serverErrors().email) {
      return this.serverErrors().email;
    }
    if (!this.submitted()) {
      return '';
    }
    const text = this.email().trim();
    if (text === '') {
      return 'Enter an email';
    }
    if (text.length > EMAIL_LIMIT) {
      return `Use at most ${EMAIL_LIMIT} characters`;
    }
    return EMAIL_FORMAT.test(text) ? '' : 'Enter a valid email address';
  });

  protected linkOf(c: CorrectedEnrolledStudent): InvitationLink {
    return { link: c.link ?? '', email: c.enrollment.student.email, expiresAt: c.expiresAt ?? '' };
  }

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    if (this.saving()) {
      return;
    }
    this.submitted.set(true);
    if (this.firstNameError() || this.lastNameError() || this.emailError()) {
      return;
    }
    const sendEmail = this.choiceShown() ? this.sendEmail() : null;
    this.saving.set(true);
    try {
      const result = await this.data.correct({
        firstName: this.firstName().trim(),
        lastName: this.lastName().trim(),
        email: this.email().trim(),
        sendEmail,
      });
      if (result === true) {
        this.ref.close(true);
      } else if (typeof result === 'object' && 'field' in result) {
        this.serverErrors.set({ [result.field]: result.message });
      } else if (typeof result === 'object') {
        if (result.link) {
          this.requested.set(sendEmail === true);
          this.created.set(result);
        } else {
          this.ref.close(true);
        }
      }
    } finally {
      this.saving.set(false);
    }
  }
}
