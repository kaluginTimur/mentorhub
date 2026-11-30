import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ProgressBar } from './progress-bar';

@Component({
  imports: [ProgressBar],
  template: `<app-progress-bar [label]="label()" />`,
})
class Host {
  readonly label = signal('Loading users');
}

describe('ProgressBar', () => {
  function setup() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const bar = (fixture.nativeElement as HTMLElement).querySelector(
      'app-progress-bar',
    ) as HTMLElement;
    return { fixture, bar };
  }

  it('is a progress bar named by its label', () => {
    const { bar } = setup();
    expect(bar.getAttribute('role')).toBe('progressbar');
    expect(bar.getAttribute('aria-label')).toBe('Loading users');
  });

  it('follows a label that changes', () => {
    const { fixture, bar } = setup();
    fixture.componentInstance.label.set('Loading students');
    fixture.detectChanges();
    expect(bar.getAttribute('aria-label')).toBe('Loading students');
  });

  it('is indeterminate: it announces no value', () => {
    const { bar } = setup();
    expect(bar.hasAttribute('aria-valuenow')).toBe(false);
  });

  it('draws its track with the theme token', () => {
    const { bar } = setup();
    expect(bar.classList.contains('bg-mh-progress-track')).toBe(true);
  });
});
