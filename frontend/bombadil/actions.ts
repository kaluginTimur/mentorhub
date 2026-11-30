// The actions of a Bombadil run. The runner's entry file exports `runOn(...)` for its persona and start screen, since
// the spec runtime has no environment to read them from; it is the only exported generator, as Bombadil uses every one.
import { isAction, type ActionGenerator } from '@antithesishq/bombadil/actions';
import {
  actions,
  registerCustomAction,
  weighted,
  type ActionTemplate,
} from '@antithesishq/bombadil/browser';
import { clicks, inputs, scroll } from '@antithesishq/bombadil/browser/defaults/actions';
import {
  callback,
  inApp,
  KEY,
  onSignInForm,
  path,
  siteBarBottom,
  type AxeFinding,
} from './state.ts';

const PASSWORD = 'mentorhub'; // every development user's, as README.md says

/** Ends the session, after which a run explores only the sign-in form. Buttons that change data stay in. */
const SIGN_OUT = /^sign out\b/i;

const signIn = registerCustomAction('signIn', (document, _window, email: string) => {
  const fill = (selector: string, value: string) => {
    const field = document.querySelector<HTMLInputElement>(selector);
    if (!field) return;
    field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
  };
  fill('#username', email);
  fill('#password', PASSWORD);
  document.querySelector<HTMLFormElement>('#kc-form-login')?.requestSubmit();
  return Promise.resolve();
});

const returnTo = registerCustomAction('returnTo', (_document, window, start: string) => {
  window.location.assign(start);
  return Promise.resolve();
});

/** Runs axe once running animations end (an overlay fading in reports a false contrast), then stores the result. */
function checkAccessibilityWith(axeSource: string) {
  return registerCustomAction('checkAccessibility', async (document, window) => {
    const w = window as unknown as {
      axe?: { run: (context: unknown, options: unknown) => Promise<{ violations: AxeRaw[] }> };
      __mhAxe?: AxeFinding[];
    };
    interface AxeRaw {
      id: string;
      impact: string | null;
      nodes: { target: string[] }[];
    }
    if (!w.axe) {
      const script = document.createElement('script');
      script.textContent = axeSource;
      document.head.appendChild(script);
    }
    const finite = document
      .getAnimations()
      .filter((a) => Number.isFinite(Number(a.effect?.getComputedTiming().endTime)))
      .map((a) => a.finished.catch(() => undefined));
    await Promise.race([Promise.all(finite), new Promise((resolve) => setTimeout(resolve, 2000))]);
    // WCAG rules only (a best-practice rule such as `region` is no regression), without the development tools;
    // the failure switch itself stays clickable, so that runs also reach loading and error states
    const result = await w.axe!.run(
      { exclude: ['app-failure-switch'] },
      {
        runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'] },
      },
    );
    w.__mhAxe = result.violations.map((v) => ({
      id: v.id,
      impact: v.impact,
      targets: v.nodes.slice(0, 3).map((n) => n.target.join(' ')),
    }));
  });
}

const keys = actions(() =>
  Object.values(KEY).map((code): ActionTemplate => ({ PressKey: { code } })),
);

/**
 * The actions of one run: sign in as `email` on the Keycloak form, then explore the screen at `start` (a path such
 * as `/tracks/<id>`): clicks, keys, typing and scrolling, without the site bar, links to other paths and Sign out;
 * a run that leaves the screen anyway is sent back to it. Buttons that change data are clicked too: the runner's
 * stack restart restores the sample center.
 */
export function runOn({
  email,
  start,
  axeSource,
}: {
  email: string;
  start: string;
  /** The text of `axe-core/axe.min.js`: Bombadil bundles a text import only from a file that is not a script. */
  axeSource: string;
}): ActionGenerator<ActionTemplate> {
  const checkAccessibility = checkAccessibilityWith(axeSource);
  const startPath = start.split('?')[0];
  const onStart = () => path.current === startPath;
  const allowedClicks = clicks.filter((a) => {
    if (!isAction(a, 'Click')) return true;
    const f = a.Click.fingerprint;
    const y = a.Click.point.y;
    if ((Array.isArray(y) ? y[1] : y) < siteBarBottom.current) return false;
    if (SIGN_OUT.test((f.accessibleName ?? f.textContent ?? '').trim())) return false;
    if (f.href !== null) {
      // generators run outside the page, without `URL`
      const target = f.href.replace(/^[a-z]+:\/\/[^/]+/i, '').split(/[?#]/)[0];
      if (target !== startPath) return false;
    }
    return true;
  });
  const signedIn = () => inApp.current && siteBarBottom.current > 0;
  // Signed in and elsewhere, except on the sign-in callback, which the app itself routes on to the start.
  const leftStart = () => signedIn() && !onStart() && !callback.current;
  return weighted([
    [5, actions(() => [signIn(email)]).when(onSignInForm)],
    [100, actions(() => [returnTo(start)]).when(leftStart)],
    // Waiting and keys are offered in every state, so that a state still loading offers what a loaded one does.
    [5, actions((): ActionTemplate[] => ['Wait'])],
    [30, keys.when(() => !onSignInForm.current && !leftStart())],
    [100, allowedClicks.when(() => signedIn() && !leftStart())],
    [20, inputs.when(() => signedIn() && !leftStart())],
    [10, scroll.when(() => signedIn() && !leftStart())],
    [5, actions(() => [checkAccessibility()]).when(() => signedIn() && !leftStart())],
  ]);
}
