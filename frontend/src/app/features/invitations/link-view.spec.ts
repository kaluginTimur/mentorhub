import { TestBed } from '@angular/core/testing';
import { BrnDialogRef } from '@spartan-ng/brain/dialog';
import { LinkView } from './link-view';

const LONG = `http://localhost:4200/invite/${'x'.repeat(120)}`;

describe('LinkView', () => {
  it('shows the link from its start although selecting it scrolls to the end', async () => {
    // A browser scrolls a field to the end of a selection.
    const select = vi.spyOn(HTMLInputElement.prototype, 'select').mockImplementation(function (
      this: HTMLInputElement,
    ) {
      this.scrollLeft = 500;
    });
    TestBed.configureTestingModule({
      providers: [{ provide: BrnDialogRef, useValue: { close: vi.fn() } }],
    });
    const fixture = TestBed.createComponent(LinkView);
    fixture.componentRef.setInput('link', {
      link: LONG,
      email: 'a@example.com',
      expiresAt: '2026-12-27T12:00:00Z',
    });
    await fixture.whenStable();

    const field = fixture.nativeElement.querySelector('#invitation-link-field') as HTMLInputElement;
    expect(select).toHaveBeenCalled();
    expect(field.scrollLeft).toBe(0);
    select.mockRestore();
  });
});
