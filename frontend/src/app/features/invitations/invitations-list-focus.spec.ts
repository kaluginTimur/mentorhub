import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { listInvitations } from '../../core/api/fn/invitations/list-invitations';
import { revokeInvitation } from '../../core/api/fn/invitations/revoke-invitation';
import { createApiStub, provideApiStub } from '../../core/testing/api-stub';
import { InvitationsList } from './invitations-list';
import { invitation } from './test-data';

const ACTIONS = 'Actions for p@example.com';
// as a keyboard user does: the control has the focus when it is pressed
const press = (element: HTMLElement) => {
  element.focus();
  element.click();
};
const overlayButton = (text: string) =>
  [...document.querySelectorAll<HTMLElement>('.cdk-overlay-container button')].find(
    (b) => b.textContent?.trim() === text,
  )!;

describe('the focus after a dialog of a row of the invitations', () => {
  const api = createApiStub();
  const page = (status: 'PENDING' | 'REVOKED') => ({
    items: [invitation({ id: 'p', email: 'p@example.com', status })],
    page: 0,
    size: 25,
    totalItems: 1,
  });

  beforeEach(() => {
    api.reset();
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '', component: InvitationsList }]), provideApiStub(api)],
    });
  });

  afterEach(() => {
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  async function choose(item: string) {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/');
    const element = harness.routeNativeElement as HTMLElement;
    const settle = async () => {
      await harness.fixture.whenStable();
      harness.detectChanges();
      await harness.fixture.whenStable();
    };
    const actions = () => element.querySelector<HTMLElement>(`[aria-label="${ACTIONS}"]`)!;
    await settle();
    press(actions());
    await settle();
    press(overlayButton(item));
    await settle();
    return { element, settle, actions };
  }

  it('goes back to the Actions button of the row when the dialog is cancelled', async () => {
    api.resolve(listInvitations, page('PENDING'));
    const { settle, actions } = await choose('Revoke');

    press(overlayButton('Cancel'));
    await settle();

    await vi.waitFor(() => expect(document.activeElement).toBe(actions()));
  });

  it('goes to the heading of the page when the revoked row loses its button', async () => {
    api.resolveOnce(listInvitations, page('PENDING'));
    api.resolve(listInvitations, page('REVOKED'));
    api.resolve(revokeInvitation, invitation({ status: 'REVOKED' }));
    const { element, settle } = await choose('Revoke');

    press(overlayButton('Revoke'));
    await settle();

    await vi.waitFor(() => expect(document.activeElement).toBe(element.querySelector('h1')));
  });
});
