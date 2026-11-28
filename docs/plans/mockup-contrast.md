# Measured contrast of mockups

Branch: `chore/mockup-contrast`
Roadmap item: Contrast of mockups measured, not estimated: `ui-designer` has no tool to compute WCAG ratios, so its contrast in both themes is a guess until someone checks it; give every mockup a measured check of its foreground and background pairs.

## Scope

**Goal.** Every mockup of `ui-designer` comes with measured WCAG 2.2 AA contrast in both themes, instead of an estimate, so that contrast defects are caught on the mockup rather than in code, and the coordinator no longer measures contrast by hand (the `general-purpose` workaround in `/feature`).

**Approach (confirmed: the full variant).**

- A Node script, `scripts/mockup-contrast.mjs`, opens a mockup in headless Chromium through `playwright` (already installed with `@playwright/cli`), in the light and the dark theme (the script sets the `dark` class on `<html>`), and for each frame (variant × width):
  - **Text (SC 1.4.3):** the `color-contrast` rule of **axe-core**, a new devDependency pinned to an exact version.
  - **Non-text (SC 1.4.11, 3:1):** its own check, since no open-source engine has one: visible `<svg>` icons (the paint of their shapes, `<use>` symbols included `fill`/`stroke` against the background under them), the boundary of text fields, selects, checkboxes, radios and switches (native or by `role`; a button with a text label needs none, by the WCAG Understanding of 1.4.11) against the background outside, unless the control's own fill contrasts with it, and the focus indicator of each element the keyboard reaches with Tab (`outline` or a `box-shadow` ring) against its surroundings. The background is the composite of the ancestors' background colors (own walk: `axe.commons.color.getBackgroundColor` needs `axe.setup` and treats `<svg>` as an image); colors are parsed and compared with `axe.commons.color` (`Color`, `flattenColors`, `getContrast`, which parse oklch), checked by `api-lookup` in 4.14.1.
  - Output: violations and "could not be determined" (gradients, images, partial outlines) per frame and theme.
- `ui-designer` runs the script before every report; a contrast violation makes its report BLOCKED until fixed. `guard-designer-bash.mjs` allows exactly that command. `aria-hidden` does not exempt an icon (it marks the icon of an icon-only button too): an icon with text beside it in the same element is listed below 3:1 without failing, one without must reach 3:1. The browser's default focus ring (`outline-style: auto`) is exempt, as SC 1.4.11 says. The dark theme is the `dark` class on `<html>`, which the script sets.
- The `general-purpose` contrast line in `/feature` goes; the roadmap item is deleted.

**Out:** axe checks of the application's own tests; a change of the `docs/development/frontend.md` wording "WCAG AA".

**Requirements.** Searched `docs/requirements/` (all capabilities): this is agents' tooling, no behavior users or API clients see; no requirement describes it and none should.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. Verify `axe-core` latest version, `axe.commons.color` functions (background, contrast) and running axe in a Playwright page | `api-lookup` | done |
| 2. `scripts/mockup-contrast.mjs` with axe text check and the 3:1 non-text check; `axe-core` devDependency | coordinator | done |
| 3. Try it on an existing mockup under `.screens/` and on a page with planted defects (low-contrast text, icon, border, focus ring) | coordinator | done |
| 4. `ui-designer.md`: run it before every report, BLOCKED on a violation, report section; `guard-designer-bash.mjs` allows the command | coordinator | done |
| 5. `/feature`: remove the `general-purpose` contrast line; delete the roadmap item | coordinator | done |
| 6. Review and verification (docs, frontend for the dependency) | `reviewer`, `verifier` | done |

## Partial work

## Decisions

- 2026-11-28: The full variant: axe-core for text contrast, own code for 3:1 of icons, borders and focus; a contrast violation blocks the `ui-designer` report; path chore, branch `chore/mockup-contrast`.
- 2026-11-28: axe-core added as a devDependency.
- 2026-11-28: Review findings fixed as recommended ("остальное по рекомендации"): 1-7 and 9 fixed, 8 as a comment; the app's Helm field focus ring goes to the roadmap. The owner added the permission rules for the script to `.claude/settings.json` themselves.
- 2026-11-28: The Why of the mockup rounds rule in `/feature` is shortened ("первый вариант, вноси"): no figures and no contrast by hand, a pointer to `.claude/README.md`.
- 2026-11-28: The other measurement figures in the Whys of `/feature` go too, in this branch ("исправляем сейчас"); thresholds and the baselines of `/usage-review` stay.

## Handover

- Waiting for: the owner's acceptance of the branch; then a commit if asked, and `/pr`.
- To read: this brief; `git diff origin/main` and `scripts/mockup-contrast.mjs`.
- Documents changed: changed `docs/roadmap.md` (the item "Contrast of mockups measured" deleted; the item "Focus rings of 3:1" added); added `docs/plans/mockup-contrast.md` (this brief). Outside `docs/`: added `scripts/mockup-contrast.mjs`; changed `.claude/agents/ui-designer.md` (theme as the `dark` class, measured contrast step 4, report line), `.claude/hooks/guard-designer-bash.mjs` (allows the script on a mockup), `.claude/skills/feature/SKILL.md` (no `general-purpose` contrast measurement; figures removed from five Whys, each pointing to `.claude/README.md`), `.claude/README.md` (hooks table row, cost row), `.claude/settings.json` (two allow rules, added by the owner), `frontend/package.json` and lock (`axe-core` 4.14.1). No guide passage.
- State: all tasks done. Review findings 1-9 fixed, re-review without findings. Verification: docs and frontend pass (check-docs, requirements tests and trace, format, lint, 502 tests, build).
- Open questions: none.
- On approval: commit if the owner asks, then `/pr`.
- On remarks: `/chore mockup-contrast`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
