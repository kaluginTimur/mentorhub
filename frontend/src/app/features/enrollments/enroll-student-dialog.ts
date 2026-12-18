import { ProgressBar } from '../../shared/progress-bar/progress-bar';
import {
  Component,
  DestroyRef,
  ElementRef,
  PendingTasks,
  Injector,
  afterNextRender,
  computed,
  inject,
  linkedSignal,
  resource,
  signal,
} from '@angular/core';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
import type { BrnOverlayState } from '@spartan-ng/brain/overlay';
import { HlmAutocompleteImports } from '@spartan-ng/helm/autocomplete';
import { HlmButton } from '@spartan-ng/helm/button';
import {
  HlmDialogDescription,
  HlmDialogFooter,
  HlmDialogHeader,
  HlmDialogTitle,
} from '@spartan-ng/helm/dialog';
import { HlmInput } from '@spartan-ng/helm/input';
import { HlmLabel } from '@spartan-ng/helm/label';
import { Cohort } from '../../core/api/models/cohort';
import { EnrollmentCandidate } from '../../core/api/models/enrollment-candidate';
import { EnrollmentCandidatePage } from '../../core/api/models/enrollment-candidate-page';
import { DateField, parseIsoDate } from '../../shared/date-field/date-field';
import { ClientConfigService } from '../../core/client-config.service';
import { DATE_FORMAT } from '../../shared/date/date-format';
import { todayIn } from '../../shared/date/today';
import { Email } from '../../shared/email/email';
import { DatePipe } from '@angular/common';
import { AssignmentMark } from '../tracks/assignment-mark';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCircleAlert } from '@ng-icons/lucide';
import { HlmCheckbox } from '@spartan-ng/helm/checkbox';
import { InvitationLink } from '../../core/api/models/invitation-link';
import { NewStudentEnrollment } from '../../core/api/models/new-student-enrollment';
import { LinkView } from '../invitations/link-view';

export const CANDIDATE_SEARCH_LIMIT = 100;
const SEARCH_DELAY = 300;

export interface EnrollStudentDialogData {
  /** Resolves null when the track refused and the page explained it; the dialog then closes. */
  load: (q: string) => Promise<EnrollmentCandidatePage | null>;
  /**
   * Enrolls the student. Resolves true when the dialog may close (done, or refused and explained),
   * false to stay open, or a message to show under the start date field.
   */
  enroll: (
    studentId: string,
    startDate: string,
    cohortId: string | null,
  ) => Promise<boolean | string>;
  /** The cohorts of the track, newest start first (ENR-7); none when the track has none. */
  cohorts?: Cohort[];
  /** The name of the track, for the link view after a new student. */
  trackName?: string;
  /**
   * Enrolls a new student (ENR-19). Resolves the created enrollment (the dialog then shows the link),
   * true when the dialog may close (refused and explained), false to stay open, or the message of a field.
   */
  enrollNew?: (
    input: NewStudentInput,
  ) => Promise<NewStudentEnrollment | boolean | NewStudentFieldError>;
}

export interface NewStudentInput {
  firstName: string;
  lastName: string | null;
  email: string;
  startDate: string;
  cohortId: string | null;
  /** Null when email is not enabled. */
  sendEmail: boolean | null;
}

export interface NewStudentFieldError {
  field: 'firstName' | 'lastName' | 'email' | 'startDate';
  message: string;
}

const EMAIL_LIMIT = 254;
const EMAIL_FORMAT = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** The dialog that enrolls a candidate on a track (ENR-7). */
@Component({
  selector: 'app-enroll-student-dialog',
  imports: [
    ProgressBar,
    HlmDialogHeader,
    HlmDialogTitle,
    HlmDialogDescription,
    HlmDialogFooter,
    HlmButton,
    HlmInput,
    HlmAutocompleteImports,
    Email,
    HlmLabel,
    DateField,
    DatePipe,
    AssignmentMark,
    HlmCheckbox,
    LinkView,
    NgIcon,
  ],
  providers: [provideIcons({ lucideCircleAlert })],
  template: `
    @if (created(); as c) {
      <app-link-view
        [link]="c.link"
        wording="enrollments"
        [enrolledText]="c.text"
        [reused]="c.reused"
        [emailRequested]="c.emailRequested"
        (done)="ref.close(true)"
      />
    } @else {
      <div class="flex flex-col gap-5">
        <div hlmDialogHeader>
          <h2
            hlmDialogTitle
            class="pe-10 font-display text-lg font-semibold tracking-tight break-words"
          >
            Enroll a student
          </h2>
          <p hlmDialogDescription>
            @if (mode() === 'new') {
              The student is created now and signs in later through the invitation.
            } @else {
              Only active users with the student role and no active enrollment can be enrolled.
            }
          </p>
        </div>

        <form novalidate (submit)="onSubmit($event)" class="space-y-4">
          <div class="flex flex-col gap-2.5">
            <span id="enroll-who" class="text-sm leading-none font-medium">Who to enroll</span>
            <div
              role="radiogroup"
              aria-labelledby="enroll-who"
              class="grid grid-cols-2 gap-1.5 rounded-lg border border-border bg-muted p-1"
            >
              @for (option of modes; track option.value) {
                <label
                  class="flex min-h-11 cursor-pointer items-center gap-1.5 rounded-md border border-transparent px-2 py-1.5 sm:gap-2 sm:px-2.5 text-sm font-medium has-checked:border-mh-link has-checked:bg-background has-checked:font-bold has-focus-visible:ring-2 has-focus-visible:ring-ring sm:min-h-9"
                >
                  <input
                    type="radio"
                    name="enroll-mode"
                    class="peer sr-only"
                    [value]="option.value"
                    [checked]="mode() === option.value"
                    (change)="setMode(option.value)"
                  />
                  <span
                    aria-hidden="true"
                    class="size-4 shrink-0 rounded-full border-[1.5px] border-input peer-checked:border-mh-link peer-checked:bg-mh-link peer-checked:shadow-[inset_0_0_0_3px_var(--background)]"
                  ></span>
                  <span>{{ option.label }}</span>
                </label>
              }
            </div>
          </div>

          @if (mode() === 'new') {
            <div class="grid gap-4 sm:grid-cols-2">
              <div class="flex flex-col gap-2.5">
                <label hlmLabel for="enroll-first-name">First name</label>
                <input
                  hlmInput
                  id="enroll-first-name"
                  [forceInvalid]="!!firstNameError()"
                  autocomplete="off"
                  [value]="firstName()"
                  [attr.aria-invalid]="firstNameError() ? 'true' : null"
                  [attr.aria-describedby]="firstNameError() ? 'enroll-first-name-error' : null"
                  (input)="firstName.set($any($event.target).value); serverErrors.set({})"
                />
                @if (firstNameError(); as message) {
                  <p
                    id="enroll-first-name-error"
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
                  <label hlmLabel for="enroll-last-name">Last name</label>
                  <span
                    id="enroll-last-name-hint"
                    class="text-sm leading-none text-muted-foreground"
                    >(optional)</span
                  >
                </div>
                <input
                  hlmInput
                  id="enroll-last-name"
                  [forceInvalid]="!!lastNameError()"
                  autocomplete="off"
                  [attr.aria-invalid]="lastNameError() ? 'true' : null"
                  [attr.aria-describedby]="
                    lastNameError()
                      ? 'enroll-last-name-hint enroll-last-name-error'
                      : 'enroll-last-name-hint'
                  "
                  [value]="lastName()"
                  (input)="lastName.set($any($event.target).value); serverErrors.set({})"
                />
                @if (lastNameError(); as message) {
                  <p
                    id="enroll-last-name-error"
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
              <label hlmLabel for="enroll-email">Email</label>
              <input
                hlmInput
                id="enroll-email"
                [forceInvalid]="!!emailError()"
                type="email"
                autocomplete="off"
                [value]="email()"
                [attr.aria-invalid]="emailError() ? 'true' : null"
                [attr.aria-describedby]="emailError() ? 'enroll-email-error' : 'enroll-email-hint'"
                (input)="email.set($any($event.target).value); serverErrors.set({})"
              />
              @if (emailError(); as message) {
                <p
                  id="enroll-email-error"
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
              } @else {
                <p id="enroll-email-hint" class="text-xs text-muted-foreground">
                  @if (emailEnabled) {
                    The student signs in with this address.
                  } @else {
                    No email is sent from MentorHub. After enrolling you get a link to pass on to
                    the student.
                  }
                </p>
              }
            </div>
            @if (emailEnabled) {
              <div class="flex flex-col gap-1.5">
                <label
                  hlmLabel
                  for="enroll-send-email"
                  class="flex cursor-pointer items-center gap-2.5 font-normal"
                >
                  <hlm-checkbox
                    inputId="enroll-send-email"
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
          } @else {
            <div class="flex flex-col gap-2.5">
              <label hlmLabel for="enroll-student-search">Student</label>
              <hlm-autocomplete
                [value]="selected()"
                [itemToString]="candidateName"
                [isItemEqualToValue]="sameCandidate"
                [state]="panelState()"
                (stateChanged)="panelState.set($event)"
                (valueChange)="onChoose($event)"
                (searchChange)="onSearch($event)"
              >
                <hlm-autocomplete-input
                  inputId="enroll-student-search"
                  placeholder="Search by name or email"
                  showClear
                  (click)="panelState.set('open')"
                  [aria-invalid]="missing() ? true : undefined"
                  [attr.aria-describedby]="
                    missing() ? 'enroll-student-error' : 'enroll-student-chosen'
                  "
                />
                <ng-template hlmAutocompletePortal>
                  <hlm-autocomplete-content>
                    @if (loaded(); as page) {
                      <div hlmAutocompleteList class="max-h-56">
                        @for (c of page.items; track c.id) {
                          <hlm-autocomplete-item [value]="c" class="items-start">
                            <span class="flex min-w-0 flex-col">
                              <span class="flex flex-wrap items-center gap-1.5">
                                <span class="font-medium break-words">{{ c.name }}</span>
                                @if (c.disabled) {
                                  <app-assignment-mark label="Disabled" />
                                }
                                @if (!c.studentRole) {
                                  <app-assignment-mark label="No student role" />
                                }
                              </span>
                              <span class="font-mono text-xs text-muted-foreground"
                                ><app-email [value]="c.email"
                              /></span>
                            </span>
                          </hlm-autocomplete-item>
                        }
                      </div>
                      <div hlmAutocompleteEmpty>No student matches the search.</div>
                      @if (page.totalItems > page.items.length) {
                        <p class="border-t border-border px-3 py-2 text-xs text-muted-foreground">
                          Showing {{ page.items.length }} of {{ page.totalItems }}. Type to narrow
                          the search.
                        </p>
                      }
                    }
                  </hlm-autocomplete-content>
                </ng-template>
              </hlm-autocomplete>

              <div class="h-1">
                @if (candidates.isLoading()) {
                  <app-progress-bar label="Loading students" />
                }
              </div>

              @if (failed()) {
                <div class="flex flex-wrap items-center gap-3">
                  <p role="alert" class="text-sm text-destructive">Could not load the students.</p>
                  <button
                    hlmBtn
                    variant="outline"
                    size="sm"
                    type="button"
                    (click)="candidates.reload()"
                  >
                    Retry
                  </button>
                </div>
              }

              <!-- One line is reserved for the chosen student or the error, so the dialog keeps its size. -->
              <div class="min-h-4">
                <p
                  id="enroll-student-chosen"
                  class="text-xs text-muted-foreground"
                  aria-live="polite"
                  [class.hidden]="missing()"
                >
                  @if (selected(); as s) {
                    Chosen:
                    <span class="font-mono text-foreground"><app-email [value]="s.email" /></span>
                  }
                </p>
                @if (missing()) {
                  <p id="enroll-student-error" class="text-xs text-destructive" role="alert">
                    Choose a student
                  </p>
                }
              </div>
            </div>
          }

          <div class="grid gap-4 sm:grid-cols-2">
            <div class="flex flex-col gap-2.5">
              <label hlmLabel for="enroll-cohort">Cohort</label>
              <select
                hlmInput
                id="enroll-cohort"
                data-testid="enroll-cohort"
                [disabled]="cohorts.length === 0"
                [attr.aria-describedby]="cohorts.length === 0 ? 'enroll-cohort-hint' : null"
                (change)="cohortId.set($any($event.target).value)"
              >
                <option value="" [selected]="cohortId() === ''">No cohort</option>
                @for (c of cohorts; track c.id) {
                  <option [value]="c.id" [selected]="cohortId() === c.id">
                    {{ c.name }} (starts {{ c.startDate | date: dateFormat }})
                  </option>
                }
              </select>
              <div [class.min-h-4]="existing()">
                @if (cohorts.length === 0) {
                  <p id="enroll-cohort-hint" class="text-xs text-muted-foreground">
                    This track has no cohorts yet.
                  </p>
                }
              </div>
            </div>
            <div class="flex flex-col gap-2.5">
              <label hlmLabel for="enroll-start-date">Start date</label>
              <app-date-field
                inputId="enroll-start-date"
                [invalid]="!!dateError()"
                [describedBy]="dateError() ? 'enroll-start-date-error' : undefined"
                [value]="startDate()"
                (valueChange)="startDate.set($event); serverDateError.set('')"
              />
              <div [class.min-h-4]="existing()">
                @if (dateError(); as message) {
                  <p id="enroll-start-date-error" class="text-xs text-destructive" role="alert">
                    {{ message }}
                  </p>
                }
              </div>
            </div>
          </div>

          <div hlmDialogFooter>
            <button hlmBtn variant="outline" type="button" (click)="ref.close()">Cancel</button>
            <button hlmBtn type="submit" [disabled]="saving()">Enroll</button>
          </div>
        </form>
      </div>
    }
  `,
})
export class EnrollStudentDialog {
  protected readonly data = injectBrnDialogContext<EnrollStudentDialogData>();
  protected readonly ref = inject<BrnDialogRef<boolean>>(BrnDialogRef);
  private readonly pending = inject(PendingTasks);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  private readonly injector = inject(Injector);
  protected readonly modes = [
    { value: 'existing', label: 'Existing student' },
    { value: 'new', label: 'New student' },
  ] as const;
  protected readonly mode = signal<'existing' | 'new'>('existing');
  protected readonly existing = computed(() => this.mode() === 'existing');
  protected readonly emailEnabled = inject(ClientConfigService).invitationEmails();
  protected readonly firstName = signal('');
  protected readonly lastName = signal('');
  protected readonly email = signal('');
  protected readonly sendEmail = signal(true);
  protected readonly serverErrors = signal<Partial<Record<NewStudentFieldError['field'], string>>>(
    {},
  );
  /** The link view that replaces the form after a new student is enrolled. */
  protected readonly created = signal<{
    link: InvitationLink;
    text: string;
    reused: boolean;
    emailRequested: boolean;
  } | null>(null);

  protected readonly panelState = signal<BrnOverlayState | null>(null);
  protected readonly candidateName = (c: EnrollmentCandidate) => c.name;
  protected readonly sameCandidate = (
    a: EnrollmentCandidate,
    b: EnrollmentCandidate | null | undefined,
  ) => a.id === b?.id;
  /** The search applied to the list, empty on open (the candidates load at once, the panel opens on a click): it follows the text 300 ms after typing stops. */
  protected readonly term = signal('');
  private searchTimer: ReturnType<typeof setTimeout> | undefined;
  private releaseSearch: (() => void) | undefined;

  protected readonly selected = signal<EnrollmentCandidate | null>(null);
  protected readonly cohorts = this.data.cohorts ?? [];
  protected readonly dateFormat = DATE_FORMAT;
  protected readonly cohortId = signal('');
  protected readonly startDate = signal(todayIn(inject(ClientConfigService).timeZone()));
  /** The typed text as a date for the calendar, or undefined while it is not a valid date. */
  protected readonly pickedDate = computed(() => parseIsoDate(this.startDate()));
  protected readonly saving = signal(false);
  private readonly submitted = signal(false);
  protected readonly serverDateError = signal('');

  protected readonly missing = computed(
    () => this.submitted() && this.mode() === 'existing' && this.selected() === null,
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
  protected readonly dateError = computed(() => {
    if (this.serverDateError()) {
      return this.serverDateError();
    }
    return this.submitted() && this.pickedDate() === undefined ? 'Choose a start date' : '';
  });

  protected readonly candidates = resource({
    params: () => this.term(),
    loader: async ({ params }): Promise<EnrollmentCandidatePage | null> => {
      const page = await this.data.load(params);
      if (page === null) {
        this.ref.close();
      }
      return page;
    },
  });
  protected readonly failed = computed(() => !!this.candidates.error());
  /** The last loaded page: it stays on screen while the next one loads. */
  protected readonly loaded = linkedSignal<
    EnrollmentCandidatePage | null | undefined,
    EnrollmentCandidatePage | null
  >({
    source: () => (this.candidates.hasValue() ? this.candidates.value() : undefined),
    computation: (page, previous) => page ?? previous?.value ?? null,
  });

  constructor() {
    // The candidates are requested on open, so the panel shows them at once.
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.searchTimer);
      this.releaseSearch?.();
    });
  }

  protected setMode(mode: 'existing' | 'new'): void {
    this.mode.set(mode);
    this.submitted.set(false);
    const target = mode === 'new' ? '#enroll-first-name' : '#enroll-student-search';
    afterNextRender(() => this.host.nativeElement.querySelector<HTMLElement>(target)?.focus(), {
      injector: this.injector,
    });
  }

  protected onSearch(value: string): void {
    // Typing after a choice drops the choice.
    if (this.selected() && value !== this.selected()?.name) {
      this.selected.set(null);
    }
    clearTimeout(this.searchTimer);
    this.releaseSearch ??= this.pending.add();
    this.searchTimer = setTimeout(() => {
      this.term.set(value.trim().slice(0, CANDIDATE_SEARCH_LIMIT));
      this.releaseSearch?.();
      this.releaseSearch = undefined;
    }, SEARCH_DELAY);
  }

  protected onChoose(candidate: EnrollmentCandidate | null | undefined): void {
    this.selected.set(candidate ?? null);
    if (!candidate) {
      this.panelState.set('open');
      // The clear button leaves the page when it is used: the focus returns to the field.
      this.host.nativeElement.querySelector<HTMLInputElement>('#enroll-student-search')?.focus();
    }
  }

  private async submitNew(): Promise<void> {
    if (this.firstNameError() || this.lastNameError() || this.emailError() || this.dateError()) {
      return;
    }
    const sendEmail = this.emailEnabled ? this.sendEmail() : null;
    this.saving.set(true);
    try {
      const result = await this.data.enrollNew?.({
        firstName: this.firstName().trim(),
        lastName: this.lastName().trim() || null,
        email: this.email().trim(),
        startDate: this.startDate().trim(),
        cohortId: this.cohortId() || null,
        sendEmail,
      });
      if (result === true) {
        this.ref.close(true);
      } else if (typeof result === 'object' && 'field' in result) {
        if (result.field === 'startDate') {
          this.serverDateError.set(result.message);
        } else {
          this.serverErrors.set({ [result.field]: result.message });
        }
      } else if (typeof result === 'object') {
        this.created.set({
          link: {
            link: result.link,
            email: result.enrollment.student.email,
            expiresAt: result.expiresAt,
          },
          text: `${result.enrollment.student.name} is enrolled on ${this.data.trackName ?? 'the track'}.`,
          reused: result.invitationReused,
          emailRequested: sendEmail === true,
        });
      }
    } finally {
      this.saving.set(false);
    }
  }

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    if (this.saving()) {
      return;
    }
    this.submitted.set(true);
    if (this.mode() === 'new') {
      await this.submitNew();
      return;
    }
    const student = this.selected();
    if (student === null || this.pickedDate() === undefined) {
      return;
    }
    this.saving.set(true);
    try {
      const result = await this.data.enroll(
        student.id,
        this.startDate().trim(),
        this.cohortId() || null,
      );
      if (result === true) {
        this.ref.close(true);
      } else if (typeof result === 'string') {
        this.serverDateError.set(result);
      }
    } finally {
      this.saving.set(false);
    }
  }
}
