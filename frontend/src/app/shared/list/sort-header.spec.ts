import { TestBed } from '@angular/core/testing';
import { Sort, SortColumn } from './sort';
import { SortHeader } from './sort-header';

type Key = 'name' | 'date';

const DATE: SortColumn<Key> = {
  key: 'date',
  label: 'Date',
  first: 'DESC',
  options: { ASC: 'Oldest', DESC: 'Newest' },
};

describe('SortHeader', () => {
  it.each<[string, Sort<Key>, Sort<Key>]>([
    [
      'another column is sorted: starts at its own side',
      { by: 'name', direction: 'ASC' },
      { by: 'date', direction: 'DESC' },
    ],
    [
      'sorted descending: turns',
      { by: 'date', direction: 'DESC' },
      { by: 'date', direction: 'ASC' },
    ],
    [
      'sorted ascending: turns',
      { by: 'date', direction: 'ASC' },
      { by: 'date', direction: 'DESC' },
    ],
  ])('asks for the order after a press when %s', async (_, sort, next) => {
    const fixture = TestBed.createComponent(SortHeader<Key>);
    fixture.componentRef.setInput('column', DATE);
    fixture.componentRef.setInput('sort', sort);
    const asked: Sort<Key>[] = [];
    fixture.componentInstance.sortChange.subscribe((s) => asked.push(s));
    await fixture.whenStable();

    const button = (fixture.nativeElement as HTMLElement).querySelector('button')!;
    expect(button.textContent?.trim()).toBe('Date');
    button.click();

    expect(asked).toEqual([next]);
  });
});
