# Frontend checks in the build

Branch: `chore/frontend-checks`
Roadmap item: **Frontend checks in the build** in `docs/roadmap.md`

## Scope

Goal: Tailwind classes that do not exist, conflict or are deprecated, fixed waits in `*.spec.ts`, and a theme token whose contrast drops in any of its uses fail the build (`npm run lint`, `npm test`, CI) for everyone, agents and people alike, in every file, instead of reaching the review. Out of scope: a valid class that has no effect; behavior of screens.

Approach, as the roadmap item says (explored in `explore/frontend-regressions`):

- `eslint-plugin-better-tailwindcss` with `no-unknown-classes`, `no-conflicting-classes` and `no-deprecated-classes`, selectors for `hlm` and `*_CLASS` constants, and the 31 current reports worked through; marker classes against `data-testid` is decided in this change.
- ESLint's `no-restricted-syntax` in the `*.spec.ts` block against `setTimeout`, `setInterval` and `waitForTimeout`, with the four current helpers rewritten by the test engineer.
- A unit test of token pairs, each with its role and threshold, computed from `tailwind.css` in both themes; a new role of a token adds its pair.
- The checks of the former hook check-frontend move into ESLint and the hook is deleted: `provideApiConfiguration('/')` by a `no-restricted-syntax` selector; literal colors and fonts in components by `no-restricted-classes` against arbitrary color and font values in classes (which the hook misses), and by a rule against inline styles or component stylesheets (which one, checked with `api-lookup`). The hook goes from `.claude/settings.json`, `.agents/plugins/mentorhub/hooks.json` and `.claude/README.md`. Reason: the hook runs only on an agent's Edit/Write, while lint runs for people, Bash edits and CI as well.

Capabilities searched: none touched (the roadmap item says so too). The build's checks are tooling, which no requirement describes or should.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1. `eslint-plugin-better-tailwindcss` in `frontend/eslint.config.js` (`no-unknown-classes`, `no-conflicting-classes`, `no-deprecated-classes`; entry point `src/styles/tailwind.css`; callee `hlm`, variables `^[A-Z_]*CLASS(ES)?$`), and the 31 current reports worked through: `rounded` in `core/dev/failure-switch.ts`, `animate-mh-indeterminate` as `@utility`, the 11 marker classes (as the owner decides), the 6 false positives in `[class.x]` conditions | frontend-dev (markers in tests: test-engineer) | done |
| T2. The hook's checks as ESLint rules: `provideApiConfiguration('/')`; arbitrary color and font values in classes (`no-restricted-classes`); literal colors and fonts in inline styles and component stylesheets | frontend-dev | done |
| T3. `no-restricted-syntax` in the `*.spec.ts` block against `setTimeout`, `setInterval`, `waitForTimeout`; the helpers in `invite-page.spec.ts`, `invite-dialog.spec.ts`, `enroll-student-dialog.spec.ts` rewritten without fixed waits | test-engineer (the lint rule: frontend-dev) | done |
| T4. A unit test of theme token pairs from `tailwind.css`, both themes, each pair with its role and WCAG threshold (4.5:1 text, 3:1 large text, icons, boundaries, focus) | test-engineer | done |
| T6. `--mh-progress-track` in `tailwind.css` (light as today's `primary/15`, dark darker than the surface), a shared indeterminate progress bar component in `shared/` using it, and the 13 copies replaced; the contrast pair checks `primary` on the token | frontend-dev (pair and the component's test: test-engineer) | done |
| T5. Delete the former hook check-frontend (both copies) and its entries in `.claude/settings.json`, `.agents/plugins/mentorhub/hooks.json`, `.claude/README.md`; trim `docs/development/frontend.md` where lint now holds a rule | designer | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-11-30: The owner confirmed the goal, the approach and the path `chore/frontend-checks`.
- 2026-11-30: "замену хука включаем в это изменение" — replacing `check-frontend.mjs` with lint rules is part of this change.
- 2026-11-30: marker classes without styles move to `data-testid` ("data-testid, переносим метки").
- 2026-11-30: the dark progress bar's track gets a color that meets 3:1; the `--primary` token and the test pair stay ("1, чиним дорожку").
- 2026-11-30: `@types/node` as a devDependency for the specs instead of the hand-written `styles/node-fs.d.ts` ("2, ставим @types/node").
- 2026-11-30: the earlier track decision changes after the numbers (no lighter track reaches 3:1 in dark): a theme token `--mh-progress-track`, darker than the surface in dark, used by every progress bar; and a shared progress bar component in this change ("да, делаем токен, компонент тоже в этой задаче").
- 2026-11-30: the progress bar looked at in the dark theme and accepted; the agents' details 1 to 8 of the handover stay; the guide passage on token pairs is added ("посмотрел полоску, всё ок; детали оставляем, пассаж в гайд добавляй").
- 2026-11-30: review findings fixed as recommended: variants and colors anywhere in brackets (2), selectors for `classes(() => ...)`, `host.class` and class maps (3), the token-mix pattern dropped (4), `provideApiConfiguration` with backticks and in specs (5a), the aliased timer import (6); a global stylesheet outside lint is accepted, since `tailwind.css` is the only place for colors (5b) ("да, всё по рекомендациям").
- 2026-11-30: the change accepted; the roadmap item deleted and the change committed ("принимаю, удаляй пункт и коммить").

## Handover

- Waiting for: the owner starts `/pr`.
- To read: this brief; `git diff origin/main` (uncommitted).
- Documents changed: added `docs/plans/frontend-checks.md` (this brief); changed `docs/development/frontend.md`: the `provideApiConfiguration('')` pitfall removed (lint reports it with the reason), and one passage added in **Styling**: "A token used in a new pairing (text on a surface, an indicator on a track) adds its pair to `frontend/src/styles/theme-contrast.spec.ts`." Its answers, agreed by the owner: (1) any later change that puts a token on a new background, e.g. a badge or a status color on a card; (2) a contrast drop nobody measures, as in `chore/ui-polish` and the dark progress bar here; (3) a comment in the spec is read only by whoever opens the spec, and lint cannot know pairings; (4) yes: the progress bar was 2.71:1 in dark and nobody had noticed. Outside `docs/`: `.claude/README.md` (the hook's row removed), `.claude/settings.json`, `.agents/plugins/mentorhub/hooks.json` (entries removed), both copies of the hook deleted. `.claude/agents/ui-designer.md` and decision 0007, named by `check-docs`, read and still accurate.
- State: T1 to T6 done; review: one fix round, re-review with no findings; `verifier`: frontend (format, lint, 627 tests, build) and docs (check-docs, requirements tests, trace) all pass.
- Open questions: a custom property set to a literal, `[--c:#fff]`, is not refused (re-review, minor); recommended to leave it, as it is rare and visible in review.
- On approval: `/pr` (roadmap item deleted, change committed).
- On remarks: `/chore frontend-checks`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| test-engineer | default | ae62b0e127660795f | T1 selectors, T3 helpers, T4, the pair, the progress bar spec; about 98k |
| frontend-dev | default | ada16a4918d6c0598 | T1, T2, T3 lint rule, T6; about 108k |
