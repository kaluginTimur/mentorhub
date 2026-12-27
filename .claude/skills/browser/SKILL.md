---
name: browser
description: How an agent looks at the running app and at an approved mockup in a headless browser - playwright-cli commands, sessions per persona, sign-in, screenshots, reaching states, the restricted mockup session. Preloaded into manual-tester and frontend-dev, and into ui-designer for the mockup session only; not a task of its own.
---

The procedure for looking at the running MentorHub application and at an approved mockup. The stack must be up first (`node scripts/stack.mjs start`, as your own definition says). What you do with what you see, report it or fix it, is in your own definition.

## The browser

Run `playwright-cli` from `frontend/` with the long form `~/.nvm/nvm-exec npx playwright-cli`, one named session per persona (`-s=<persona>`), so personas do not share cookies:

```
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> open http://localhost:4200 --browser=chromium
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> snapshot --filename=../.screens/<change>/<run>/snapshot.md
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> click|fill|goto|press|select ...
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> screenshot --filename=../.screens/<change>/<run>/<screen>-<persona>-<state>.png
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> close
```

`--browser=chromium` is needed on every `open`: the default looks for Google Chrome. `<change>` is the plan's name, `<run>` the output of `date +%Y%m%d-%H%M`, taken once per run; create the folder first (`mkdir -p <repo>/.screens/<change>/<run>`). Sign in through the Keycloak form with the persona's email and `mentorhub`. Close every session when done; in rounds on a look, that is after the approval.

A snapshot is long (about 400 lines for a 35-row page): write it to a file with `--filename` and search it with `grep` or `head`, or snapshot one element (`snapshot <locator>`), never read it whole. Prefer role and text locators (`role=searchbox`, `text=Clear filters`, `role=button[name=Retry]`) over snapshot refs, which change with every snapshot and navigation. The DEV-3 switch is a native select: `select "role=combobox[name='Simulated API failures']" "<mode>"`, with the mode `normal`, `slow`, `server-error` or `offline`. After a `goto` that may redirect (sign-in, access screens), wait or snapshot again before judging the URL or the screen. Use `screenshot --full-page` for a page longer than the viewport.

Use the snapshot to find elements and see states. Take a screenshot for every screen, persona and state you judge, and read it back with `Read` to judge the look: layout, overflow, alignment, truncated text, empty areas, unreadable contrast, a state that does not match the requirements.

## A round on a look

Only for `frontend-dev`, on a brief for an in-place redraw or a prototype (**Approving a look** in `docs/process.md`). A round is one Bash call of commands joined by `&&`, then one look at its two to four screenshots. Each call reads your whole context again whatever it does: in the trial of December 2026 one step per call took 54% of the cost. Write every command out, with no variables.

Sign in once, before the first round:

```
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> open http://localhost:4200/<path> --browser=chromium && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> fill "#username" <email> && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> fill "#password" mentorhub && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> click "#kc-login"
```

Then every round, for example on a desktop in the light theme and on a phone in the dark one. It sets the width and the theme itself, since the session keeps those of the round before:

```
cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> resize 1280 800 && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> goto http://localhost:4200/<path> && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> click "role=button[name=/^Theme/]" && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> click "text=Light" && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> screenshot --full-page --filename=../.screens/<change>/<run>/desktop-light.png && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> click "role=button[name=/^Theme/]" && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> click "text=Dark" && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> resize 390 844 && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> screenshot --full-page --filename=../.screens/<change>/<run>/phone-dark.png && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> console
```

Keep the session open between rounds, and close it once the look is approved.

Contrast of a page, in both themes, is measured by `node scripts/mockup-contrast.mjs http://localhost:4200/<path> --as <email>` from the root; its header gives the options for a width and for opening a menu or a dialog first.

## Keyboard and focus steps

Numbered steps that press keys and read the focus run as one script per persona, not one command at a time: each `playwright-cli` command starts a process, about 2 s, and each look at an answer reads your whole context again (`.claude/README.md`, Cost and context). The script belongs to the run and goes with `.screens/<change>/`. How a screen looks is still judged on screenshots. Write every path out, with no variables: `guard-bash.mjs` refuses a `$` in these commands.

1. Look at the screen first, in one or two snapshots, for the names of its elements and the rows whose data fit the steps.
2. Copy the template, `cp <repo>/.claude/skills/browser/focus-steps.js <repo>/.screens/<change>/<run>/focus-<persona>.js`, and write the steps between its marks, with the brief's numbers and the brief's expected elements, never the ones you saw. The expected element is a locator that matches one element, by its role and name. Reach an element with `move('Tab')` or `focus()`, and act only with `press`, which takes the state its key leads to (`shown(dialog)`, `gone(dialog)`, `shown(page.getByText('Page 2 of 3'))`): the state must not hold before the key and must come after it, otherwise the step is `NOT RUN`. No `page.keyboard`, no `evaluate` and no `dispatchEvent` in a step; a `click` only to prepare a state the step does not test. Leave the helpers and the control as they are. Put a `page.goto` inside the step, and start with one when an earlier step can leave a dialog open.
3. Sign in, then run it under a trace, and copy the `.trace` file that `tracing-stop` names into the run folder:
   ```
   cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> tracing-start
   cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> run-code --filename=../.screens/<change>/<run>/focus-<persona>.js > ../.screens/<change>/<run>/focus-<persona>.txt
   cd <repo>/frontend && ~/.nvm/nvm-exec npx playwright-cli -s=<persona> tracing-stop
   cp <repo>/frontend/.playwright-cli/traces/<name>.trace <repo>/.screens/<change>/<run>/focus-<persona>.trace
   ```
   The verdicts are the line under `### Result` in the `.txt` file.
4. Check the run before you believe it:
   - the control step gave `FAIL` with `body`; otherwise the run is void, whatever the other steps say;
   - the trace, which Playwright writes and not the script, holds the keys of every step and the states waited for after them. This lists them under each `STEP`:
     ```
     grep -oE 'STEP [^"]+|"method":"(goto|click|dblclick|tap|fill|type|press|check|uncheck|selectOption|dispatchEvent|focus|waitForSelector|keyboard[A-Z][a-z]+|mouse(Click|Down|Up))","params":\{("strict":(true|false),?|"(url|selector|key|state|type)":"([^"\\]|\\.)*",?)*' <repo>/.screens/<change>/<run>/focus-<persona>.trace
     ```
     A step whose keys or elements are not those of the brief, with a key that no `waitForSelector` follows (a `move` has none), or with a `click`, a `mouse…` or a `dispatchEvent` on the action it tests, was written wrong: correct it and run again. An action inside `evaluate` does not show there, so this must find nothing:
     ```
     sed -n '/ STEPS/,/ END OF STEPS/p' <repo>/.screens/<change>/<run>/focus-<persona>.js | grep -nE 'evaluate|page\.keyboard|page\.mouse|dispatchEvent'
     ```
5. `NOT RUN` means that a state was not reached, or held before the key: correct the step, or report it with its reason; a key that does nothing in the app is a finding. Repeat a `FAIL` once by hand, with a screenshot, before you report it.

## Against the mockup

Only for a change that has an HTML mockup by `ui-designer`; none is made while prototypes are on trial (`docs/process.md`).

The owner approved the mockup, so a difference from it is a defect unless the plan's Design overrides it (the Design says where it decides). Owners found such differences themselves when the screen run only judged plausibility (track-mentor-students: a seam in a tint, an underline, a button).

1. Open the mockup in a session of its own, `mockup`, and only there: `playwright-cli` blocks `file:` unless the variable is set when the session starts, and the owner allowed exactly this command.
   ```
   cd <repo>/frontend && PLAYWRIGHT_MCP_ALLOW_UNRESTRICTED_FILE_ACCESS=true ~/.nvm/nvm-exec npx playwright-cli -s=mockup open file://<repo>/.screens/<change>/mockups/<screen>.html --browser=chromium
   ```
   Open nothing but the mockup in that session: it can read every local file, so `guard-bash.mjs` lets it only look at the page (no `goto`, `eval` or other navigation, script or file command; `console` reads its errors), with the options this skill uses and `--filename=` only into `../.screens/`; run the command above exactly as written, and name every session as `-s=<name>`, with no `$`, backtick, ` -s` or ` --s` elsewhere in a `playwright-cli` command, typed text included. A refusal means the command is not allowed there: do not rephrase it. Switch it between the themes with the mockup's theme button.
2. For each state of the chosen variant that the mockup shows (its headings name the state and the width), screenshot that part of the mockup (`screenshot <locator> --filename=../.screens/<change>/<run>/mockup-<state>-<width>-<theme>.png`) and the built screen in the same state, at the same width (`resize 1280 800`, `resize 390 844`) and in the same theme. Read both back. The app switches its theme in the top bar: the button named `Theme: …` opens a menu with Light, Dark and System.
3. Name every visual difference: tints and backgrounds, lines and borders, underlines and other text decoration, spacing, alignment, sizes, icons, texts. Keep both screenshots for each, and the plan's line when the Design decides it. Data that differs (other names, other counts) is not a difference.

## Reaching states

- **A role's view:** sign in as the persona who has the role.
- **Loading and error:** with the screen open, turn on the failure switch of the development mode (requirement DEV-3, `docs/requirements/development-mode.md`), then act on the screen (a reload turns the mode off). A screen's own first-load error is out of reach this way; say so rather than skip silently.
- **Empty and the rest:** make the data change in the UI (filter to nothing, revoke, accept, and so on). Change and add data whenever a scenario or a state needs it, and list every change. When the sample center could hold the state itself, say so: it is a gap in the sample data.
