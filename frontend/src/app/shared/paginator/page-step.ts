import { Directive, input, output } from '@angular/core';

/**
 * A Previous or Next button of a paged list. At the end of the list it is `aria-disabled`, not `disabled`:
 * the focus stays on it, so Enter again cannot reach another button. The classes give it the look of a
 * disabled one.
 */
@Directive({
  selector: 'button[appPageStep]',
  host: {
    class:
      'aria-disabled:pointer-events-none aria-disabled:active:bg-background dark:aria-disabled:active:bg-input/10',
    '[attr.aria-disabled]': "unavailable() ? 'true' : null",
    '(click)': 'press()',
  },
})
export class PageStep {
  readonly unavailable = input.required<boolean>({ alias: 'appPageStep' });
  readonly pageStep = output<void>();

  protected press(): void {
    if (!this.unavailable()) {
      this.pageStep.emit();
    }
  }
}
