import { DestroyRef, Signal, WritableSignal, inject, signal } from '@angular/core';
import { ListQuery } from './list-query';

const DELAY = 300;

export interface UrlSearchOptions {
  /** The query parameter of the search text. */
  param?: string;
}

/** A search field kept in step with the URL: typing writes to the query after a delay. */
export class UrlSearch {
  private readonly query: ListQuery;
  private readonly param: string;
  private timer: ReturnType<typeof setTimeout> | undefined;
  /** The value this part wrote and the URL has not shown yet: the field already holds it. */
  private pushed: string | null = null;
  private pushes = 0;
  private seen: string;

  /** The text of the URL. */
  readonly q: Signal<string>;
  /** The text of the field: it follows the URL, except for a value this part pushed itself. */
  readonly text: WritableSignal<string>;

  constructor(query: ListQuery, options: UrlSearchOptions = {}) {
    this.query = query;
    this.param = options.param ?? 'q';
    this.q = query.text(this.param);
    this.seen = this.q();
    this.text = signal(this.seen);

    const destroyRef = inject(DestroyRef);
    destroyRef.onDestroy(() => clearTimeout(this.timer));
    const changes = query.changes.subscribe((params) => {
      const q = params.get(this.param) ?? '';
      if (q === this.seen) return;
      this.seen = q;
      if (q === this.pushed) {
        this.pushed = null;
      } else {
        // the URL changed from outside (Back, a link): a search still waiting would undo it
        clearTimeout(this.timer);
        this.text.set(q);
      }
    });
    destroyRef.onDestroy(() => changes.unsubscribe());
  }

  onInput(value: string): void {
    this.text.set(value);
    clearTimeout(this.timer);
    this.timer = setTimeout(() => {
      const q = value.trim() ? value : '';
      const push = ++this.pushes;
      this.pushed = q === this.seen ? null : q;
      // a navigation that ends without showing the value must not leave it behind, but only the
      // last push may clear it: an earlier, superseded navigation ends after the next push began
      void this.query.write({ [this.param]: q || null }).finally(() => {
        if (push === this.pushes) this.pushed = null;
      });
    }, DELAY);
  }

  /** Empties the field and drops a search that is still waiting; call it when the filters are cleared. */
  clear(): void {
    clearTimeout(this.timer);
    this.pushed = null;
    this.text.set('');
  }
}
