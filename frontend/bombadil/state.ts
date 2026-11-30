// What the page shows, read by the properties (`properties.ts`) and the actions (`actions.ts`) of the Bombadil runs
// of `frontend/scripts/bombadil.mjs`. An extractor never throws (a throw aborts the run) and finds elements by role or
// attribute, not by position.
import { extract } from '@antithesishq/bombadil/browser';

export const KEYCLOAK_PORT = '8180';

export const KEY = {
  tab: 9,
  enter: 13,
  escape: 27,
  space: 32,
  arrowUp: 38,
  arrowDown: 40,
} as const;

export const onSignInForm = extract(
  (s) => s.window.location.port === KEYCLOAK_PORT && s.document.querySelector('#username') !== null,
);
export const inApp = extract((s) => s.window.location.port !== KEYCLOAK_PORT);
export const path = extract((s) => s.window.location.pathname);
/** The page the identity provider redirects back to, before the app routes on. */
export const callback = extract((s) => /[?&](code|state)=/.test(s.window.location.search));
export const siteBarBottom = extract(
  (s) => s.document.querySelector('header[data-site-bar]')?.getBoundingClientRect().bottom ?? 0,
);

/** Tooltips shown although their trigger has neither keyboard focus nor the pointer. */
export const tooltipsWithoutCause = extract((s) =>
  Array.from(s.document.querySelectorAll('[role="tooltip"]'))
    .filter((tip) => tip.getAttribute('data-state') !== 'closed')
    .filter((tip) => {
      const trigger = tip.id ? s.document.querySelector(`[aria-describedby~="${tip.id}"]`) : null;
      return !(trigger?.matches(':focus-visible') || trigger?.matches(':hover'));
    })
    .map((tip) => (tip.textContent ?? '').trim().slice(0, 80)),
);

// A type alias, not an interface: an extractor's value must be assignable to Bombadil's JSON.
/* eslint-disable @typescript-eslint/consistent-type-definitions */
export type Rect = {
  left: number;
  top: number;
  right: number;
  bottom: number;
};

/** Open overlay panes (dialogs, popovers, menus, select and autocomplete lists) and where they are. */
export const overlays = extract((s) =>
  Array.from(s.document.querySelectorAll('.cdk-overlay-pane'))
    .filter((pane) => pane.childElementCount > 0)
    .map((pane): Rect => {
      const r = pane.getBoundingClientRect();
      return { left: r.left, top: r.top, right: r.right, bottom: r.bottom };
    }),
);

export const focusOnBody = extract((s) => {
  const active = s.document.activeElement;
  return active === null || active === s.document.body;
});

export type AxeFinding = {
  id: string;
  impact: string | null;
  targets: string[];
};
export const axeFindings = extract(
  (s) => (s.window as unknown as { __mhAxe?: AxeFinding[] }).__mhAxe ?? [],
);
