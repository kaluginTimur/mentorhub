import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ListQuery } from './list-query';
import { Sort, SortColumn } from './sort';
import { UrlSort } from './url-sort';

type Key = 'name' | 'date';

const COLUMNS: SortColumn<Key>[] = [
  { key: 'name', label: 'Name', first: 'ASC', options: { ASC: 'A to Z', DESC: 'Z to A' } },
  { key: 'date', label: 'Date', first: 'DESC', options: { ASC: 'Oldest', DESC: 'Newest' } },
];

@Component({ template: '' })
class Host {
  readonly order = new UrlSort(new ListQuery(), COLUMNS, { by: 'name', direction: 'ASC' });
}

describe('UrlSort', () => {
  async function open(url: string) {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'list', component: Host }])],
    });
    const harness = await RouterTestingHarness.create();
    return { harness, host: await harness.navigateByUrl(url, Host) };
  }

  it.each<[string, Sort<Key>]>([
    ['/list', { by: 'name', direction: 'ASC' }],
    ['/list?sort=date&direction=DESC', { by: 'date', direction: 'DESC' }],
    ['/list?sort=size&direction=up', { by: 'name', direction: 'ASC' }],
  ])('reads %s', async (url, sort) => {
    const { host } = await open(url);
    expect(host.order.sort()).toEqual(sort);
  });

  it.each<[Sort<Key>, string]>([
    [{ by: 'date', direction: 'DESC' }, '/list?tab=a&sort=date&direction=DESC'],
    [{ by: 'name', direction: 'ASC' }, '/list?tab=a'],
  ])('writes %o with the defaults left out, on the first page', async (sort, url) => {
    const { harness, host } = await open('/list?tab=a&sort=date&page=2');
    host.order.set(sort);
    await harness.fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe(url);
  });
});
