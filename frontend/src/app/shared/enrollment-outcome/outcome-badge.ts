import { Component, computed, input } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCircleCheck, lucideCircleX, lucideLogOut } from '@ng-icons/lucide';
import { HlmBadge } from '@spartan-ng/helm/badge';
import { EnrollmentOutcome } from '../../core/api/models/enrollment-outcome';
import { OUTCOME_LABELS } from './outcome-labels';

const STYLES: Record<EnrollmentOutcome, { icon: string; classes: string }> = {
  GRADUATED: {
    icon: 'lucideCircleCheck',
    classes: 'border-transparent bg-mh-success-soft text-mh-success-soft-foreground',
  },
  EXPELLED: { icon: 'lucideCircleX', classes: 'border-destructive text-destructive' },
  WITHDRAWN: { icon: 'lucideLogOut', classes: 'border-input text-foreground' },
};

/** The outcome of an ended enrollment: the words carry the meaning, the icon and the color back them. */
@Component({
  selector: 'app-outcome-badge',
  imports: [HlmBadge, NgIcon],
  providers: [provideIcons({ lucideCircleCheck, lucideCircleX, lucideLogOut })],
  template: `
    <span hlmBadge variant="outline" [class]="style().classes">
      <ng-icon [name]="style().icon" aria-hidden="true" />
      {{ label() }}
    </span>
  `,
})
export class OutcomeBadge {
  readonly outcome = input.required<EnrollmentOutcome>();
  protected readonly style = computed(() => STYLES[this.outcome()]);
  protected readonly label = computed(() => OUTCOME_LABELS[this.outcome()]);
}
