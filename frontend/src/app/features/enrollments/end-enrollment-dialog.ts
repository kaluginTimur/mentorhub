import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
import { HlmButton } from '@spartan-ng/helm/button';
import {
  HlmDialogDescription,
  HlmDialogFooter,
  HlmDialogHeader,
  HlmDialogTitle,
} from '@spartan-ng/helm/dialog';
import { HlmLabel } from '@spartan-ng/helm/label';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { EnrollmentOutcome } from '../../core/api/models/enrollment-outcome';
import { ClientConfigService } from '../../core/client-config.service';
import { DateField, parseIsoDate } from '../../shared/date-field/date-field';
import { DATE_FORMAT } from '../../shared/date/date-format';
import { todayIn } from '../../shared/date/today';
import { OUTCOME_LABELS } from '../../shared/enrollment-outcome/outcome-labels';

export interface EndEnrollmentDialogData {
  studentName: string;
  trackName?: string;
  startDate: string;
  /**
   * Ends the enrollment. Resolves true when the dialog may close (done, or refused and explained),
   * false to stay open, or the server's messages for the fields.
   */
  end: (
    endDate: string,
    outcome: EnrollmentOutcome,
  ) => Promise<boolean | { endDate?: string; outcome?: string }>;
}

const OUTCOMES = Object.keys(OUTCOME_LABELS) as EnrollmentOutcome[];

/** The dialog that ends an enrollment with its end date and outcome (ENR-16). */
@Component({
  selector: 'app-end-enrollment-dialog',
  imports: [
    HlmDialogHeader,
    HlmDialogTitle,
    HlmDialogDescription,
    HlmDialogFooter,
    HlmButton,
    HlmLabel,
    HlmSelectImports,
    DateField,
    DatePipe,
  ],
  template: `
    <div class="flex flex-col gap-5">
      <div hlmDialogHeader>
        <h2
          hlmDialogTitle
          class="pe-10 font-display text-lg font-semibold tracking-tight break-words"
        >
          End the enrollment of {{ data.studentName }}?
        </h2>
        <p hlmDialogDescription>
          @if (data.trackName) {
            {{ data.trackName }}, started
          } @else {
            Started
          }
          {{ data.startDate | date: dateFormat }}. The student keeps their place in the history and
          can be enrolled again.
        </p>
      </div>

      <form novalidate (submit)="onSubmit($event)" class="space-y-4">
        <div class="flex flex-col gap-2.5">
          <label hlmLabel for="end-enrollment-date">End date</label>
          <app-date-field
            inputId="end-enrollment-date"
            calendarLabel="Choose the end date in a calendar"
            [invalid]="!!dateError()"
            [describedBy]="dateError() ? 'end-enrollment-date-error' : 'end-enrollment-date-hint'"
            [value]="endDate()"
            (valueChange)="endDate.set($event); serverDateError.set('')"
          />
          <div class="min-h-4">
            @if (dateError(); as message) {
              <p id="end-enrollment-date-error" class="text-xs text-destructive" role="alert">
                {{ message }}
              </p>
            } @else {
              <p id="end-enrollment-date-hint" class="text-xs text-muted-foreground">
                Today unless changed; not before the start date.
              </p>
            }
          </div>
        </div>

        <div class="flex flex-col gap-2.5">
          <label hlmLabel for="end-enrollment-outcome">Outcome</label>
          <hlm-select
            [value]="outcome()"
            [itemToString]="outcomeLabel"
            (valueChange)="setOutcome($event)"
          >
            <hlm-select-trigger
              buttonId="end-enrollment-outcome"
              class="w-full"
              [forceInvalid]="!!outcomeError()"
              [attr.aria-invalid]="outcomeError() ? 'true' : null"
              [attr.aria-describedby]="outcomeError() ? 'end-enrollment-outcome-error' : null"
            >
              <hlm-select-value placeholder="Choose an outcome" />
            </hlm-select-trigger>
            <hlm-select-content *hlmSelectPortal>
              @for (o of outcomes; track o) {
                <hlm-select-item [value]="o">{{ labels[o] }}</hlm-select-item>
              }
            </hlm-select-content>
          </hlm-select>
          <div class="min-h-4">
            @if (outcomeError(); as message) {
              <p id="end-enrollment-outcome-error" class="text-xs text-destructive" role="alert">
                {{ message }}
              </p>
            }
          </div>
        </div>

        <div hlmDialogFooter>
          <button hlmBtn variant="outline" type="button" (click)="ref.close()">Cancel</button>
          <button hlmBtn type="submit" [disabled]="saving()">End enrollment</button>
        </div>
      </form>
    </div>
  `,
})
export class EndEnrollmentDialog {
  protected readonly data = injectBrnDialogContext<EndEnrollmentDialogData>();
  protected readonly ref = inject<BrnDialogRef<boolean>>(BrnDialogRef);

  protected readonly dateFormat = DATE_FORMAT;
  protected readonly outcomes = OUTCOMES;
  protected readonly labels = OUTCOME_LABELS;
  protected readonly outcomeLabel = (o: string) => OUTCOME_LABELS[o as EnrollmentOutcome] ?? o;

  protected readonly endDate = signal(todayIn(inject(ClientConfigService).timeZone()));
  protected readonly outcome = signal<EnrollmentOutcome | ''>('');
  protected readonly saving = signal(false);
  private readonly submitted = signal(false);
  protected readonly serverDateError = signal('');
  private readonly serverOutcomeError = signal('');

  private readonly picked = computed(() => parseIsoDate(this.endDate()));
  protected readonly dateError = computed(() => {
    if (this.serverDateError()) {
      return this.serverDateError();
    }
    return this.submitted() && this.picked() === undefined ? 'Choose an end date' : '';
  });
  protected readonly outcomeError = computed(() => {
    if (this.serverOutcomeError()) {
      return this.serverOutcomeError();
    }
    return this.submitted() && this.outcome() === '' ? 'Choose an outcome' : '';
  });

  protected setOutcome(value: string | null | undefined): void {
    this.outcome.set((value as EnrollmentOutcome | null | undefined) ?? '');
    this.serverOutcomeError.set('');
  }

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    if (this.saving()) {
      return;
    }
    this.submitted.set(true);
    const outcome = this.outcome();
    if (outcome === '' || this.picked() === undefined) {
      return;
    }
    this.saving.set(true);
    try {
      const result = await this.data.end(this.endDate().trim(), outcome);
      if (result === true) {
        this.ref.close(true);
      } else if (typeof result === 'object') {
        this.serverDateError.set(result.endDate ?? '');
        this.serverOutcomeError.set(result.outcome ?? '');
      }
    } finally {
      this.saving.set(false);
    }
  }
}
