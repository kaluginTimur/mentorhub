import { Component, input } from '@angular/core';

/** An indeterminate loading bar; `label` is its accessible name. */
@Component({
  selector: 'app-progress-bar',
  host: {
    role: 'progressbar',
    class: 'block h-1 w-full overflow-hidden rounded-full bg-mh-progress-track',
    '[attr.aria-label]': 'label()',
  },
  template: `<div class="animate-mh-indeterminate h-full w-1/3 rounded-full bg-primary"></div>`,
})
export class ProgressBar {
  readonly label = input.required<string>();
}
