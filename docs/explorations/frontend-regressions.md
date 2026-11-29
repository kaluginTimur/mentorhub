# Exploration: frontend regressions caught before the review

The roadmap item "Frontend regressions caught before the review", all five of its parts.

## Confirmed at the path gate

- **Goal:** the agents (frontend-dev, the tests, manual-tester) check that the expected thing happens, and miss what goes wrong around it, so the owner and the reviewer are the first to find side regressions: a tooltip opening on its own, Tailwind classes silently ignored, a theme token's contrast dropping in its other uses, fixed waits in tests. Such regressions should be caught automatically or by a checklist before the review, which lowers the cost of the frontend stage.
- **Approach:** explore the item as a whole, since the parts overlap (Bombadil properties may replace part of a manual list of interaction states and the axe check) and the Tailwind lint plugin's support for Tailwind v4 and Angular inline templates is not checked yet. The result is several separate roadmap items, one for each part that proves worth it, not one big change.
- **Path:** Explore, branch `explore/frontend-regressions`.
- The owner: "подтверждаю, весь пункт целиком" (the whole item, not only Bombadil).

## Topics

1. Tailwind: a lint rule against unknown class names.
2. A lint rule against fixed waits in `*.spec.ts`.
3. A theme token change: listing and measuring every use.
4. A list of interaction states for `frontend-dev` and `manual-tester`.
5. Bombadil: property-based testing of the UI.

## Findings (from reading, 2026-11-29)

**The frontend today.** Tailwind 4.3, Angular 22, ESLint 10 with angular-eslint (inline templates through `processInlineTemplates`; 9 external `.html` templates, about 60 inline ones). Classes are also built in TS with `cva`, `cn` and `hlm` in `shared/ui`. `axe-core` 4.14 is a dependency, used by `scripts/mockup-contrast.mjs` (text contrast by axe, icons, boundaries and focus indicators against 3:1, both themes) on mockups only. The OIDC session is kept in `sessionStorage`.

**Fixed waits.** Four `setTimeout` waits already sit in specs against the guide: `invite-page.spec.ts:87`, `invite-dialog.spec.ts:44,50`, `enroll-student-dialog.spec.ts:10` (400 ms). A lint rule would fail on them first.

**`eslint-plugin-better-tailwindcss`** (4.11 on main): the rule is now `no-unknown-classes` (was `no-unregistered-classes`). Peers: ESLint up to 10, Tailwind `^4.1.17`; `entryPoint` points at the v4 CSS file. Angular: an official setup for inline templates (`processInlineTemplates`) and `.html` (template parser). Callees `cva`, `cn`, `clsx`, `twMerge` by default; `hlm` needs a selector. Also `no-conflicting-classes` (two classes for one CSS property) and `no-deprecated-classes`. Not documented: whether classes of imported CSS (the spartan preset, `tw-animate-css`, `@custom-variant`) are recognized, which Angular bindings (`[class.x]`, `[ngClass]`) are read, performance with type-aware parsing. One local run answers these.

**Bombadil** (Antithesis, MIT, v0.8.0): a binary or `@antithesishq/bombadil` on npm, runs Chrome or Chromium; `bombadil browser test --time-limit=1m <origin>`. Specs in TypeScript: properties `always`, `eventually`, `next`, `.within(...)`; extractors read `state.document` and `state.window` in the page; action generators with `weighted`, `filter`, `when`; custom actions with full DOM access. Defaults: no uncaught exceptions, no unhandled rejections, no console errors, no HTTP 4xx/5xx. Exit codes 0 / 1 / 2 (violation); traces with screenshots; `--reproduce` (not guaranteed), `shrink` experimental.
Gaps for us:
- No hover action documented; keys only as `PressKey` with a numeric code (Tab, Escape possible). The tooltip bug was about focus (a popover's autofocus, focus returned to the trigger), which clicks and Escape reach; a hover property is out of reach unless a custom action can do it.
- Sign-in: only `--cookie` and `--header`; our session is in `sessionStorage`, so sign-in is a custom action through the Keycloak form (with `--allow-url` for the Keycloak origin), or a Keycloak SSO cookie.
- No exclude list: destructive buttons (revoke, disable, sign out) are filtered out by a custom generator.
- No axe integration: axe would be injected by an extractor.
- Determinism of random runs outside Antithesis is not documented.

## Experiment 1: the Tailwind lint (2026-11-29)

Throwaway worktree on `experiment/tailwind-lint` from `origin/main`, not pushed. `eslint-plugin-better-tailwindcss` 4.11.0 with ESLint 10, `entryPoint: src/styles/tailwind.css`, rules `no-unknown-classes`, `no-conflicting-classes`, `no-deprecated-classes`, for `.ts` (inline templates) and `.html`, specs excluded.

- **Runs:** the whole of `frontend/` in about 8 s; the spartan preset, `tw-animate-css` and the `mh-` theme tokens are recognized.
- **Planted leftovers, all caught:** an unknown token class in a `class` attribute, in a `[class]` ternary, in a `[class.x]` binding name, in `cva(...)` and in `hlm(...)`; conflicting `p-2 p-3`, `md:size-8 md:size-9`, `ring-ring ring-ring/50`, `size-4 size-5`. `hlm` needs one callee selector.
- **Missed until configured:** class strings in constants such as `REMOVE_MENTOR_BUTTON_CLASS` (`cohort-mentors.ts`, where the real leftover was): caught with a variable selector `^[A-Z_]*CLASS(ES)?$`.
- **Out of reach for any lint:** a valid class that has no effect, such as `group-hover/tip:opacity-100` after `group/tip` was removed.
- **On today's code, 31 reports:**
  - 2 real: `rounded` deprecated in v4 (`core/dev/failure-switch.ts`).
  - 12 `animate-mh-indeterminate`: a plain CSS class; declared as `@utility` it is recognized and the build passes (`detectComponentClasses` does not help).
  - 11 marker classes without styles, mostly hooks for tests (`heading`, `back`, `history`, `error`, `conflict`, `field-error`): an ignore list, or tests move to `data-testid`.
  - 6 a false positive of the plugin: a string literal in the condition of `[class.x]="v === 'assertive'"` is read as a class (`toast.service.ts`, `hlm-calendar.ts`).

## Topic 2: fixed waits in specs (reading, 2026-11-29)

The four waits: helpers that sleep after `whenStable()` (`invite-page.spec.ts` `settle`, 10 ms), after opening a dialog (`invite-dialog.spec.ts` `open`, 0 ms; `stable`, 20 ms) and between steps (`enroll-student-dialog.spec.ts` `flush`, 400 ms, used in many tests). The other specs already use `vi.useFakeTimers` (7 files) or `vi.waitFor` (26). Spellings to catch: `setTimeout` and `setInterval` called in a spec, Playwright's `waitForTimeout`. ESLint's own `no-restricted-syntax` does it with no new dependency; the `*.spec.ts` block already uses it, so the new selectors join that array (a second config object would replace it). Rewriting the four helpers is a test change, so the test engineer does it.

## Topic 4: interaction states (reading, 2026-11-29)

The agents know data states only (loading, empty, error, a role's view: `frontend-dev.md`, "Reaching states" of the `browser` skill); no interaction states anywhere. The `:focus-visible` guard of `shared/ui/tooltip/src/lib/hlm-tooltip.ts` has no test: removing it brings the bug back and nothing fails. Not checked: whether jsdom tells keyboard focus from programmatic focus for `:focus-visible`. Proposed: (a) a list in the `browser` skill, (b) behavior tests of the `shared/ui` primitives, (c) Bombadil.

## Experiment 2: Bombadil (2026-11-29)

Throwaway worktree `.claude/worktrees/experiment+bombadil` on `experiment/bombadil`, not pushed; the stack from `scripts/stack.mjs`, persona Coordinator. Bombadil 0.8.0 from npm (a Rust binary), Playwright's Chromium put on `PATH` as `chromium` (it does not find it otherwise).

**What worked:**
- Sign-in: a custom action fills the Keycloak form; the spec is gated with `.when()` on the Keycloak port, `--allow-url` for both origins.
- Properties as extractors over the live DOM: `:hover`, `:focus-visible`, `document.activeElement`, the tooltip's `role="tooltip"` and `data-state`, CDK overlay panes.
- axe-core in the page: a custom action injects its source (imported into the spec as a string) and stores the violations on `window`; an extractor reads them.
- Tab, Escape, Enter as `PressKey` codes; destructive buttons filtered from `clicks` by accessible name.
- Exit code 2 on a violation, a trace with screenshots, a readable account of each violation with the actions before it.

**The proof:** with the `:focus-visible` guard of `hlm-tooltip.ts` removed, a run started on a track page (`/tracks/<id>`, clicks in the top bar filtered out) found the bug in 2 of 3 runs, after 8 s and 3 s (not in 90 s in the third): a click on a mentor opens a popover, its "Remove" button takes autofocus, the tooltip opens. With the guard back, 2 runs of 90 s (about 1000 clicks each) gave no tooltip violation. Started on `/` with the whole app open, 4 runs of 200 s (about 2500 clicks each) never found it: random exploration spends its time in the top bar and the profile form and reached the popover 1 to 4 times per run.

**What it cost to get there (each a rule for a spec of ours):**
- Bombadil's JavaScript instrumentation breaks the Angular dev server's bundles (`window.Uint8Array is not a constructor`, no click ever happens): `--instrument-javascript=` turns it off, and with it coverage-guided exploration.
- `back` right after sign-in left the run on a page with nothing to click: dropped.
- axe during an overlay's fade-in reports text contrast of 1.1 to 2.2: wait for `document.getAnimations()` before measuring.
- A tooltip fading out is still visible: count only `data-state` other than `closed`.
- `aria-describedby` also points at dialog descriptions: count only `role="tooltip"`.
- A focus property needs "closed from inside" (Escape or a click within the overlay) and "same URL", or every click outside an open menu is a violation.
- Random typing saves garbage into the profile name (the dev data is restored on the next start).

**Found on today's code, not confirmed:**
- axe `aria-valid-attr-value`: `aria-hidden="null"` on `app-root` (and `app-toast-host`) on a track page, in several runs; a plain dialog open and close leaves no such attribute, so the sequence that causes it is not known yet.
- Focus on `body` after an overlay closed from inside: after Close or Cancel of a dialog, choosing a select or autocomplete item, "Assign" in a popover. A plain run of the Status select and of the Add mentor dialog (by mouse and keyboard) returns focus correctly, so these are sequences (an opener inside a popover that closed, for instance), still to triage.

**Coverage-guided exploration (second run, against a production build):** the instrumentation breaks only the dev server's prebundled Vite modules. Root cause: the code Bombadil injects into every script refers to the global object as `window` (`new window.Uint8Array(65536)`, `window.__bombadil__`), and rxjs's prebundled module declares a top-level `function window(windowBoundaries)` (the `window` operator), which shadows it; the production build renames or drops it. Not fixable on our side (without prebundling, rxjs's `operators/window.js` still exports `window`); upstream the fix is `globalThis`; no such issue in the tracker as of 2026-11-29. The crash is recent: until 2026-11-13 the injected code wrote `new Uint8Array(...)` (the global); `new window.Uint8Array`, `new window.Set`, `new window.Int32Array` came with PR #416 (2026-11-13, "record block hits in traces"), first released in v0.8.0 (2026-11-19), unchanged on main as of 2026-11-26. Before it, a shadowed `window` only put `__bombadil__` on the rxjs function, so the coverage of that one module was lost silently, with no crash; 0.7.10 does run on the dev server with instrumentation on (a minimal repro, an ES module with `export function window() {}`, fails on 0.8.0, passes on 0.8.0 with instrumentation off and on 0.7.10).

**Which version and build find the bug** (bug planted, free runs of 200 s from `/`, about 2200 to 2500 clicks each):

| Run | Found | Reached the "+N" popover |
|---|---|---|
| 0.8.0, dev server, instrumentation off | 0 of 4 | 1 to 4 times |
| 0.7.10, dev server, instrumentation on | 0 of 3 | 0 to 3 times |
| 0.7.10, production build, instrumentation on | 0 of 3 | 0 to 2 times |
| 0.8.0, production build, instrumentation on | 2 of 3 (2:47, 0:39) | 5 to 11 times |

0.8.0 on the production build reached deep states more often; coverage is not the reason (see **Bombadil's manual, source and guides**: it does not steer outside Antithesis). Earlier guess, from the release notes: the release notes of 0.8.0 (checked 2026-11-29) put #415 (stable block ids) and #416 (block hits) under traces, not exploration; its other changes are chrome-headless-shell (not used here; clicks per run were alike), the action tree flattened once per step (#414, #417), abstract snapshots "for future targeted fuzzing" (#418, #421). 2 of 3 against 0 of 3 on the same production build is not significant on its own (p about 0.2); the popover reached 5 to 11 times against 0 to 2 is the stronger sign. 0.7.9 and 0.7.10 also have an experimental `fuzz` command with `--parallelism`, not tried. Staying on 0.7.10 buys nothing. Three runs each is a small sample. against `ng build` served statically on :4200 (with `/api` proxied) it works, no uncaught error. Started on `/` with the whole app open and the bug planted, it found the tooltip bug in 2 of 3 runs of 200 s (at 2:47 and 0:39), against 0 of 4 without coverage. The "+N" popover was reached 5 to 11 times per run instead of 1 to 4. (The conclusion drawn then, that the poor free exploration came from the instrumentation being off, is wrong: coverage does not steer outside Antithesis.)
New axe findings in those runs, not confirmed: `target-size` (WCAG 2.2 SC 2.5.8) on the "+N" popover trigger of a track's enrollments (41.6 × 20 px), and "Students of <mentor>" buttons partly obscured (perhaps by a sticky header while scrolled).

**Not tried:** a hover-only property (no hover action: the mouse rests where the last click was); `--reproduce` of a trace; a run in CI; other personas; widths.

## Alternatives to Bombadil (reading, 2026-11-29, asked by the owner)

The unit tests run on Vitest with jsdom (`@angular/build:unit-test`); no Playwright, fast-check or Storybook in `frontend/`.
- **Quickstrom:** Bombadil's predecessor (PureScript specs), not developed. **gremlins.js:** random clicks with no properties beyond errors.
- **fast-check with Playwright** (`commands` + `asyncModelRun`): seeds, shrinking, reproducible; no coverage guidance, which is what let Bombadil reach the popover from `/`; action generation is ours to write.
- **Vitest browser mode** (Playwright provider, supported by Angular's unit-test builder): behavior tests of the `shared/ui` primitives with real focus and `:focus-visible`; deterministic; only what someone describes. fast-check sequences over one primitive fit here (a small state space needs no coverage).
- **Storybook with its Vitest and a11y addons:** stories of primitives in states, axe per story; Angular only through AnalogJS, a whole new tool.
- **Visual regression** (Playwright `toHaveScreenshot`, Lost Pixel, Chromatic): the only kind that catches a valid class with no effect, a lost dark hover, a wrong size, a token toned down on another screen; costs baselines on stable data and flakiness of fonts and animations.
- **Scripted e2e with `@axe-core/playwright`:** deterministic, but a hand-kept list of states (rejected for topic 4).
- **Commercial record-and-replay** (Meticulous and the like): not for an internal project.

## Bombadil's manual, source and guides (2026-11-29)

- **No coverage guidance outside Antithesis.** In v0.8.0 `bombadil browser test` picks each action by `TestMode::RandomWalk`: a weighted random leaf of the action tree (`lib/bombadil-browser/src/strategy.rs`). The instrumentation's edge counts go to a local map for statistics and to `antithesis_notify_coverage` (`lib/bombadil-browser/src/driver.rs`), which only the Antithesis platform uses to steer. `fuzz` runs parallel random walks with swarm testing (each run leaves out a random subset of action kinds, by seed); no coverage either. So the gap between the runs of experiment 2 is not coverage: chance on small samples, the build (dev server against production), or 0.8.0's changes to the action tree (#414, #417), not established.
- **The manual** (docs/manual in the repo, chapters introduction, getting started, specification language, workflows): short local runs while working, longer runs in CI or nightly (`antithesishq/bombadil-action`), deterministic only inside Antithesis. Workflows: `--reproduce` (same options, may diverge), `shrink` (experimental, calibrates flakiness first), `inspect` and `bombadil trace`, `--chrome-variant headless-shell` (up to 4x throughput, not tried). No best-practice chapter.
- **A skill:** `ui-property-testing` (from Cursor's pstack, ported in oh-my-claudecode PR #5068, open): rules worth taking: properties are invariants, not scripted steps; every reported violation carries a trace and is re-run twice, else it is flakiness; the explorer never edits code; a clean run reports how many states it explored.
- **A third-party guide** (wal.sh, "Bombadil for SPAs", checked against 0.7.10): a run that ends with exit 0 does not show the spec checked anything, so record per property how often its precondition held and fail when it never did; plant faults to see which properties catch them (the defaults caught 0 of 30 planted form faults, four domain properties 19); an extractor that throws aborts the run; locators by accessible name, not position; confirm a violation in a headed browser before filing it; random input rarely gets through forms, generators that know the rules do.

**Modes and options of 0.8.0 worth a spec of ours** (from the manual and `bombadil browser <command> --help`, not tried unless said):
- `fuzz` (experimental): a campaign of many short runs (`--time-limit-run`, default 30 s; `--time-limit-fuzz`, default 5 m), `--parallelism` runs at once, each run starting again from the origin; with `--swarm` each run leaves out a random subset of action kinds (no typing, no keys). It takes one origin, like `test`. For directed use it might suit better than one long `test`, since a run that drifts away is soon replaced by one starting on the screen again; experiment 4 did not show it (see there). Traces as `run-0.bin`, `run-1.bin`.
- `--coverage-symbols <file>`: writes the table of instrumented blocks (id, script, function, line) that the trace's `branches` ids refer to. With source maps, this could show whether a run executed the changed code at all: the answer to a clean run that checked nothing.
- `shrink` (experimental) and `--reproduce`: shorten a violating trace, replay it; for triage of the candidate defects and for checking a fix.
- `inspect`, and `bombadil trace --json --screenshots`: a trace an agent can read without a browser.
- `noResourceLeak` from `browser/extras/resources`: a sliding-window limit on the growth of `dom_nodes`, `js_event_listeners`, `layout_objects` or the JS heap; would catch overlays or listeners left behind on open and close (the manual advises DOM nodes or listeners over the noisy heap).
- `--width` and `--height` (default 1024 × 768): the other widths still open.
- `--chrome-variant headless-shell` (up to 4x throughput), `--chrome-virtual-time-policy` (faster timers).
- `test-external`: runs against a browser started by someone else (`--remote-debugging-port`); might reuse a session already signed in, instead of the Keycloak custom action.
- Not for us: the `terminal` driver; coverage-guided, deterministic runs exist only inside the Antithesis platform.

**Rules to take into our own instructions** (from the pstack skill, the wal.sh guide and the experiments), rather than the skill itself:
- A property is an invariant, never a scripted scenario.
- A violation is reported with its trace and replayed twice (or shrunk); one that does not come back is flakiness, not a bug.
- The agent that runs Bombadil fixes nothing; it reports.
- A clean run says what it explored: states, how often each property's precondition held, and whether the changed code ran; a property whose precondition never held fails the run.
- A new property is proven by a planted fault it catches (as the tooltip guard here).
- Extractors never throw (a throw aborts the run); elements are found by accessible name, not position.
- A violation is confirmed in a headed browser before it is filed.
- Runs start on the screens the change reaches, with what leads away filtered out (experiment 3).

**Blast radius (the owner, 2026-11-29: to be decided in the item).** Directed runs find only what is on the screens they start from. A change of a shared component, a token or a style reaches every screen that uses it, not only the one its author had in mind (the tooltip bug was in `shared/ui`). So the screens to run are derived from the change, not chosen by its author. Ways to consider: the import graph from the changed files to the routed components (Angular's route config gives each component its URL); a search of the class or token for a style change; `--coverage-symbols` after the runs, to check that the changed code was executed. Not chosen yet.

## Experiment 3: directed against free runs (2026-11-29)

Bombadil 0.8.0, production build, the tooltip's `:focus-visible` guard removed, 6 pairs of 90 s runs (the two runs of a pair in parallel), persona Coordinator. **Free:** the spec of experiment 2, started on `/`. **Directed:** the same spec started on the Software Engineering track page, with clicks in the top bar (y below 64 px, its `h-16`) filtered out; links in the page may still lead away.

| Arm | Found | First found at | "+N" clicks per run | Clicks per run |
|---|---|---|---|---|
| Free | 0 of 6 | | 0 to 2 | about 1050 |
| Directed | 6 of 6 | 0:08 to 0:33 | 24 to 87 | 680 to 1000 |

Control, guard back, directed, 2 runs of 90 s: no violation of the planted kind; one other tooltip report in one run ("5 more mentors, 2 inactive" on the "+N" trigger, still open one state after Tab, Enter, Wait opened its popover by keyboard): either the tooltip's hide delay is longer than the property allows, or a tooltip left open when a popover opens by keyboard; not triaged. Bombadil's random walk finds a bug quickly where its actions land; where to start and what to filter out is ours to choose. A free run from `/` over the whole app is not a check of anything in 90 s.

## Experiment 4: `fuzz` campaigns and coverage symbols (2026-11-30)

Bombadil 0.8.0, the tooltip guard removed, the directed spec from the track page, `browser fuzz --time-limit-fuzz=90s --time-limit-run=30s --parallelism=4`: 12 runs of 30 s per campaign.

| Campaign | Runs that found the tooltip bug | Runs with any violation |
|---|---|---|
| Plain, production build, 3 campaigns | 10, 11, 9 of 12 (30 of 36) | 12 of 12 each |
| `--swarm`, production build, 3 campaigns | 5, 3, 4 of 12 (12 of 36) | 7 to 9 of 12 |
| Plain with `--coverage-symbols`, production build | 7 of 12 | 10 of 12 |
| Plain with `--coverage-symbols`, development build served statically | 9 of 12 | 11 of 12 |

- Every campaign found it; a plain one in 83 % of its 30 s runs. Against experiment 3 this is no gain: a directed `test` of 90 s with one browser also found it 6 of 6, at 8 to 33 s, while a campaign used four browsers; its time to the first find was not measured. `test` or `fuzz` is left to the item. Swarm hurts here: a run that leaves out clicks cannot reach the popover. Swarm may help a bug that needs a rarer kind of action; not shown.
- **The development build** (`ng build --configuration development`, served statically, `/api` proxied) runs with the instrumentation on, no uncaught error: the crash is the dev server's prebundled modules only. It keeps the failure switch and Angular's dev-mode checks, so it answers the build question (7) of the handover.
- **Coverage symbols on the production build are useless:** the bundles are minified to one line, so every block is on line 1 with a mangled function name.
- **On the development build they work.** A script (job tmp `cov.mjs`, lost with the job: it maps each symbol's script and line through the build's source map to the sources on that line, and collects the `branches` of each state from `bombadil trace --json`) gave: `hlm-tooltip.ts` 2 blocks, 1 executed in each run (the other is the `stopImmediatePropagation` branch the planted `false &&` makes unreachable); `track-page` 74 of 141; `cohort-mentors` 49 of 103; `invite-dialog` 0 blocks: a lazy chunk that was never loaded is not instrumented, so absent means not executed. So "did the changed code run" is answerable per file, at line granularity, after a campaign.

## Decisions

- 2026-11-29, topic 1: the roadmap item takes the approach of the experiment: `eslint-plugin-better-tailwindcss` with `no-unknown-classes`, `no-conflicting-classes`, `no-deprecated-classes`, selectors for `hlm` and `*_CLASS` constants, and the 31 current reports worked through; marker classes against `data-testid` is decided in that change ("да, записывай").
- 2026-11-29, topic 2: ESLint's own `no-restricted-syntax` in the `*.spec.ts` block against `setTimeout`, `setInterval` and `waitForTimeout`, the four current helpers rewritten by the test engineer; topics 1 and 2 are one roadmap item ("да на оба вопроса").
- 2026-11-29, topic 3: a test of token pairs (b): a list of pairs, each with its role and threshold, computed from `tailwind.css` in both themes in the unit tests; a new role of a token adds its pair. In the same roadmap item as topics 1 and 2 ("делаем вместе").
- 2026-11-29, topic 4: postponed until Bombadil is known; a list in a skill is unreliable, an agent may leave it out ("список в скилле ненадёжен, агент может не взять его во внимание. не лучше ли будет сначала рассмотреть bombadil").
- 2026-11-30, topic 4: closed, no list of interaction states; hover, which Bombadil cannot reach (no hover action; a synthetic event sets no `:hover`), goes to the open questions of Bombadil ("закрываем тему 4, hover в открытые вопросы"). Tap not decided (whether curators use a phone is not known).
- 2026-11-30, topic 5 ("1–4 да, issue давай откроем"): (1) the way leaned toward: directed runs (`test` or `fuzz`, left to the item) from the screens a change reaches (its blast radius), on a development build served statically, with `--coverage-symbols` showing the changed code ran; (2) Bombadil is a roadmap item of its own, separate from the item of topics 1 to 3; (3) the item starts with the triage of the four candidate defects; (4) our own rules, not the pstack skill. The upstream issue is to be opened, but Bombadil's generative AI policy (docs/development/gen-ai-policy.md, and the issue template) asks that issues be written by a person, with LLM text only in a `<details>` block marked as such: the owner writes the issue, the analysis and the repro go into such a block.
- 2026-11-29: the Bombadil findings go into the roadmap item now, the rest is decided in a new session ("Запиши находки по bombadil в роадмап, досмотрим в новой сессии").

## Where it stands (handover)

- Both roadmap items written and approved by the owner on 2026-11-30 ("пункты утверждаю"): "Frontend checks in the build" (topics 1 to 3) and "Interaction regressions found before the review" (topic 5).
- Topic 4 closed (2026-11-30).
- Topic 5, open for the owner: (1) the way to lean toward, recommended after experiments 3 and 4: directed runs (`test` or `fuzz`, to the item) from the screens a change reaches (its blast radius), on a development build served statically, with `--coverage-symbols` showing the changed code ran; (2) a separate roadmap item (recommended); (3) the candidate defects, now four with the "+N" tooltip, as the item's first triage (recommended); (4) our own rules instead of the pstack skill (recommended); (5) where the spec is kept; (6) whether to open the upstream issue, draft in the job's tmp `repro/issue.md` (lost with the job: its text is the mechanism, PR #416, the `export function window() {}` repro with 0.8.0 failing and 0.7.10 passing, and `globalThis` as the fix); maybe with a hover action asked in the same pass. The build question is answered by experiment 4.
- After experiment 3, open for the owner: directed runs per changed screen as the use of Bombadil (free runs from `/` found nothing in 90 s); whether to take the `ui-property-testing` skill (MIT, by Lauren Tan; no longer in `cursor/plugins` pstack as of 2026-11-29, only in the open oh-my-claudecode PR #5068; its Playwright explorer without Bombadil is a random walk of its own; recommended: take its rules into our own instructions, not the skill).
- The throwaway worktree `.claude/worktrees/experiment+bombadil` (branch `experiment/bombadil`, not pushed) holds the spec at frontend/bombadil/spec.ts and the directed one at frontend/bombadil/spec-directed.ts; `experiment/tailwind-lint` is to be deleted by the owner.
