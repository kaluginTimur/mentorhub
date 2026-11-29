import { Directive, ElementRef, inject } from '@angular/core';
import { BrnTooltip, provideBrnTooltipDefaultOptions } from '@spartan-ng/brain/tooltip';
import { hlm } from '@spartan-ng/helm/utils';

const TOOLTIP_CONTENT_CLASSES = hlm(
  'bg-foreground text-background z-50 w-fit max-w-xs rounded-md px-2 py-1 text-xs font-normal text-balance',
  'data-open:animate-in data-open:fade-in-0 data-closed:animate-out data-closed:fade-out-0 motion-reduce:animate-none',
);

/** A short hint on a control, shown on hover and on keyboard focus. The control keeps its own accessible name. */
@Directive({
  selector: '[hlmTooltip]',
  exportAs: 'hlmTooltip',
  providers: [
    provideBrnTooltipDefaultOptions({
      tooltipContentClasses: TOOLTIP_CONTENT_CLASSES,
      svgClasses: 'hidden',
      arrowClasses: () => 'hidden',
    }),
  ],
  hostDirectives: [
    {
      directive: BrnTooltip,
      inputs: [
        'brnTooltip: hlmTooltip',
        'position',
        'hideDelay',
        'showDelay',
        'sideOffset',
        'tooltipDisabled',
      ],
    },
  ],
})
export class HlmTooltip {
  constructor() {
    // BrnTooltip opens on every focus, including the one a popover gives its first button or hands back to its
    // trigger on close. Only keyboard focus (:focus-visible) may open it, so cut the others off before the
    // brain's own listener (a capture listener on the target runs first). Note: stopImmediatePropagation() also
    // stops every other `focus` listener on the host element, so do not put one there that must see mouse focus.
    inject<ElementRef<HTMLElement>>(ElementRef).nativeElement.addEventListener(
      'focus',
      (event) => {
        if (!(event.currentTarget as HTMLElement).matches(':focus-visible')) {
          event.stopImmediatePropagation();
        }
      },
      { capture: true },
    );
  }
}
