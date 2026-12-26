# The enrollments list in full

Branch: `feature/enrollments-list`
Roadmap item: "The enrollments list in full" (`docs/roadmap.md`, Next, 1)
Requirements approved: 2026-12-26 "утверждаю"
<!-- Only the user's explicit approval of the requirements as they stand: replace "none" with <YYYY-MM-DD> "<their words>". -->

## Scope

**Goal:** a coordinator or an administrator quickly finds a student of a track and sees the slice they need: who studies, who has finished, who started or finished recently. Today the list is 25 a page in one order, by name, active and ended together, and the screen narrows it only by cohort.

**Approach**, confirmed at the path gate:

- Search by the student's name and email, by the rules of the users list.
- A filter by status: all, active, ended. All by default.
- Sorting by the student, the start date and the end date, both ways; by the student's name by default. The headers of these columns are buttons: the first press sorts by the column, the next one turns the direction, an arrow and `aria-sort` tell the state. A name starts from A, a date from the latest. There is no unsorted state. Enrollments without an end date come last in both directions of the end date. "Cohort" and "Mentors" stay plain headers.
- On a phone, where the headers are hidden, a select offers the same sorting.
- Search, status, sorting and the chosen cohort combine, live in the URL, and are applied by the server to the whole list. A change shows the first page.
- One approach for lists: sorting is a new shared part in `frontend/src/app/shared/list/`, its parameters in the contract have a form other lists can repeat, and its behavior goes into the common rules of list pages (PLT-9). The enrollments list moves from its own URL code to the shared parts (`ListQuery`, `UrlSearch`, `SearchField`); the backend uses `SearchText`. Each list keeps its own filters, sortable columns, default order and layout: no single "table with filters" component.

**Screen scale:** the look of an existing element, approved on the real page in rounds, with no sketches and no prototype. The UI stays minimal, since the track page is redrawn next (roadmap, Next, 2).

**Out:**

- A filter by mentor and by "no mentor": they belong to the roadmap idea "Mentors as a filter of the track's enrollments". The row of filters leaves room for them.
- A filter by outcome.
- Sorting in other lists, such as users and invitations.

## Requirements

- ENR-4: search, status and order of the list; new scenarios ENR-4.8 to ENR-4.11.
- ENR-7: the search, the status filter and the order on the screen, kept when the cohort changes; no scenario.
- PLT-9: the chosen order survives a reload, and its change shows the first page; no scenario.
- Enrollments, Out of scope: the line about search, sorting and filters is reduced.

## Design

**Contract,** `GET /api/v1/tracks/{id}/enrollments` only; the response does not change:

- `q`: as in `GET /api/v1/users`, the same description and the same limit of 100 characters after trimming (400 `validation-failed` over it).
- `status`: `EnrollmentStatus`, without a default; absent means both, as on `/users`.
- `sort`: a new enum `EnrollmentSort` (`STUDENT`, `START_DATE`, `END_DATE`), default `STUDENT`. Each list has its own enum of keys.
- `direction`: a new shared parameter `components/parameters/SortDirection` with a schema of the same name (`ASC`, `DESC`), default `ASC` whatever the key. Another list repeats the pair: its own `sort` enum and this parameter. That a date starts from the latest is the client's choice, which it sends.
- All narrow together with `mentor` and `cohortId`. The operation's description states the order below. The order of checks stays: 403, 400, 404.

**Order.** `STUDENT`: the student's name, then the email, both turned by `DESC`. `START_DATE`, `END_DATE`: the date in the direction, enrollments without an end date last in both directions, then the name and the email from A whatever the direction. Then, in every order, what decides today between the enrollments of one student: active first, the end date latest first, the start date latest first, the id. The order is total, so pages never repeat or lose a row. Without the new parameters the answer is what it is today.

**Backend.** `SearchText` for the search. The order is applied in Java by the enum, as the list was ordered before: names and emails belong to `users` (decision 0001). The total is counted after the same conditions as the page. No schema change, no migration and no new index: the query is already bounded by one track. Access and audit do not change: a read, `ENROLLMENTS_READ`.

**Frontend.** The approved components are connected, not written again: `SearchField`, `SortHeader`, `SortSelect`, `NoMatches` in `frontend/src/app/shared/list/`.

- The page's own URL code for the cohort and the page gives way to `ListQuery` and `UrlSearch`. The URL holds `q`, `status`, `sort` and `direction` beside the cohort and the page, whose names stay, so that existing links work. A default is left out of the URL; an unknown value is read as the default.
- The parsing and writing of a sort is a shared part beside `sort.ts`, with the page giving its columns and default. `sort.ts` takes the generated `SortDirection` (`ASC`, `DESC`) instead of its own type of that name.
- A change of the search, the status, the order or the cohort shows page 1. A change of the cohort keeps the other three. "Clear filters" resets the search and the status only, and focus goes to the search field, since the button disappears.
- The empty texts: with a search or a status, "nothing matches", whether or not a cohort is chosen; without them, the existing texts of the track and of the cohort. PLT-9.2 (a page past the last) stays as it is.
- The counts beside the cohorts do not follow the search and the status. The dialog of a mentor's students calls the same operation without the new parameters and does not change.

## What the tests rely on

The scenarios are of the API: ENR-4.8 to ENR-4.11, in the backend, through the parameters above. ENR-7 and PLT-9 changed without a scenario: detail tests of the developer. The approved look changes no test with an id: the existing specs of the three lists pass (205).

Texts of the approved look, for the detail tests:

- Search: label "Search by name or email".
- "Status": "All", "Active", "Ended".
- Header buttons: "Student", "Start date", "End date"; `aria-sort` on the `th` of the sorted one.
- "Sort by" (phone): "Student: A to Z", "Student: Z to A", "Start: newest", "Start: oldest", "End: newest", "End: oldest".
- Nothing matches: "No students match the filters.", button "Clear filters".

## Tasks

| Task | Scenarios | Who | Status |
|---|---|---|---|
| 0. The look on the real page, `NoMatches` shared by the three lists | ENR-7, no scenario | frontend-dev | done, uncommitted |
| 1. The contract; the backend accepts the parameters and ignores them, the build green | ENR-4.8 to ENR-4.11 | backend-dev | done, uncommitted |
| 2. Red tests | ENR-4.8 to ENR-4.11 | test-engineer | done |
| 3. The search, the status and the order in the backend; slice tests of the refused parameters | ENR-4.8 to ENR-4.11 | backend-dev | done |
| 4. Sample center: on Software Engineering at least three ended enrollments, two with the same end date, so that the order by the end date can be seen; only what is missing | ENR-7, no scenario | backend-dev | done |
| 5. The controls connected, the URL through the shared parts; after 3 and 4 | ENR-7 and PLT-9, no scenario: detail tests, with specs for `NoMatches`, `SortHeader`, `SortSelect` | frontend-dev | in progress |

No stop for the owner after the backend (Decisions); the next one is the final report, or a stop that stays in a run without the usual gates.

## Partial work

<!-- Written by an agent stopped by the context budget, under a heading with its task; a fresh agent continues from it. Deleted when the task is done. -->

## Notes for later tasks

<!-- From the developers' reports ("Notes for the next task"): what a fresh agent must know and cannot see in the plan or the diff. One line each, with the task it comes from. -->

- Look, round 1: `searchText`, `statusFilter` and `sort` in `TrackEnrollments` are local signals marked by a comment; replace them with `ListQuery` / `UrlSearch`, and a change of any of them shows page 1.
- Look, round 1: `app-sort-header` goes inside a `th`, and the page sets `aria-sort` on that `th`; `app-sort-select` is the phone's select.
- Look, round 1: after "Clear filters" the button disappears and focus goes nowhere; check it in the accessibility pass.
- Look, round 2: `app-no-matches` has the input `message` and the output `clearFilters`, and renders only the text and the button; the page gives the frame.
- Look, round 2: contrast of the new controls passes in both themes. A select inside a card in the dark theme, with an empty value meaning "All", fails without the classes used here.
- Task 1: the stub is only `EnrollmentsController.listTrackEnrollments`; `EnrollmentService.listOfTrack` keeps its signature. The length of `q` is checked before the track is looked up (400 before 404). An unknown `status`, `sort` or `direction` should already give 400 by the binding rules, not tested yet.
- Task 1: the running backend still has the old code, and its `target/classes` were rebuilt under it: restart it before looking at the parameters.
- Task 2: no test with an id covers the email tie-break and the case-insensitivity of the order by the student, the escaping of `%`, `_` and `\`, the limit of 100 characters, the total under the filters, or `mentor` with the new parameters: detail tests of task 3, where no existing test of the shared `SearchText` or the mapping already covers them.
- Tasks 3 and 4: Software Engineering has three ended enrollments, for a start on 2026-12-26: Julia Webb and Lily Barnes, both 2026-11-05, and Owen Fisher, 2026-10-16. By the end date, latest first: Julia, Lily, Owen, then the active ones by name; earliest first: Owen, Julia, Lily, then the same.
- For the final report, task 3: a deviation, the order is made in Java and not in SQL (Design is corrected). Details the agent chose: Julia Webb is the third ended enrollment, graduated, so she is disabled as graduated and has left Mark Mentor's students. Repeated code from before this change, left alone: the search condition over the three columns stands four times in `UserRepository`.

## Red tests

Commit: f982202

## Decisions

<!-- One line per decision of the user, in their words. What is the agent's own stays out of this list. -->

- 2026-12-26: asked for sorting by buttons in the table's columns, "при нажатии на которые содержимое сортируется по выбранной колонке по убыванию или возрастанию".
- 2026-12-26: the path gate, after the designer's proposal as Scope holds it (all enrollments by default, no filters by mentor or outcome, sorting as a shared part, the stages): "подтверждаю цель, подход и путь, создавай ветку".
- 2026-12-26: a search for a first and a last name together is not solved here, the rule of the other lists holds: "у нас уже есть issue на это". It is GitHub issue #43, written about `/users` only.
- 2026-12-26: the search, the status and the order stay when the cohort changes, and "Clear filters" resets the search and the status, not the cohort or the order: "согласен".
- 2026-12-26: the counts beside the cohorts do not follow the search and the status: "согласен".
- 2026-12-26: all six recommendations on the review of the requirements, and a comment on issue #43 that the fix covers every list that searches people: "да, добавь комментарий в issue #43". Among them: names go from A within one date whatever the direction, and "Clear filters" is a detail with an ordinary test, not in ENR-7.
- 2026-12-26: the look, round 1: "Clear filters" gets the normal button size, and the "nothing matches" state with its button becomes a shared part used by `/users`, `/invitations` and the enrollments list, those two pages looking as before: "оба пункта. остальное всё ок". With it the short texts of the sorting options stay ("Start: newest"), and the squeezed table at 768 px waits for the track page redraw.
- 2026-12-26: rounds of the look before its approval: 2; the second only carried out the two remarks and measured contrast.
- 2026-12-26: the plan gate, and the rest without the usual gates: "утверждаю план и контракт. давай дальше по режиму без остановок, так как внешний вид и требования я утвердил, а код смотреть не буду".
  For `/usage-review`: run without the usual gates

## Handover

<!-- Overwritten before every stop for the user, not appended to: it holds the state now. The results of earlier rounds leave it; what lasts is in Decisions, the notes or the commits. A new session reads the plan and what this names, and nothing else, so keep it short and exact. -->

- Waiting for: nothing; the plan is approved, a run without the usual gates (Decisions)
- To read: this plan (Design, What the tests rely on, Tasks); `git diff api/openapi.yaml`
- Documents changed:
  - `docs/requirements/enrollments.md`: changed; ENR-4 with ENR-4.8 to ENR-4.11, ENR-7, Out of scope
  - `docs/requirements/platform.md`: changed; PLT-9
  - `api/openapi.yaml`: changed; the parameters of `GET /api/v1/tracks/{id}/enrollments`, `EnrollmentSort`, `SortDirection` (new since the last stop)
- State: the red tests are in f982202 and the backend with its sample data is committed after it; full backend verification passes (1156 tests), the tests with ids unchanged. Task 5 is in progress. The owner's backend on :8080, started at 02:38, runs the old code: the owner is asked to stop it before the screen runs
- Open questions: none
- Next: task 5 (`frontend-dev`), the screen run, the interaction run, then the record and the stop before the review

## Agents

<!-- Agents can be continued only within the session that started them; a new session starts fresh ones from this plan. Model is the `model` parameter of the call, or else the `model:` line of the agent's definition. -->

| Agent | Model | Id | Phase |
|---|---|---|---|
| reviewer | its definition | aad1089043c1dc794 | requirements review |
| frontend-dev | its definition | aa8012747e03ef56e | plan: the look, rounds 1 and 2 |
| backend-dev | its definition | a21f33821bbb9e383 | plan: the contract; implementation: tasks 3 and 4, 151k, do not continue |
| test-engineer | its definition | a09736fc883a26679 | implementation: the red tests |
