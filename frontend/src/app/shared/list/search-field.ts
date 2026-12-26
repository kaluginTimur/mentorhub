import { Component, ElementRef, input, output, viewChild } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideSearch } from '@ng-icons/lucide';
import { HlmInput } from '@spartan-ng/helm/input';
import { HlmLabel } from '@spartan-ng/helm/label';

/** A labelled search input with a magnifier; the screen places it with classes on the element. */
@Component({
  selector: 'app-search-field',
  imports: [NgIcon, HlmInput, HlmLabel],
  providers: [provideIcons({ lucideSearch })],
  host: { class: 'flex flex-col gap-2.5' },
  template: `
    <label hlmLabel [for]="inputId()">{{ label() }}</label>
    <div class="relative">
      <ng-icon
        name="lucideSearch"
        class="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground"
        aria-hidden="true"
      />
      <input
        #field
        hlmInput
        [id]="inputId()"
        type="search"
        autocomplete="off"
        class="pl-8"
        [attr.maxlength]="maxLength()"
        [value]="value()"
        (input)="valueChange.emit($any($event.target).value)"
      />
    </div>
  `,
})
export class SearchField {
  readonly inputId = input.required<string>();
  readonly label = input.required<string>();
  readonly value = input.required<string>();
  readonly maxLength = input<number>();
  readonly valueChange = output<string>();

  private readonly field = viewChild.required<ElementRef<HTMLInputElement>>('field');

  focus(): void {
    this.field().nativeElement.focus();
  }
}
