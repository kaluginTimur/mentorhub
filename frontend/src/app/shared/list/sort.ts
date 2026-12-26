import { SortDirection } from '../../core/api/models/sort-direction';

export interface Sort<K extends string = string> {
  by: K;
  direction: SortDirection;
}

export interface SortColumn<K extends string = string> {
  key: K;
  label: string;
  /** The direction the first press on the column gives. */
  first: SortDirection;
  /** What each direction is called where there is no header to press. */
  options: Record<SortDirection, string>;
}

/** The order after a press on a column: the same column turns, another one starts at its own side. */
export function pressedSort<K extends string>(sort: Sort<K>, column: SortColumn<K>): Sort<K> {
  if (sort.by !== column.key) {
    return { by: column.key, direction: column.first };
  }
  return { by: column.key, direction: sort.direction === 'ASC' ? 'DESC' : 'ASC' };
}

/** The `aria-sort` of a column's header cell. */
export function ariaSortOf<K extends string>(
  sort: Sort<K>,
  key: K,
): 'ascending' | 'descending' | null {
  if (sort.by !== key) {
    return null;
  }
  return sort.direction === 'ASC' ? 'ascending' : 'descending';
}
