import { WritableSignal, linkedSignal } from '@angular/core';

/** The last loaded value of a resource: it stays while the next one loads, and may be changed in place. */
export function keepPrevious<T>(resource: {
  hasValue(): boolean;
  value(): T | undefined;
}): WritableSignal<T | undefined> {
  return linkedSignal<T | undefined, T | undefined>({
    source: () => (resource.hasValue() ? resource.value() : undefined),
    computation: (value, previous) => value ?? previous?.value,
  });
}
