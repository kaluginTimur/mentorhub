import { Signal, computed, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Params, Router } from '@angular/router';

export interface ListQueryOptions {
  /** The query parameter of the page number; a screen inside another page names its own. */
  pageParam?: string;
}

/** The state of a list in the URL query: parameters, the page number, and writes that go back to the first page. */
export class ListQuery {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly pageParam: string;

  /** All query parameters, for a screen that remembers the whole query. */
  readonly params: Signal<ParamMap>;
  /** The same parameters as a stream, for a part that must see every change in order. */
  readonly changes: Observable<ParamMap>;
  /** The zero-based page number; a missing or invalid value is the first page. */
  readonly pageIndex: Signal<number>;

  constructor(options: ListQueryOptions = {}) {
    this.pageParam = options.pageParam ?? 'page';
    this.changes = this.route.queryParamMap;
    this.params = toSignal(this.route.queryParamMap, {
      initialValue: this.route.snapshot.queryParamMap,
    });
    this.pageIndex = computed(() => {
      const value = Number(this.params().get(this.pageParam));
      return Number.isInteger(value) && value > 0 ? value : 0;
    });
  }

  /** The text of a parameter, '' when it is missing. */
  text(name: string): Signal<string> {
    return computed(() => this.params().get(name) ?? '');
  }

  /** The value of a parameter if it is one of `allowed`, else `fallback`. */
  oneOf<T extends string, F>(name: string, allowed: readonly T[], fallback: F): Signal<T | F> {
    return computed(() => {
      const value = this.params().get(name);
      return allowed.find((a) => a === value) ?? fallback;
    });
  }

  /** Sets parameters (null removes one) and returns to the first page. */
  set(values: Params): void {
    void this.write(values);
  }

  /** Like `set`, for a caller that must know when the navigation is over. */
  write(values: Params): Promise<boolean> {
    return this.navigate({ ...values, [this.pageParam]: null });
  }

  /** Removes the parameters and returns to the first page. */
  clear(...names: string[]): void {
    this.set(Object.fromEntries(names.map((n) => [n, null])));
  }

  setPage(pageIndex: number): void {
    void this.navigate({ [this.pageParam]: pageIndex || null });
  }

  private navigate(queryParams: Params): Promise<boolean> {
    return this.router.navigate([], {
      relativeTo: this.route,
      queryParams,
      queryParamsHandling: 'merge',
    });
  }
}
