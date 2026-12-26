import { Location } from '@angular/common';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ListQuery } from './list-query';
import { UrlSearch } from './url-search';

@Component({
  template: `<input [value]="search.text()" (input)="search.onInput($any($event.target).value)" />`,
})
class Host {
  readonly query = new ListQuery();
  readonly search = new UrlSearch(this.query);
  clear(): void {
    this.search.clear();
    this.query.clear('q', 'status');
  }
}

describe('UrlSearch', () => {
  let harness: RouterTestingHarness;
  let host: Host;
  let input: HTMLInputElement;
  const router = () => TestBed.inject(Router);
  const settle = async () => {
    await vi.advanceTimersByTimeAsync(400);
    harness.detectChanges();
  };
  const type = async (value: string, wait = 400) => {
    input.value = value;
    input.dispatchEvent(new Event('input'));
    await vi.advanceTimersByTimeAsync(wait);
    harness.detectChanges();
  };
  const move = async (direction: 'back' | 'forward') => {
    const location = TestBed.inject(Location);
    if (direction === 'back') location.back();
    else location.forward();
    await vi.advanceTimersByTimeAsync(50);
    harness.detectChanges();
  };

  const gates: (() => void)[] = [];
  let gated = false;

  async function open(url = '/list') {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          {
            path: 'list',
            component: Host,
            runGuardsAndResolvers: 'always',
            canActivate: [
              () =>
                gated ? new Promise<boolean>((resolve) => gates.push(() => resolve(true))) : true,
            ],
          },
        ]),
      ],
    });
    harness = await RouterTestingHarness.create();
    // the harness does not start the listener that turns Back and Forward into navigations
    router().setUpLocationChangeListener();
    host = await harness.navigateByUrl(url, Host);
    harness.detectChanges();
    input = harness.routeNativeElement!.querySelector('input') as HTMLInputElement;
  }

  beforeEach(() => {
    vi.useFakeTimers();
    gates.length = 0;
    gated = false;
  });
  afterEach(() => vi.useRealTimers());

  it('writes the search to the URL after the delay and returns to the first page', async () => {
    await open('/list?page=2&status=A');
    await type('iv', 200);
    await type('ivan', 299);
    expect(router().url).toBe('/list?page=2&status=A');
    await type('ivan', 1);
    await settle();
    expect(router().url).toBe('/list?status=A&q=ivan');
  });

  it('takes the text from the URL, and removes the parameter for blank text', async () => {
    await open('/list?q=ann');
    expect(input.value).toBe('ann');
    await type('   ');
    expect(router().url).toBe('/list');
  });

  it('keeps a trailing space while typing', async () => {
    await open();
    await type('Anna ');
    expect(router().url).toBe('/list?q=Anna%20');
    expect(input.value).toBe('Anna ');
  });

  it('keeps characters typed while the navigation is applied', async () => {
    await open();
    const navigate = router().navigate.bind(router());
    let typed = false;
    vi.spyOn(router(), 'navigate').mockImplementation((...args) => {
      const result = navigate(...args);
      if (!typed) {
        typed = true;
        input.value = 'ab';
        input.dispatchEvent(new Event('input'));
        harness.detectChanges();
      }
      return result;
    });
    await type('a');
    expect(router().url).toBe('/list?q=a');
    expect(input.value).toBe('ab');
    await settle();
    expect(router().url).toBe('/list?q=ab');
  });

  it('shows another search after Back', async () => {
    await open('/list?q=one');
    await router().navigateByUrl('/list?q=two');
    harness.detectChanges();
    expect(input.value).toBe('two');
    await move('back');
    expect(input.value).toBe('one');
  });

  it('shows the URL text after Back and Forward over a search typed here', async () => {
    await open();
    await type('ab');
    expect(router().url).toBe('/list?q=ab');
    await move('back');
    expect(input.value).toBe('');
    await move('forward');
    expect(router().url).toBe('/list?q=ab');
    expect(input.value).toBe('ab');
  });

  it('shows the URL text after Back and Forward when the pushed value equalled the URL', async () => {
    await open();
    await type('a');
    await type('ab', 100);
    await type('a');
    expect(router().url).toBe('/list?q=a');
    await move('back');
    expect(input.value).toBe('');
    await move('forward');
    expect(input.value).toBe('a');
  });

  it('empties the field and drops the pending search when cleared before the URL has one', async () => {
    await open('/list?status=A');
    await type('late', 100);
    host.clear();
    await settle();
    expect(input.value).toBe('');
    expect(router().url).toBe('/list');
  });

  it('empties the field when cleared while the URL has a search', async () => {
    await open('/list?q=ann&status=A');
    host.clear();
    await settle();
    expect(input.value).toBe('');
    expect(router().url).toBe('/list');
  });

  it('keeps the typed text when an earlier slow navigation is superseded by a push', async () => {
    await open();
    gated = true;
    await type('a', 300);
    await type('ab', 300);
    // the first navigation was replaced by the second, which waits for its guard
    expect(gates).toHaveLength(2);
    await type('abc', 0);
    gates[1]();
    await vi.advanceTimersByTimeAsync(50);
    harness.detectChanges();
    expect(router().url).toBe('/list?q=ab');
    expect(input.value).toBe('abc');
    gated = false;
    await settle();
    expect(router().url).toBe('/list?q=abc');
    expect(input.value).toBe('abc');
  });

  it('drops a waiting search when Back changes the URL text', async () => {
    await open();
    await router().navigateByUrl('/list?q=one');
    harness.detectChanges();
    await type('onex', 100);
    await move('back');
    expect(router().url).toBe('/list');
    expect(input.value).toBe('');
    await settle();
    expect(router().url).toBe('/list');
    expect(input.value).toBe('');
  });
});
