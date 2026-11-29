import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CohortMentor } from '../../core/api/models/cohort-mentor';
import { CohortMentorCards } from './cohort-mentors';
import { cohortMentor } from './test-data';

@Component({
  imports: [CohortMentorCards],
  template: `<app-cohort-mentor-cards
    [mentors]="mentors"
    cohortName="Spring"
    [canRemove]="true"
  />`,
})
class Host {
  readonly mentors: CohortMentor[] = [cohortMentor()];
}

// jsdom cannot tell keyboard focus from other focus, so :focus-visible is stubbed on the button.
function setup(focusVisible: boolean): HTMLButtonElement {
  const fixture = TestBed.createComponent(Host);
  fixture.detectChanges();
  const button = fixture.nativeElement.querySelector('button') as HTMLButtonElement;
  const matches = button.matches.bind(button);
  vi.spyOn(button, 'matches').mockImplementation((selector) =>
    selector === ':focus-visible' ? focusVisible : matches(selector),
  );
  return button;
}

describe('icon button tooltip', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    vi.useRealTimers();
    document.querySelector('[role="tooltip"]')?.remove();
  });

  it('does not show on focus that is not keyboard focus (a popover moving focus)', () => {
    const button = setup(false);
    button.dispatchEvent(new FocusEvent('focus'));
    vi.advanceTimersByTime(1000);
    expect(document.querySelector('[role="tooltip"]')).toBeNull();
  });

  it('shows its text on keyboard focus and keeps the accessible name', () => {
    const button = setup(true);
    expect(button.getAttribute('aria-label')).toContain('Remove');

    button.dispatchEvent(new FocusEvent('focus'));

    // The tooltip opens after a zero-length timer.
    vi.advanceTimersByTime(1000);
    expect(document.querySelector('[role="tooltip"]')).not.toBeNull();
    const tooltip = document.querySelector('[role="tooltip"]');
    expect(tooltip?.textContent?.trim()).toBe('Remove');
    expect(button.getAttribute('aria-describedby')).toBe(tooltip?.id);
  });
});
