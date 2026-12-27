import { TestBed } from '@angular/core/testing';
import { NoMatches } from './no-matches';

describe('NoMatches', () => {
  it('shows the message and asks to clear the filters', async () => {
    const fixture = TestBed.createComponent(NoMatches);
    fixture.componentRef.setInput('message', 'Nothing matches.');
    let cleared = false;
    fixture.componentInstance.clearFilters.subscribe(() => (cleared = true));
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('p')?.textContent).toBe('Nothing matches.');
    const button = element.querySelector('button');
    expect(button?.textContent?.trim()).toBe('Clear filters');
    button?.click();
    expect(cleared).toBe(true);
  });
});
