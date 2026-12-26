import { TestBed } from '@angular/core/testing';
import { Sort, SortColumn } from './sort';
import { SortSelect } from './sort-select';

type Key = 'name' | 'date';

const COLUMNS: SortColumn<Key>[] = [
  { key: 'name', label: 'Name', first: 'ASC', options: { ASC: 'A to Z', DESC: 'Z to A' } },
  { key: 'date', label: 'Date', first: 'DESC', options: { ASC: 'Oldest', DESC: 'Newest' } },
];

describe('SortSelect', () => {
  afterEach(() => document.querySelector('.cdk-overlay-container')?.replaceChildren());

  it('shows the order and offers both directions of each column, its first one first', async () => {
    const fixture = TestBed.createComponent(SortSelect<Key>);
    fixture.componentRef.setInput('inputId', 'order');
    fixture.componentRef.setInput('columns', COLUMNS);
    fixture.componentRef.setInput('sort', { by: 'date', direction: 'ASC' });
    const asked: Sort<Key>[] = [];
    fixture.componentInstance.sortChange.subscribe((s) => asked.push(s));
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const trigger = element.querySelector<HTMLElement>('#order')!;

    expect(element.querySelector('label')?.getAttribute('for')).toBe('order');
    expect(trigger.textContent?.trim()).toBe('Oldest');

    trigger.click();
    await fixture.whenStable();
    const items = [...document.querySelectorAll<HTMLElement>('hlm-select-item')];
    expect(items.map((i) => i.textContent?.trim())).toEqual([
      'A to Z',
      'Z to A',
      'Newest',
      'Oldest',
    ]);
    items[2].click();
    await fixture.whenStable();

    expect(asked).toEqual([{ by: 'date', direction: 'DESC' }]);
  });
});
