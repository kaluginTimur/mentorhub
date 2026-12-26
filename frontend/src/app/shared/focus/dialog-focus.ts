/**
 * The focus of a dialog's opener, kept beyond the dialog. A dialog opened from a menu item returns
 * it to the button of the menu, and one opened from a popover to the button of the popover. Inside a
 * `data-focus-region`, an opener that is gone, before or after the dialog has closed, hands the focus
 * to the `data-focus-replacement` of its `data-focus-item`, or else to the `data-focus-fallback` of
 * the region. An item with a name, `data-focus-item="name"`, takes the replacement of that name from
 * anywhere in the region. Of several replacements, the first that takes the focus gets it.
 */
let stopWatching: (() => void) | undefined;

/** Call before the dialog opens; run the result once it has closed. */
export function holdDialogFocus(): () => void {
  stopWatching?.();
  // by what the triggers set themselves: another directive on the button can take its `data-slot`
  const expanded = (popup: 'menu' | 'dialog') =>
    document.querySelector<HTMLElement>(`[aria-haspopup="${popup}"][aria-expanded="true"]`);
  const menuButton = expanded('menu');
  // the action of a popover closes it, and takes the pressed button with it
  const popoverButton = document.activeElement?.closest('[data-slot="popover-content"]')
    ? expanded('dialog')
    : null;
  const button = menuButton ?? popoverButton;
  // The dialog returns the focus to what has it now, and a menu item or the popover is gone by then.
  button?.focus();
  let opener = button ?? (document.activeElement as HTMLElement);
  const region = opener.closest('[data-focus-region]');
  if (!region) {
    return () => undefined;
  }
  const item = opener.closest('[data-focus-item]');
  const name = item?.getAttribute('data-focus-item');

  return () => {
    const restore = () => {
      if (!region.isConnected) {
        stopWatching?.();
        return;
      }
      const focused = document.activeElement;
      if (opener.isConnected || (focused && focused !== document.body)) {
        return;
      }
      const replacements = item?.isConnected
        ? (name ? region : item).querySelectorAll<HTMLElement>(
            name ? `[data-focus-replacement="${name}"]` : '[data-focus-replacement]',
          )
        : [];
      const fallback = region.querySelector<HTMLElement>('[data-focus-fallback]');
      for (const next of [...replacements, ...(fallback ? [fallback] : [])]) {
        opener = next;
        next.focus();
        // one that is hidden at this width does not take it
        if (document.activeElement === next) {
          return;
        }
      }
    };
    // Once the user has gone elsewhere, the focus is theirs; another dialog of the action is not that.
    const release = (event: Event) => {
      const target = event.target as Element;
      if (target !== opener && !target.closest('cdk-dialog-container')) {
        stopWatching?.();
      }
    };
    const observer = new MutationObserver(restore);
    observer.observe(document.body, { childList: true, subtree: true });
    document.addEventListener('focusin', release, true);
    document.addEventListener('pointerdown', release, true);
    stopWatching = () => {
      observer.disconnect();
      document.removeEventListener('focusin', release, true);
      document.removeEventListener('pointerdown', release, true);
      stopWatching = undefined;
    };
    restore();
  };
}
