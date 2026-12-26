import { Signal, computed } from '@angular/core';
import { SORT_DIRECTION } from '../../core/api/models/sort-direction-array';
import { ListQuery } from './list-query';
import { Sort, SortColumn } from './sort';

/** The order of a list in the URL query, in `sort` and `direction`; a default is left out. */
export class UrlSort<K extends string> {
  private readonly query: ListQuery;
  private readonly fallback: Sort<K>;

  /** The order of the URL; an unknown value is read as the default. */
  readonly sort: Signal<Sort<K>>;

  constructor(query: ListQuery, columns: readonly SortColumn<K>[], fallback: Sort<K>) {
    this.query = query;
    this.fallback = fallback;
    const keys = columns.map((column) => column.key);
    const by = query.oneOf('sort', keys, fallback.by);
    const direction = query.oneOf('direction', SORT_DIRECTION, fallback.direction);
    this.sort = computed(() => ({ by: by(), direction: direction() }));
  }

  /** Writes the order and returns to the first page. */
  set({ by, direction }: Sort<K>): void {
    this.query.set({
      sort: by === this.fallback.by ? null : by,
      direction: direction === this.fallback.direction ? null : direction,
    });
  }
}
