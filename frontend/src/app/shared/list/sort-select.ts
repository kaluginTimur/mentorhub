import { Component, computed, input, output } from '@angular/core';
import { HlmLabel } from '@spartan-ng/helm/label';
import { HlmSelectImports } from '@spartan-ng/helm/select';

import { SortDirection } from '../../core/api/models/sort-direction';
import { Sort, SortColumn } from './sort';

/** The sorting of the column headers as one select, for widths where the headers are hidden. */
@Component({
  selector: 'app-sort-select',
  imports: [HlmLabel, HlmSelectImports],
  host: { class: 'flex flex-col gap-2.5' },
  template: `
    <label hlmLabel [for]="inputId()">Sort by</label>
    <hlm-select [value]="value()" [itemToString]="text" (valueChange)="choose($event)">
      <!-- The chevron under the pointer is below 3:1 on a card in the dark theme. -->
      <hlm-select-trigger
        [buttonId]="inputId()"
        class="w-full dark:hover:[&>ng-icon]:text-foreground"
      >
        <hlm-select-value />
      </hlm-select-trigger>
      <hlm-select-content *hlmSelectPortal>
        @for (option of options(); track option.value) {
          <hlm-select-item [value]="option.value">{{ option.label }}</hlm-select-item>
        }
      </hlm-select-content>
    </hlm-select>
  `,
})
export class SortSelect<K extends string> {
  readonly inputId = input.required<string>();
  readonly columns = input.required<readonly SortColumn<K>[]>();
  readonly sort = input.required<Sort<K>>();
  readonly sortChange = output<Sort<K>>();

  protected readonly options = computed(() =>
    this.columns().flatMap((column) => {
      const other: SortDirection = column.first === 'ASC' ? 'DESC' : 'ASC';
      return [column.first, other].map((direction) => ({
        value: `${column.key}:${direction}`,
        label: column.options[direction],
        sort: { by: column.key, direction },
      }));
    }),
  );
  protected readonly value = computed(() => `${this.sort().by}:${this.sort().direction}`);
  protected readonly text = (value: string): string =>
    this.options().find((option) => option.value === value)?.label ?? '';

  protected choose(value: unknown): void {
    const chosen = this.options().find((option) => option.value === value);
    if (chosen) {
      this.sortChange.emit(chosen.sort);
    }
  }
}
