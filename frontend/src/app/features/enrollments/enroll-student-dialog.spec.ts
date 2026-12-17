import { ApplicationRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { EnrollmentCandidatePage } from '../../core/api/models/enrollment-candidate-page';
import { EnrollStudentDialog, EnrollStudentDialogData } from './enroll-student-dialog';
import { enrollmentCandidate } from './test-data';

const overlay = () => document.querySelector('.cdk-overlay-container') as HTMLElement;
const field = () => overlay().querySelector<HTMLInputElement>('#enroll-student-search');
const options = () => [...overlay().querySelectorAll<HTMLElement>('[role=option]')];
// Waits for the pending tasks of the app, which include the debounced search.
const flush = () => TestBed.inject(ApplicationRef).whenStable();

describe('EnrollStudentDialog candidates drop-down', () => {
  let enroll: EnrollStudentDialogData['enroll'];
  let ref: { close: () => void };

  beforeEach(async () => {
    enroll = vi.fn(async () => true);
    const page: EnrollmentCandidatePage = {
      items: [enrollmentCandidate()],
      page: 0,
      size: 25,
      totalItems: 1,
    };
    ref = TestBed.inject(HlmDialogService).open(EnrollStudentDialog, {
      context: { load: async () => page, enroll } satisfies EnrollStudentDialogData,
    });
    await vi.waitFor(() => expect(field()).not.toBeNull());
  });

  afterEach(() => ref.close());

  it('keeps the panel closed on open, opens it on a click and again after it was closed', async () => {
    await flush();
    expect(options()).toHaveLength(0);
    field()?.click();
    await vi.waitFor(() => expect(options()).toHaveLength(1));
    expect(options()[0].textContent).toContain('Olga Candidate');

    field()?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await vi.waitFor(() => expect(options()).toHaveLength(0));
    field()?.click();
    await vi.waitFor(() => expect(options()).toHaveLength(1));
  });

  it('shows the chosen name in the field and drops the choice when the user types again', async () => {
    field()?.click();
    await vi.waitFor(() => expect(options()).toHaveLength(1));
    options()[0].click();
    await flush();
    expect(field()?.value).toBe('Olga Candidate');
    expect(overlay().querySelector('#enroll-student-chosen')?.textContent?.trim()).toBe(
      `Chosen: ${enrollmentCandidate().email}`,
    );
    expect(options(), 'the panel closes').toHaveLength(0);

    const input = field();
    if (input) {
      input.value = 'Olga Candidatex';
      input.dispatchEvent(new Event('input', { bubbles: true }));
    }
    await flush();
    expect(field()?.value, 'the typed text stays').toBe('Olga Candidatex');
    expect(overlay().querySelector('#enroll-student-chosen')?.textContent?.trim()).toBe('');
  });
});

describe('EnrollStudentDialog candidate marks', () => {
  let ref: { close: () => void };

  beforeEach(async () => {
    const page: EnrollmentCandidatePage = {
      items: [
        enrollmentCandidate(),
        enrollmentCandidate({
          id: 'c2',
          name: 'Fay Former',
          email: 'fay@example.com',
          disabled: true,
          studentRole: false,
        }),
      ],
      page: 0,
      size: 25,
      totalItems: 2,
    };
    ref = TestBed.inject(HlmDialogService).open(EnrollStudentDialog, {
      context: {
        load: async () => page,
        enroll: async () => true,
      } satisfies EnrollStudentDialogData,
    });
    await vi.waitFor(() => expect(field()).not.toBeNull());
  });

  afterEach(() => ref.close());

  it('marks a former student as the enrollments list does, and an active candidate not at all', async () => {
    field()?.click();
    await vi.waitFor(() => expect(options()).toHaveLength(2));

    const active = options().find((o) => o.textContent?.includes('Olga Candidate'));
    const former = options().find((o) => o.textContent?.includes('Fay Former'));
    expect(active?.textContent).not.toContain('Disabled');
    expect(active?.textContent).not.toContain('No student role');
    expect(former?.textContent).toContain('Disabled');
    expect(former?.textContent).toContain('No student role');
  });
});

describe('EnrollStudentDialog calendar popup keyboard', () => {
  let ref: { close: () => void };
  const calendar = () => overlay().querySelector<HTMLElement>('hlm-calendar');
  const tabbable = () =>
    [
      ...(calendar()?.parentElement?.querySelectorAll<HTMLElement>('button, [tabindex]') ?? []),
    ].filter((el) => el.tabIndex >= 0 && !el.closest('[inert]'));
  const press = (target: HTMLElement, shiftKey: boolean) =>
    target.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Tab', shiftKey, bubbles: true, cancelable: true }),
    );

  beforeEach(async () => {
    ref = TestBed.inject(HlmDialogService).open(EnrollStudentDialog, {
      context: {
        load: async () => ({ items: [], page: 0, size: 25, totalItems: 0 }),
        enroll: async () => true,
      } satisfies EnrollStudentDialogData,
    });
    await vi.waitFor(() => expect(field()).not.toBeNull());
    overlay()
      .querySelector<HTMLElement>('[aria-label="Choose the start date in a calendar"]')
      ?.click();
    await vi.waitFor(() =>
      expect(calendar()?.parentElement?.contains(document.activeElement)).toBe(true),
    );
  });

  afterEach(() => ref.close());

  it('closes the popup on Tab from its last stop and focuses the date field', async () => {
    const last = tabbable().at(-1) as HTMLElement;
    last.focus();
    const event = press(last, false);
    expect(event).toBe(false);
    await vi.waitFor(() => expect(calendar()).toBeNull());
    expect(document.activeElement?.id).toBe('enroll-start-date');
  });

  it('closes the popup on Shift+Tab from its first stop and focuses the date field', async () => {
    const first = tabbable()[0];
    first.focus();
    expect(press(first, true)).toBe(false);
    await vi.waitFor(() => expect(calendar()).toBeNull());
    expect(document.activeElement?.id).toBe('enroll-start-date');
  });

  it('leaves Tab between the stops of the popup alone', () => {
    const first = tabbable()[0];
    first.focus();
    expect(press(first, false)).toBe(true);
    expect(calendar()).not.toBeNull();
  });
});

describe('EnrollStudentDialog server errors of a new student', () => {
  it('shows a server error on the last name under the Last name field', async () => {
    const page: EnrollmentCandidatePage = { items: [], page: 0, size: 25, totalItems: 0 };
    const ref = TestBed.inject(HlmDialogService).open(EnrollStudentDialog, {
      context: {
        load: async () => page,
        enroll: async () => true,
        enrollNew: async () => ({
          field: 'lastName' as const,
          message: 'Use at most 100 characters',
        }),
      } satisfies EnrollStudentDialogData,
    });
    const typeInto = (selector: string, value: string) => {
      const input = overlay().querySelector<HTMLInputElement>(selector);
      if (input) {
        input.value = value;
        input.dispatchEvent(new Event('input', { bubbles: true }));
      }
    };
    await vi.waitFor(() => expect(field()).not.toBeNull());
    overlay().querySelector<HTMLInputElement>('input[name="enroll-mode"][value="new"]')?.click();
    await vi.waitFor(() => expect(overlay().querySelector('#enroll-first-name')).not.toBeNull());
    typeInto('#enroll-first-name', 'Nina');
    typeInto('#enroll-last-name', 'x');
    typeInto('#enroll-email', 'nina@example.com');
    await flush();
    overlay().querySelector<HTMLFormElement>('form')?.requestSubmit();

    await vi.waitFor(() =>
      expect(overlay().querySelector('#enroll-last-name-error')?.textContent).toContain(
        'Use at most 100 characters',
      ),
    );
    expect(overlay().querySelector('#enroll-last-name')?.getAttribute('aria-invalid')).toBe('true');
    ref.close();
  });
});
