import { Component, input, output } from '@angular/core';
import { HlmButton } from '@spartan-ng/helm/button';

/** A list whose search and filters match nothing; the screen keeps the frame and its spacing. */
@Component({
  selector: 'app-no-matches',
  imports: [HlmButton],
  host: { class: 'contents' },
  template: `
    <p>{{ message() }}</p>
    <button hlmBtn variant="outline" type="button" (click)="clearFilters.emit()">
      Clear filters
    </button>
  `,
})
export class NoMatches {
  readonly message = input.required<string>();
  readonly clearFilters = output<void>();
}
