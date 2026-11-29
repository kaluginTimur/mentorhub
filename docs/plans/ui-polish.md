# UI polish: dark buttons, focus rings, reduced motion, tooltips

Branch: `chore/ui-polish`
Roadmap item: four lines of **Ideas** in `docs/roadmap.md`: "Quieter buttons in the dark theme", "Focus rings of 3:1", "The indeterminate loading bar honours `prefers-reduced-motion`", "Tooltips through the Spartan tooltip in `shared/ui`".

## Scope

**Goal:** buttons that are not too bright in the dark theme, a keyboard focus that meets WCAG 2.2 AA contrast, a loading bar that respects a system request to reduce motion, and icon hints that work from the keyboard and are one shared primitive instead of long repeated class strings: the same look and behavior on every screen, in both themes. Done in one pull request, apart from the frontend audit (roadmap Next 6, variant (a) of the owner).

**Approach** (app-wide, not per screen):

1. **Dark-theme buttons:** tone down the Helm outline (`bg-input/30` with its border) and primary variants in `shared/ui` button and the theme tokens. The owner looks at before/after screenshots.
2. **Focus rings:** first measure the ring contrast of every kind of control in both themes (the way #63 measured mockup contrast), then fix the shared ring in `shared/ui` so that every control reaches 3:1 (SC 1.4.11). If the measurement shows the ring already passes, show the numbers to the owner and stop on this item.
3. **Reduced motion:** the indeterminate loading bar becomes static or slowly pulsing under `prefers-reduced-motion: reduce`, like the existing `motion-reduce:` uses.
4. **Tooltips:** a Spartan tooltip primitive in `shared/ui` replaces the CSS-only `after:content` tooltips (`features/tracks/track-page.html`, `features/enrollments/track-enrollments.ts` ×3, `features/enrollments/cohort-mentors.ts`); hints show on keyboard focus too. Check with `api-lookup` that the project's `@spartan-ng/brain` version has a tooltip before writing code; if not, stop and ask the owner.

**Guide:** `docs/ui/guidelines.md` gains one line: hints on icon buttons go only through the tooltip of `shared/ui`. The owner agreed; the four answers of the **Guides** section of `docs/README.md` come to the owner at the final stop.

**Out:** the page-size selector in paginators (contradicts `docs/ui/guidelines.md`, a change of its own); the rest of the frontend audit; any new behavior.

**Requirements:** searched all capabilities in `docs/requirements/` (identity, tracks, cohorts, enrollments, platform and the rest) for focus, motion, contrast and tooltips: none describes them, and none should, since these are UI details (`docs/README.md`). No contract, no migration.

**On merge:** the four Ideas lines are deleted from `docs/roadmap.md`.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. Reduced motion: `mh-progress-indeterminate` (`src/styles/tailwind.css`, used by every `animate-mh-indeterminate` bar) is static or slowly pulsing under `prefers-reduced-motion: reduce` | frontend-dev | done |
| 2. Dark-theme buttons: quieter outline and primary variants, app-wide; before/after screenshots in both themes | frontend-dev | done |
| 3. Focus rings: measure ring contrast of every kind of control (buttons of each variant, fields, checkbox, select, links, icon buttons) in both themes; fix the shared ring to ≥ 3:1; report the measured numbers before and after | frontend-dev | done |
| 4. Tooltips: a Helm tooltip in `shared/ui` on `@spartan-ng/brain/tooltip` (shown on hover and keyboard focus); replace the five `after:content` tooltips | frontend-dev | done |
| 5. Guide line in `docs/ui/guidelines.md`: hints on icon buttons only through the tooltip of `shared/ui` | designer | done |
| 6. The owner looks at the screens on the sample center | owner | done |
| 6a. "+N" mentors popover: equal spacing above and below each row (owner's remark) | frontend-dev | done |
| 7. Review and verification | reviewer, verifier | done |
| 8. Review findings 1–8: (1) `cohort-mentors.ts:34` and (2) `track-enrollments.ts:579` broken class leftovers; (3) dark `--primary` back to #2b6cb0, quieter fill only on the primary button in dark through its own token; (4) visible full focus ring on a focused invalid field/control; (5) comment on the side effect of `stopImmediatePropagation` in `hlm-tooltip.ts`; (6) `track-page.html:236` tooltip only when the label is hidden (below `sm`); (7) fake timers instead of `setTimeout(50)` in `cohort-mentor-cards.spec.ts`; (8) unused `data-open`, `relative`, trailing space | frontend-dev | done |
| 9. Flaky `invitations-list.spec.ts:205` (debounce under a loaded parallel run, `vi.waitFor` default timeout) | test-engineer | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-11-29: Variant (a): the four Ideas items are done now as one chore, not inside the frontend audit.
- 2026-11-29: All four items in one PR: dark-theme buttons, focus rings 3:1, reduced-motion loading bar, Spartan tooltip.
- 2026-11-29: Goal, approach and the chore path confirmed ("подтверждаю").
- 2026-11-29: Add the line about tooltips to `docs/ui/guidelines.md` ("строку в гайд добавляй").
- 2026-11-29: The dark top-bar active item's text contrast (3.31:1) is fixed in this change ("исправляем здесь").
- 2026-11-29: No tooltip on touch is accepted ("ок").
- 2026-11-29: Owner's remark: in the dark theme, the hover of outline action buttons ("Add mentor", "Add coordinator") on a card barely differs from the card; in the light theme it is a little more visible. To fix.
- 2026-11-29: Owner's remark: opening the mentors popover shows the "Remove" tooltip at once without hover, and after "+N" is clicked and its popover closed, a tooltip pops over "+N" without hover; on desktop and mobile. To fix.
- 2026-11-29: Owner's remark (`.screens/img.png`): in the mentors list opened by "+N", the space from the divider above a mentor's row to the name is much larger than below; the top and bottom spacing must be equal.
- 2026-11-29: Owner checked the tooltip fix and the "+N" popover by hand: "всё ок".
- 2026-11-29: One Idea in `docs/roadmap.md` on this branch: a list of interaction states for agents, and an exploration of Bombadil proven on the tooltip bug put back on purpose ("да, записывай").
- 2026-11-29: Fix review findings 1–8 in this change; the flaky `invitations-list.spec.ts:205` is fixed here too ("да, чини 1–8, флейк так же чиним здесь").
- 2026-11-29: The `/chore` skill gains the rule to show the developer's list of details to the owner, on this branch ("chore скилл исправляем здесь").
- 2026-11-29: The other proposed process fixes against such regressions (lint of Tailwind classes, lint of fixed waits in specs, measuring every use of a changed token) go into the roadmap together with the Bombadil item, as one improvement of the frontend development process ("внеси в roadmap как общее улучшение процесса frontend разработки").
- 2026-11-29: Keep the red ring on a focused invalid field and the dark primary button fill at 2.62:1 against the card ("1 и 2 оставляем").
- 2026-11-29: The change and the guide line with its four answers accepted; commit ("изменения принимаю, коммить").

## Handover

- Waiting for: `/pr`.
- To read: this brief; `git diff origin/main` (uncommitted) and the untracked `frontend/src/app/shared/ui/tooltip/`, `frontend/src/app/features/enrollments/cohort-mentor-cards.spec.ts`.
- Documents changed:
  - changed `docs/ui/guidelines.md`: one line under **Pages and dialogs**: "An icon button's hint is the tooltip of `shared/ui`, shown on hover and keyboard focus; never a CSS-only tooltip." Answers to the four questions:
    1. Any later feature that adds an icon button (the enrollments list in full, end of an enrollment, notes) needs a hint for it.
    2. A CSS-only `after:content` tooltip again: hover only, unreachable from the keyboard, a long class string repeated per button.
    3. A comment in `shared/ui/tooltip` is read only by someone who already found the primitive; the guidelines are read by everyone who builds a screen. No requirement or decision holds UI conventions.
    4. Yes: six copies of the CSS tooltip grew feature by feature (the roadmap line says so), each written without knowing of the others.
  - changed `docs/process.md`: the chore path says the owner decides on each detail a developer chose on its own, as the list of details of stage 5 says.
  - changed `.claude/skills/chore/SKILL.md`: **Work** gains the rule to show each developer's list of details to the user at the next stop.
  - changed `docs/roadmap.md`: a new Ideas item "Frontend regressions caught before the review" (Tailwind class lint, fixed-wait lint in specs, measuring every use of a changed token, a list of interaction states, an exploration of Bombadil). The four Ideas lines this change implements are deleted (stage 8 done).
  - added `docs/plans/ui-polish.md` (this brief).
- State: tasks 1–9 done, uncommitted. Re-review NON-BLOCKING (all eight findings fixed; remaining: `belowSm()` in `track-page.ts` moves to a shared helper only when a second component needs it). Verifier: frontend format, lint, 504/504 tests, build PASS; docs check-docs, requirements tests 64/64, trace 312/312 PASS. The check-docs reminder about `tailwind.css` (ui-designer.md:38, decision 0007, frontend.md:60): all three still accurate. Contrast: no failure on the four app snapshots in both themes (focus and text); dark `--primary` #2b6cb0 graphics 3.44:1 page, 3.12:1 card.
- Open questions: none.
- On approval: accepted and committed; next `/pr`.
- On remarks: `/chore ui-polish`: remarks to a fresh frontend-dev, then re-measure.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| frontend-dev (tasks 1-4 and the owner's remarks) | inherited | a89e572daefb29e0d | retired at 150k after the tooltip focus fix; the next task goes to a fresh agent |
| frontend-dev (task 6a) | inherited | a7531dd63daeccd76 | done |
| reviewer | inherited | a70f86442a244884b | started 2026-11-29 |
| verifier | inherited | a8e2320bbe6d1026b | done |
| frontend-dev (task 8) | inherited | a9440029d216bffc5 | done |
| test-engineer (task 9) | inherited | a7e9c7da7ecef87a4 | done |
| reviewer (re-review) | sonnet | aec59a81ec7109993 | done |
| verifier (2) | inherited | a471859306245cb05 | done |
