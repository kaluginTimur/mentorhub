# Screens approved on real components

Branch: `chore/ui-prototypes`
Roadmap item: none; adds one, "Shared parts of lists", first in Next

## Scope

**Goal.** The owner spends less time on the frontend stage, through fewer fixes after a look is approved; lowering the cost directly comes second. The owner approves a screen on the components the application uses, and that result is carried into the implementation instead of being built again. The process fits the scale of the change, from a button to a new view: a new screen may cost a lot, a purely visual change of list rows may not.

**Evidence.**
- `cohorts`: 5 mockup rounds, then 4 fix rounds: differences from the mockup, states it did not show (390 px with open menus and dialogs, loading, long names), taste on the live screen.
- `ui-designer` took 0.6-2.3M weighted per change that had a mockup (`.claude/usage/`).
- The trial `track-lists-prototype`: 2.14M for the rows of two lists, 54% of it the browser driven one step per call; round 2 (801k) repaired the prototype's own stand-ins; no difference between the prototype and the built page. Its brief: `git show chore/track-lists-prototype:docs/plans/track-lists-prototype.md` (a local branch, never pushed).

**Approach.** The scale is chosen at the path gate, after asking what changes: the look of elements, or the way information is presented.

| Scale | Where the owner looks | How |
|---|---|---|
| A detail: a button, a spacing, a text | The real page | The edit and the owner's look; no runs of the testing agents |
| The look of an existing element, such as list rows | The real page, with the sample center's data | Redrawn in place: no mockup, route, made-up data or copy of the current look. Guide figure: one `frontend-dev` run, 0.2-0.5M |
| A new screen, or a new way to present information | Sketches if the layout is unclear, then a prototype page on a dev-only route | The steps below |

Steps for a new screen, after the requirements gate and before the plan's approval, where the mockup is now:

1. **Sketches,** only when the layout is unclear: 3-5 grey layouts side by side on a Claude Design canvas (the artifact type "Design"), with plausible texts, columns and amounts of made-up data; desktop and the usual state only, no theme, contrast or finish; one line per layout on what it makes easier and what it costs. The owner comments on the canvas; rounds go on until the layout suits. Fallback: the same sketches in a local HTML file. When it is unclear what the screen is for, `/explore` comes first, and may use sketches too.
2. **Prototype** of the one chosen layout, in the components that will ship, without logic: the usual state first, then the states: phone, dark theme, open menus and dialogs, empty, loading, long names. New components get simple data through inputs; existing components are the real ones and work with the real backend. No fake `Api`, no simplified stand-ins. Contrast is measured in both themes before the approval: text by `axe-core` (already a dependency), icons and boundaries that it does not cover separately.
3. **Connection** after the approval: the same components are connected, not rewritten; then tests, one `manual-tester` pass, the interaction run, and the owner's final look.

During rounds the agent checks only that nothing is broken, with browser commands chained in one call and 2-4 screenshots. No unit tests and no full verification of a prototype; the keyboard and the rest of accessibility are checked once, after the approval.

**Tests and C-7.** A prototype precedes the tests but holds no behavior: no requests, no permissions. The tests are written against the page the prototype is not yet connected to, so they fail first.

**In:**
- `docs/process.md`, the skills, the definitions of `frontend-dev`, `manual-tester`, `test-engineer` and, where they need it, `ui-designer`; `.claude/README.md` (Cost and context) with the trial's figures, since its branch is local;
- in the frontend, an empty list of dev-only routes and a check that no prototype reaches the production build; prototype pages are deleted before the pull request of their change;
- the roadmap item "Shared parts of lists".

**Out:**
- Storybook: it shows a component outside the page and without the backend, and adds a second build. Considered again at the roadmap's "Frontend audit", or earlier if reaching states in the trial turns out expensive;
- extracting shared list parts, buttons or other elements: the new roadmap item and the audit;
- detailed HTML mockups by `ui-designer` while the trial lasts.

**On trial.** The first use is "The enrollments list in full". The measure: at most one fix round after the approval. The cost of sketches and of the prototype is measured there too.

**Requirements.** By the requirements index, the capabilities describe the product's behavior only; none describes the way of working, and none should.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 The list of dev-only routes: `devToolsRoutes` in `frontend/src/environments/dev-tools.ts` and `dev-tools.prod.ts` (both empty), spread into the shell's children in `frontend/src/app/app.routes.ts`; `frontend/scripts/check-prod-build.mjs` also refuses the string `dev/prototypes`, the path prefix of every prototype | `frontend-dev` | done |
| T2 `scripts/mockup-contrast.mjs` measures a page of the running application too, signed in as a persona | main session | done |
| T3 `docs/process.md`: the scale at the path gate, sketches, the prototype, the look in place, the order of checks | main session | done |
| T4 The skills `/change`, `/chore`, `/feature`, `/explore`, `/usage-review`, `browser`, the plan template; the definitions of `frontend-dev`, `test-engineer`, `ui-designer` (`manual-tester` needed no change: it compares with a mockup only when its brief names one) | main session | done |
| T5 `.claude/README.md`: the flow, and the trial's figures in Cost and context | main session | done |
| T6 The roadmap item "Shared parts of lists", first in Next | main session | done |

## Partial work

## Decisions

- 2026-12-26, the goal: "мне более важно сократить количество моего времени на этапе фронтенда, сократив количество правок, чем гнаться конкретно за перостепенным снижением стоимости напрямую. в идеале это недорогой экран прототипирования, где происходит набросок экрана, я смотрю, нравится мне или нет, делаем правки и этот результат переносится в реализацию. этот процесс хотелось бы видеть адаптированным под разный масштаб изменений - от мелкой правки кнопки до нового view/экрана."
- 2026-12-26, on cost: "существенную цену нового экрана я могу понять, но, например, сугубо визуальная правка формы рядов списка, как это было в track-lists-prototype, не должна быть дорогой."
- 2026-12-26, on tests: "юнит тесты на прототип точно не нужны, т.к. цель прототипа - это визуальное удовлетворение. разве что на прототипе должны сразу быть учтены UX нюансы вроде контраста."
- 2026-12-26, on sketches: "если я плохо понимаю, какой layout я в принципе хочу, то будет расточительно рисовать варианты в около-финальном состоянии, т.к. скорее всего придётся перебрать несколько вариантов."
- 2026-12-26: the goal, the approach (sketches in Claude Design, the prototype on a dev-only route, the reading of C-7, the trial on the enrollments list), the path `chore/ui-prototypes`, and the roadmap item "Shared parts of lists" first in Next, before the enrollments list: "подтверждаю". The item: what the lists of users and invitations repeat (the delayed search, filters in the URL, clearing filters, the previous rows kept while loading) moves to `shared/` as small parts, not one universal component, with no change of behavior; sorting comes with the enrollments list, shared at once.
- 2026-12-26, on review round 1, asked whether to fix all 13 findings, the first by a fix in `bombadil.mjs`, and to allow `mockup-contrast.mjs` on pages of the application in `.claude/settings.json`: "да, исправляй все замечания и добавь разрешение"

## Handover

- Waiting for: `/pr`; the owner accepted the change on 2026-12-26
- To read: the diff from `origin/main` (037b80f)
- Documents changed: `docs/process.md` changed (a new section **Approving a look**; the path gate, the path `chore/`, stages 1, 3, 4, 5 and 7, and the run without the usual gates refer to it); `docs/roadmap.md` changed (a new first item in Next). No guide passage added
- State: all tasks made and the 13 findings of review round 1 fixed, committed. Finding 1 was fixed in `frontend/scripts/bombadil.mjs`: `app.routes.ts` and `dev-tools.ts` take no screen by themselves. Tried: its `--dry-run` on this branch (no screen instead of 9); `check-path.mjs` with and without a prototype file; `mockup-contrast.mjs` on `/tracks`; the browser chain of a later round, started from a phone width and the dark theme. Not tried: whether a `general-purpose` agent has the canvas tools; the first use will show, and local HTML is the fallback
- After it, on the owner's remarks: the description of `ui-designer` parses as YAML again; the skill `browser` has one sign-in command and one chain for every round, addressed to `frontend-dev` only; `frontend-dev` keeps the stack and the browser session up until the look is approved; `/chore` no longer repeats the contrast rule
- Verification after the fixes, `verifier` 2026-12-26: frontend (format, lint, 720 tests, build with the check of the production build) and docs PASS, `scripts/check-path.mjs` PASS
- Open questions: none
- On approval: `/pr`, which deletes this brief
- On remarks: `/chore ui-prototypes`

## Agents

| Agent | Model | Id |
|---|---|---|
| `frontend-dev` (T1) | Sonnet | a7e11e3b28ce21ce8 |
| `reviewer` (round 1) | default | ada585f891dc6eb31 |
| `verifier` | default | a5714c0670fd8a2d3 |
