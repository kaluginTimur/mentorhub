import { Component } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideMail } from '@ng-icons/lucide';
import { HlmBadge } from '@spartan-ng/helm/badge';

/** The mark of an active enrollment whose student has not signed in yet (ENR-4): a state, not a fault, so the info tone. */
@Component({
  selector: 'app-not-signed-in-mark',
  imports: [HlmBadge, NgIcon],
  providers: [provideIcons({ lucideMail })],
  template: `
    <span
      hlmBadge
      variant="outline"
      class="border-transparent bg-mh-info-soft text-mh-info-soft-foreground"
    >
      <ng-icon name="lucideMail" aria-hidden="true" />
      Not signed in yet
    </span>
  `,
})
export class NotSignedInMark {}
