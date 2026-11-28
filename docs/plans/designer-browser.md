# ui-designer looks at its mockup in a browser

Branch: `chore/designer-browser`
Roadmap item: "`ui-designer` looks at its mockup in a browser before its report: today it cannot open a page or run its script, so a mockup can reach the owner broken (cohort-mentors: a script error left the page without a single screen) and its fit of rows and widths is estimated. It could open the mockup in a headless browser, as `manual-tester` does through the `browser` skill, check that every frame renders, and look at screenshots; the measured contrast above could then use the same means."

## Scope

**Goal.** The owner gets a mockup that its designer has already opened and checked: every variant, width and theme renders, and the fit of rows and widths is seen in screenshots rather than estimated. Today `ui-designer` has no Bash and no browser, so a broken mockup can reach the owner (cohort-mentors: a script error left the page without a single screen).

**Approach (A, confirmed).** Give `ui-designer` the path `manual-tester` already has for mockups:
- the Bash tool and the preloaded `browser` skill;
- its own PreToolUse hook on Bash that lets through only `playwright-cli` commands of the `mockup` session: opening its own `.screens/<change>/mockups/*.html` by the exact command of the skill, `screenshot` into `.screens/`, `resize`, `click` (the theme button), `snapshot`, `close`; anything else is refused (the existing restrictions of `guard-bash.mjs` on the mockup session stay);
- a step in its definition before the report: open the mockup, screenshot each variant at 1280 and 390 px in both themes, read the screenshots back, fix what is broken, and say in the report what was checked.

**Out.** Measured contrast (the neighbouring roadmap idea): it needs `eval` or a script in a session with file access, a separate security question; it stays its own roadmap item.

**Requirements.** `docs/requirements/` searched: this is the behavior of the project's agents and tooling, not of the system, so no requirement describes it and none should.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 Move the mockup-session forms (open command, allowed commands) from `guard-bash.mjs` into `lib.mjs`; allow `console` in that session | coordinator | done |
| T2 `guard-designer-bash.mjs`: `ui-designer` runs only `cd <repo>/frontend`, `mkdir -p` of its shots folder and `playwright-cli` commands of the `mockup` session, screenshots and snapshots only into `.screens/<change>/mockups/shots/` | coordinator | done |
| T3 `guard-designer-files.mjs`: a mockup loads and navigates to nothing (no URL but `#` and `data:`, no `location`, `fetch` and the like), since the designer now opens its own page in a session that can read local files | coordinator | done |
| T4 `ui-designer.md`: Bash, the `browser` skill, the Bash hook, a step that looks at the mockup before the report, and the report's line on what was checked | coordinator | done |
| T5 `browser` skill and `.claude/README.md`: who uses the mockup session, the new hook, the rule and its reason | coordinator | done |
| T6 Try the hooks on allowed and refused commands and contents; one real run of `ui-designer` on a small mockup (checkpoint: needs a restart of Claude Code) | coordinator | done |

Status: `pending`, `in progress`, `in review`, `done`. Name a task "checkpoint" when the user wants to stop after it.

## Partial work

## Decisions

- 2026-11-28: Path gate: "Подтверждаю: цель, подход A, путь chore" (goal as above, approach A: Bash for `ui-designer` under its own hook allowing only the `mockup` session commands; path chore).
- 2026-11-28: Review findings: "исправляй 1–5 и 8" (content check misses DOM APIs; its false positives; playwright without `cd frontend`; output flags; the designer's command list; manual-tester's `--filename` in the mockup session).
- 2026-11-28: Two designer hooks: "оставляем два файла" (guard-designer-files.mjs and guard-designer-bash.mjs stay separate, by tool, as guard-files.mjs and guard-bash.mjs).
- 2026-11-28: Acceptance: "принимаю, оставляем два файла, этап 8 и коммит".
- 2026-11-28: Re-review minors: "исправляй все четыре" (negative numbers and quoted text read as options; backtick in `setAttribute`; `href: '#a'` in scripts; the browser skill's line on the mockup session).

## Handover

- Waiting for: `/pr`, which the owner starts.
- To read: this brief, `git diff origin/main`, untracked `.claude/hooks/guard-designer-bash.mjs`.
- Documents changed: `docs/plans/designer-browser.md` added (this brief). No guide in `docs/development/` changed. Outside `docs/`: `.claude/agents/ui-designer.md` (Bash, `browser` skill, Bash hook, "Look at it" with its commands and options, report section), `.claude/hooks/guard-designer-bash.mjs` (new), `.claude/hooks/guard-designer-files.mjs` (content check of .html mockups), `.claude/hooks/guard-bash.mjs` and `.claude/hooks/lib.mjs` (mockup-session forms in lib; `console`; option whitelist, output only into `../.screens/` for every agent), `.claude/skills/browser/SKILL.md` (description; the mockup session's options, output and `console`), `.claude/README.md` (hook rows, rule rows).
- State: T1-T6 done. Real `ui-designer` run after the restart: opened its mockup, read the console, took 12 screenshots in both themes and widths, read them back, noticed the 1280 px frames overflow the viewport; one refusal (a `sed` edit, redone with `Edit`), after which "Look at it" says edits go through `Edit` and the page is reloaded. Verifier: PASS.
- Open questions: none.
- On approval: `/pr`. Stage 8 done: the roadmap item deleted, "or render a page" dropped from the contrast item; no guide rule; committed.
- On remarks: `/chore designer-browser`.

## Agents

| Agent | Model | Id | Context |
|---|---|---|---|
| ui-designer (trial) | sonnet | a2767255f54999a7c | 38k, done |
