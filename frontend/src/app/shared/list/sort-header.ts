import { Component, computed, input, output } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowDown, lucideArrowUp, lucideChevronsUpDown } from '@ng-icons/lucide';

import { pressedSort, Sort, SortColumn } from './sort';

/** The button of a sortable column's header; the `th` around it carries `aria-sort`. */
@Component({
  selector: 'app-sort-header',
  imports: [NgIcon],
  providers: [provideIcons({ lucideArrowDown, lucideArrowUp, lucideChevronsUpDown })],
  template: `
    <button
      type="button"
      class="-mx-1 -my-1 inline-flex min-h-6 items-center gap-1 rounded-sm px-1 tracking-wider whitespace-nowrap uppercase outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring"
      [class]="active() ? 'font-semibold text-foreground' : ''"
      (click)="press()"
    >
      {{ column().label }}
      <ng-icon [name]="icon()" size="14" class="shrink-0" aria-hidden="true" />
    </button>
  `,
})
export class SortHeader<K extends string> {
  readonly column = input.required<SortColumn<K>>();
  readonly sort = input.required<Sort<K>>();
  readonly sortChange = output<Sort<K>>();

  protected readonly active = computed(() => this.sort().by === this.column().key);
  protected readonly icon = computed(() => {
    if (!this.active()) {
      return 'lucideChevronsUpDown';
    }
    return this.sort().direction === 'asc' ? 'lucideArrowUp' : 'lucideArrowDown';
  });

  protected press(): void {
    this.sortChange.emit(pressedSort(this.sort(), this.column()));
  }
}
