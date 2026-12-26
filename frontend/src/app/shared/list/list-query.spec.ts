import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ListQuery } from './list-query';

const MODES = ['A', 'B'] as const;

@Component({ selector: 'app-host', template: '' })
class Host {
  readonly query = new ListQuery();
  readonly mode = this.query.oneOf('mode', MODES, 'none' as const);
  readonly name = this.query.text('name');
}

@Component({ selector: 'app-nested-host', template: '' })
class NestedHost {
  readonly query = new ListQuery({ pageParam: 'innerPage' });
}

describe('ListQuery', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'list', component: Host },
          { path: 'nested', component: NestedHost },
        ]),
      ],
    }),
  );

  async function open<T>(url: string, type: new () => T) {
    const harness = await RouterTestingHarness.create();
    const host = await harness.navigateByUrl(url, type);
    const router = TestBed.inject(Router);
    const settled = async () => {
      await harness.fixture.whenStable();
      return router.url;
    };
    return { host, settled };
  }

  it.each([
    ['/list', 0],
    ['/list?page=3', 3],
    ['/list?page=-3', 0],
    ['/list?page=1.5', 0],
    ['/list?page=abc', 0],
  ])('reads the page of %s as %i', async (url, expected) => {
    const { host } = await open(url, Host);
    expect(host.query.pageIndex()).toBe(expected);
  });

  it('takes a value from the allowed set, and the text as it is', async () => {
    const { host } = await open('/list?mode=B&name=%20Ann%20', Host);
    expect(host.mode()).toBe('B');
    expect(host.name()).toBe(' Ann ');
  });

  it('falls back when the value is not allowed or missing', async () => {
    const { host } = await open('/list?mode=C', Host);
    expect(host.mode()).toBe('none');
    expect(host.name()).toBe('');
  });

  it('writes parameters and returns to the first page, keeping the other parameters', async () => {
    const { host, settled } = await open('/list?page=2&name=x', Host);
    host.query.set({ mode: 'A' });
    expect(await settled()).toBe('/list?name=x&mode=A');
    host.query.set({ mode: null });
    expect(await settled()).toBe('/list?name=x');
  });

  it('clears the named parameters and the page', async () => {
    const { host, settled } = await open('/list?mode=A&name=x&other=1&page=2', Host);
    host.query.clear('mode', 'name');
    expect(await settled()).toBe('/list?other=1');
  });

  it('writes the page, leaving the first page out of the URL', async () => {
    const { host, settled } = await open('/list?mode=A', Host);
    host.query.setPage(2);
    expect(await settled()).toBe('/list?mode=A&page=2');
    host.query.setPage(0);
    expect(await settled()).toBe('/list?mode=A');
  });

  it('uses the page parameter the screen names', async () => {
    const { host, settled } = await open('/nested?page=4&innerPage=2', NestedHost);
    expect(host.query.pageIndex()).toBe(2);
    host.query.set({ cohort: 'c1' });
    expect(await settled()).toBe('/nested?page=4&cohort=c1');
  });
});
