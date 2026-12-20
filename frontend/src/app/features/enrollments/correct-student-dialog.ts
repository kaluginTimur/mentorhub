import { Component, computed, inject, signal } from '@angular/core';
import { FieldTree, FormField, form, submit, validate } from '@angular/forms/signals';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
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
import { emailFormatMessage } from '../../shared/email/email-format';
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
    FormField,
    LinkView,
  ],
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
                [formField]="correctionForm.firstName"
                [forceInvalid]="shown(correctionForm.firstName)"
                [attr.aria-invalid]="shown(correctionForm.firstName) ? 'true' : null"
                [attr.aria-describedby]="
                  shown(correctionForm.firstName) ? 'correct-first-name-error' : null
                "
              />
              @if (shown(correctionForm.firstName)) {
                <div
                  id="correct-first-name-error"
                  class="space-y-0.5 text-xs text-destructive"
                  role="alert"
                >
                  @for (error of correctionForm.firstName().errors(); track error.message) {
                    <p>{{ error.message }}</p>
                  }
                </div>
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
                [formField]="correctionForm.lastName"
                [forceInvalid]="shown(correctionForm.lastName)"
                [attr.aria-invalid]="shown(correctionForm.lastName) ? 'true' : null"
                [attr.aria-describedby]="
                  shown(correctionForm.lastName)
                    ? 'correct-last-name-hint correct-last-name-error'
                    : 'correct-last-name-hint'
                "
              />
              @if (shown(correctionForm.lastName)) {
                <div
                  id="correct-last-name-error"
                  class="space-y-0.5 text-xs text-destructive"
                  role="alert"
                >
                  @for (error of correctionForm.lastName().errors(); track error.message) {
                    <p>{{ error.message }}</p>
                  }
                </div>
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
              [formField]="correctionForm.email"
              [forceInvalid]="shown(correctionForm.email)"
              [attr.aria-invalid]="shown(correctionForm.email) ? 'true' : null"
              [attr.aria-describedby]="shown(correctionForm.email) ? 'correct-email-error' : null"
            />
            @if (shown(correctionForm.email)) {
              <div
                id="correct-email-error"
                class="space-y-0.5 text-xs text-destructive"
                role="alert"
              >
                @for (error of correctionForm.email().errors(); track error.message) {
                  <p>{{ error.message }}</p>
                }
              </div>
            } @else if (data.hasOpenInvitation && emailChanged()) {
              <p class="text-xs text-muted-foreground">
                The open invitation is closed and you get an invitation link for the new email.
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

  private readonly model = signal({
    firstName: this.data.firstName,
    lastName: this.data.lastName,
    email: this.data.email,
  });
  protected readonly correctionForm = form(this.model, (path) => {
    validate(path.firstName, ({ value }) =>
      value().trim() === '' ? { kind: 'required', message: 'Enter a first name' } : undefined,
    );
    validate(path.email, ({ value }) => {
      const text = value().trim();
      if (text === '') {
        return { kind: 'required', message: 'Enter an email' };
      }
      const message = emailFormatMessage(text);
      return message ? { kind: 'email', message } : undefined;
    });
  });
  protected readonly sendEmail = signal(this.data.hadEmail);
  protected readonly saving = signal(false);
  protected readonly created = signal<CorrectedEnrolledStudent | null>(null);
  protected readonly requested = signal(false);

  /** A change in capital letters only keeps the invitation (ENR-20). */
  protected readonly emailChanged = computed(
    () => this.model().email.trim().toLowerCase() !== this.data.email.toLowerCase(),
  );
  protected readonly choiceShown = computed(
    () => this.emailEnabled && this.data.hasOpenInvitation && this.emailChanged(),
  );

  protected shown(field: FieldTree<string>): boolean {
    return field().touched() && field().errors().length > 0;
  }

  protected linkOf(c: CorrectedEnrolledStudent): InvitationLink {
    return { link: c.link ?? '', email: c.enrollment.student.email, expiresAt: c.expiresAt ?? '' };
  }

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    if (this.saving()) {
      return;
    }
    this.saving.set(true);
    try {
      await submit(this.correctionForm, async (field) => {
        const { firstName, lastName, email } = field().value();
        const sendEmail = this.choiceShown() ? this.sendEmail() : null;
        const result = await this.data.correct({
          firstName: firstName.trim(),
          lastName: lastName.trim(),
          email: email.trim(),
          sendEmail,
        });
        if (result === true) {
          this.ref.close(true);
        } else if (typeof result === 'object' && 'field' in result) {
          return [{ fieldTree: field[result.field], kind: 'server', message: result.message }];
        } else if (typeof result === 'object') {
          if (result.link) {
            this.requested.set(sendEmail === true);
            this.created.set(result);
          } else {
            this.ref.close(true);
          }
        }
        return undefined;
      });
    } finally {
      this.saving.set(false);
    }
  }
}
