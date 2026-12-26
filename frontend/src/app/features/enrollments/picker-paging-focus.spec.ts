import { DIALOG_DATA } from '@angular/cdk/dialog';
import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { BrnDialogRef } from '@spartan-ng/brain/dialog';
import { AssignCohortMentorsDialog } from './assign-cohort-mentors-dialog';
import { CohortCandidatePicker } from './cohort-candidate-picker';

// three pages of ten; the items do not matter to the pager
const load = vi.fn(async () => ({ items: [], totalItems: 30, page: 0, size: 10 }));

const picker = () => {
  const fixture = TestBed.createComponent(CohortCandidatePicker);
  fixture.componentRef.setInput('load', load);
  fixture.componentRef.setInput('chosen', new Map());
  return fixture;
};

// the rule itself is tested with the paginator
describe.each<[string, () => ComponentFixture<unknown>]>([
  ['the student picker', picker],
  [
    'the mentor picker',
    () => TestBed.createComponent(AssignCohortMentorsDialog as Type<AssignCohortMentorsDialog>),
  ],
])('the paging of %s', (_, create) => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        {
          provide: BrnDialogRef,
          // the dialog's title and description register themselves with it
          useValue: {
            close: vi.fn(),
            registerDescription: vi.fn(),
            unregisterDescription: vi.fn(),
            registerTitle: vi.fn(),
            unregisterTitle: vi.fn(),
          },
        },
        { provide: DIALOG_DATA, useValue: { cohortName: 'Spring 2026', load } },
      ],
    });
  });

  it('keeps the focus on Next and then on Previous on the last page they lead to', async () => {
    const fixture = create();
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const button = (name: string) =>
      [...element.querySelectorAll('button')].find((b) => b.textContent?.trim() === name)!;
    const shown = () => element.querySelector('nav > span')?.textContent?.trim();

    for (const [name, page] of [
      ['Next', 'Page 3 of 3'],
      ['Previous', 'Page 1 of 3'],
    ]) {
      button(name).focus();
      for (let i = 0; i < 4; i++) {
        (document.activeElement as HTMLElement).click();
        await fixture.whenStable();
      }
      expect(shown()).toBe(page);
      expect(document.activeElement).toBe(button(name));
      expect(button(name).getAttribute('aria-disabled')).toBe('true');
    }
  });
});
