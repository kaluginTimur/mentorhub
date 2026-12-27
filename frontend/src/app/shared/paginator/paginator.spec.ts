import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Paginator } from './paginator';

@Component({
  imports: [Paginator],
  template: `<app-paginator
    [totalItems]="30"
    [pageSize]="10"
    [pageIndex]="pageIndex()"
    (pageChange)="requested.push($event)"
  />`,
})
class Host {
  readonly pageIndex = signal(0);
  readonly requested: number[] = [];
}

describe('Paginator focus', () => {
  const setup = async (pageIndex: number) => {
    const fixture = TestBed.createComponent(Host);
    const host = fixture.componentInstance;
    host.pageIndex.set(pageIndex);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const button = (name: 'Previous' | 'Next') =>
      element.querySelector<HTMLButtonElement>(`[aria-label="${name} page"]`)!;
    // as a keyboard user does: the button has the focus, and the page follows later, as with the URL
    const press = async (name: 'Previous' | 'Next') => {
      button(name).focus();
      button(name).click();
      await fixture.whenStable();
    };
    // Enter again goes to whatever has the focus by now
    const pressAgain = async () => {
      (document.activeElement as HTMLElement).click();
      await fixture.whenStable();
    };
    const show = async () => {
      host.pageIndex.set(host.requested.at(-1)!);
      await fixture.whenStable();
    };
    return { host, button, press, pressAgain, show };
  };

  it.each([
    ['Next', 2],
    ['Previous', 0],
  ] as const)(
    'keeps the focus on %s, unavailable on the last page it leads to, and ignores more presses',
    async (name, last) => {
      const { host, button, press, pressAgain, show } = await setup(1);
      await press(name);
      await pressAgain();
      await show();
      await pressAgain();
      await pressAgain();
      // twice the same page: pressed again before it was shown
      expect(host.requested).toEqual([last, last]);
      expect(document.activeElement).toBe(button(name));
      expect(button(name).getAttribute('aria-disabled')).toBe('true');
      expect(button(name).disabled).toBe(false);
      // the look of a disabled button, from the directive beside the classes of the button
      expect(button(name).classList).toContain('aria-disabled:pointer-events-none');
      expect(button(name).classList).toContain('aria-disabled:opacity-50');
    },
  );
});
