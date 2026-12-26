import { resource, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { keepPrevious } from './keep-previous';

describe('keepPrevious', () => {
  it('keeps the last value while the next one loads, and after a failed load', async () => {
    const key = signal(1);
    let release!: (value: string) => void;
    const res = TestBed.runInInjectionContext(() =>
      resource({
        params: () => key(),
        loader: ({ params }) =>
          params === 1
            ? Promise.resolve('one')
            : params === 2
              ? new Promise<string>((resolve) => (release = resolve))
              : Promise.reject(new Error('down')),
      }),
    );
    const kept = TestBed.runInInjectionContext(() => keepPrevious(res));
    expect(kept()).toBeUndefined();
    await vi.waitFor(() => expect(kept()).toBe('one'));
    key.set(2);
    await vi.waitFor(() => expect(release).toBeTypeOf('function'));
    expect(kept()).toBe('one');
    release('two');
    await vi.waitFor(() => expect(kept()).toBe('two'));
    key.set(3);
    await vi.waitFor(() => expect(res.error()).toBeTruthy());
    expect(kept()).toBe('two');
  });

  it('can be changed in place', async () => {
    const res = TestBed.runInInjectionContext(() =>
      resource({ loader: () => Promise.resolve([1, 2]) }),
    );
    const kept = keepPrevious(res);
    await vi.waitFor(() => expect(kept()).toEqual([1, 2]));
    kept.update((items) => items?.map((i) => i * 10));
    expect(kept()).toEqual([10, 20]);
  });
});
