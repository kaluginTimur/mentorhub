// The properties every Bombadil run checks; the runner's entry file re-exports them, so this module exports nothing
// else. A property is an invariant of every screen, never a scripted scenario, and is kept only once a fault planted
// where it should catch it was caught.
import { always, eventually, next } from '@antithesishq/bombadil';
import { isAction } from '@antithesishq/bombadil/actions';
import type { Action } from '@antithesishq/bombadil/browser';
import { lastAction } from '@antithesishq/bombadil/browser/defaults/actions';
import {
  axeFindings,
  focusOnBody,
  KEY,
  overlays,
  path,
  tooltipsWithoutCause,
  type Rect,
} from './state.ts';

export {
  noConsoleErrors,
  noHttpErrorCodes,
  noUncaughtExceptions,
  noUnhandledPromiseRejections,
} from '@antithesishq/bombadil/browser/defaults/properties';

/** A tooltip opens on hover and on keyboard focus only (the bug of a popover's autofocus opening one). */
export const tooltipOnlyOnHoverOrKeyboardFocus = always(
  () => tooltipsWithoutCause.current.length === 0,
);

function inside(rect: Rect, point: { x: number; y: number }): boolean {
  return (
    point.x >= rect.left && point.x <= rect.right && point.y >= rect.top && point.y <= rect.bottom
  );
}

function closesFromInside(action: Action | null, panes: Rect[]): boolean {
  if (action === null) return false;
  if (isAction(action, 'PressKey')) {
    return [KEY.escape, KEY.enter, KEY.space].includes(action.PressKey.code as 27 | 13 | 32);
  }
  return isAction(action, 'Click') && panes.some((pane) => inside(pane, action.Click.point));
}

/**
 * When an overlay is closed from inside it (Escape, Enter, a click within it) and the page stays, focus goes back
 * into the page, not to `body`. A click outside an open overlay may legitimately move focus anywhere.
 */
export const focusKeptWhenOverlayCloses = always(() => {
  const before = overlays.current;
  const url = path.current;
  if (before.length === 0) return true;
  return next(() => {
    const closed = overlays.current.length < before.length && path.current === url;
    if (!closed || !closesFromInside(lastAction.current, before)) return true;
    return eventually(() => !focusOnBody.current).within(1, 'seconds');
  });
});

/** No axe violation on any state measured. */
export const noAccessibilityViolations = always(() => axeFindings.current.length === 0);
