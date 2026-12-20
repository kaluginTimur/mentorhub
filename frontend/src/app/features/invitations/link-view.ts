import { DatePipe } from '@angular/common';
import {
  Component,
  ElementRef,
  afterNextRender,
  computed,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCopy, lucideInfo } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmDialogFooter, HlmDialogHeader, HlmDialogTitle } from '@spartan-ng/helm/dialog';
import { HlmInput } from '@spartan-ng/helm/input';
import { HlmLabel } from '@spartan-ng/helm/label';
import { InvitationLink } from '../../core/api/models/invitation-link';
import { ToastService } from '../../shared/toast/toast.service';
import { Email } from '../../shared/email/email';

/** The content of a dialog that shows an invitation link: 'new' offers to copy it, 'copy' is the manual fallback. */
@Component({
  selector: 'app-link-view',
  imports: [
    Email,
    DatePipe,
    NgIcon,
    HlmDialogHeader,
    HlmDialogTitle,
    HlmDialogFooter,
    HlmButton,
    HlmInput,
    HlmLabel,
  ],
  providers: [provideIcons({ lucideCopy, lucideInfo })],
  template: `
    <div class="flex flex-col gap-5">
      <div hlmDialogHeader>
        <h2 hlmDialogTitle class="font-display text-lg font-semibold tracking-tight">
          Invitation link
        </h2>
      </div>

      <div class="space-y-4">
        @if (enrolledText(); as enrolled) {
          <p class="text-sm">{{ enrolled }}</p>
        }
        @if (reused()) {
          <p
            role="status"
            class="flex items-start gap-2 rounded-lg border border-border bg-mh-info-soft p-3 text-sm text-mh-info-soft-foreground"
          >
            <ng-icon name="lucideInfo" size="16" class="mt-0.5 shrink-0" aria-hidden="true" />
            <span
              >An invitation for this email already existed, so it was used instead of a new one.
              Its link has not changed and is now valid until
              {{ link().expiresAt | date: 'd MMM y' }}.</span
            >
          </p>
        }
        @if (mode() === 'new' && emailRequested()) {
          <p class="text-sm text-muted-foreground">
            An email with this link is on its way to
            <app-email [class.font-mono]="mono()" [value]="link().email" />. It expires on
            {{ link().expiresAt | date: 'd MMM y' }}. You can also copy the link, and copy it again
            from {{ again() }}.
          </p>
        } @else if (mode() === 'new') {
          <p class="text-sm text-muted-foreground">
            Send this link to
            <app-email [class.font-mono]="mono()" [value]="link().email" />. It expires on
            {{ link().expiresAt | date: 'd MMM y' }}. You can copy it again from {{ again() }}.
          </p>
        } @else {
          <p class="text-sm text-muted-foreground">
            Copy this link and send it to
            <app-email [class.font-mono]="mono()" [value]="link().email" />. It expires on
            {{ link().expiresAt | date: 'd MMM y' }}.
          </p>
        }

        <div class="flex flex-col gap-2.5">
          <label hlmLabel for="invitation-link-field">Invitation link</label>
          <div class="flex items-center gap-2">
            <input
              #field
              hlmInput
              id="invitation-link-field"
              readonly
              class="font-mono text-xs"
              [value]="link().link"
              (focus)="selectLink()"
            />
            @if (mode() === 'new') {
              <button
                hlmBtn
                variant="outline"
                type="button"
                aria-label="Copy invitation link"
                (click)="copy()"
              >
                <ng-icon name="lucideCopy" aria-hidden="true" />
                Copy link
              </button>
            }
          </div>
        </div>
      </div>

      <div hlmDialogFooter>
        <button hlmBtn type="button" (click)="done.emit()">Done</button>
      </div>
    </div>
  `,
})
export class LinkView {
  private readonly toast = inject(ToastService);
  private readonly field = viewChild.required<ElementRef<HTMLInputElement>>('field');

  constructor() {
    afterNextRender(() => {
      this.field().nativeElement.focus();
      this.selectLink();
    });
  }

  readonly link = input.required<InvitationLink>();
  readonly mode = input<'new' | 'copy'>('new');
  /** The invitation email was requested together with this link. */
  readonly emailRequested = input(false);
  /** Where the link can be copied again: the invitations page, or the enrollments list (ENR-19). */
  readonly wording = input<'invitations' | 'enrollments'>('invitations');
  /** A first line saying who was enrolled, for a new student. */
  readonly enrolledText = input<string | null>(null);
  /** An existing invitation was used for the new student (ENR-19.6). */
  readonly reused = input(false);
  readonly done = output();

  protected readonly mono = computed(() => this.wording() === 'enrollments');
  protected readonly again = computed(() =>
    this.wording() === 'enrollments'
      ? 'the enrollments list while the student has not signed in'
      : 'the invitations list while it is pending',
  );

  protected async copy(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.link().link);
      this.toast.show('Link copied', { duration: 5000, politeness: 'polite' });
    } catch {
      // no clipboard (insecure origin or permission refused): select the text to copy it by hand
      this.field().nativeElement.focus();
      this.selectLink();
    }
  }

  /** Selects the link for copying; the browser scrolls to the end of a selection, so the field is scrolled back to the origin. */
  protected selectLink(): void {
    const input = this.field().nativeElement;
    input.select();
    input.scrollLeft = 0;
  }
}
