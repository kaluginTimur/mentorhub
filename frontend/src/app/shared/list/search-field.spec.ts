import { TestBed } from '@angular/core/testing';
import { SearchField } from './search-field';

describe('SearchField', () => {
  it('labels the input, shows the value and the limit, and emits what is typed', () => {
    const fixture = TestBed.createComponent(SearchField);
    fixture.componentRef.setInput('inputId', 'x-search');
    fixture.componentRef.setInput('label', 'Search by x');
    fixture.componentRef.setInput('value', 'abc');
    fixture.componentRef.setInput('maxLength', 10);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const input = element.querySelector('input') as HTMLInputElement;
    expect(element.querySelector('label')?.getAttribute('for')).toBe('x-search');
    expect(element.querySelector('label')?.textContent).toBe('Search by x');
    expect(input.id).toBe('x-search');
    expect(input.type).toBe('search');
    expect(input.value).toBe('abc');
    expect(input.getAttribute('maxlength')).toBe('10');
    const emitted: string[] = [];
    fixture.componentInstance.valueChange.subscribe((v) => emitted.push(v));
    input.value = 'abcd';
    input.dispatchEvent(new Event('input'));
    expect(emitted).toEqual(['abcd']);
  });
});
