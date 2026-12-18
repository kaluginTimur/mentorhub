import { Component, inject } from '@angular/core';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
import { InvitationLink } from '../../core/api/models/invitation-link';
import { LinkView } from '../invitations/link-view';

export interface EnrollmentLinkDialogData {
  link: InvitationLink;
  /** 'copy' is the manual fallback when the clipboard refused. */
  mode: 'new' | 'copy';
}

/** The link of the invitation of a student who has not signed in, after "New link" or a refused clipboard. */
@Component({
  selector: 'app-enrollment-link-dialog',
  imports: [LinkView],
  template: `<app-link-view
    [link]="data.link"
    [mode]="data.mode"
    wording="enrollments"
    (done)="ref.close()"
  />`,
})
export class EnrollmentLinkDialog {
  protected readonly data = injectBrnDialogContext<EnrollmentLinkDialogData>();
  protected readonly ref = inject<BrnDialogRef<void>>(BrnDialogRef);
}
