# Frontend development

Angular 22 (standalone, zoneless, signals), Tailwind CSS v4, Spartan UI, Lucide icons, Vitest, angular-eslint, Prettier, ng-openapi-gen. Node 24 via nvm (`frontend/.nvmrc`). Commands run from `frontend/`; paths in this document are relative to the repository root.

## Structure

- `frontend/src/app/core/`: infrastructure (API client, auth, interceptors).
- `frontend/src/app/shared/`: reusable components and logic. Before writing either, look there, in the feature itself and in the other features; a piece a second feature needs moves there.
- `frontend/src/app/features/<feature>/`: one lazy-loaded route tree per feature.

## API client (decision 0002)

- `ng-openapi-gen` generates the client from `api/openapi.yaml` into `frontend/src/app/core/api/` (`npm run generate:api`, run automatically before `start`, `build`, `test` and `lint`). It is gitignored; never edit or commit it.
- Calls: `inject(Api).invoke(fn, params)` with functions from `frontend/src/app/core/api/fn/**`. Load data in components with `resource()`, as in `frontend/src/app/features/shell/home.ts`. Guard `value()` with `hasValue()` (or check `error()` first): in the error state `value()` throws.
- Nullable properties (`type: [string, 'null']`) are generated as required `(string | null)`; an optional property that may be absent (for example `Me.user`) is generated as `user?: MeUser`. Handle absent and `null` separately.
- Enums are generated as string unions (`Role`, `Permission`), with `*-array.ts` helpers listing the values.

## Angular conventions

TypeScript:
- Strict type checking; prefer inference when the type is obvious; no `any` (use `unknown`).
- Comment sparingly: only non-obvious infrastructure or algorithmic points. No comments that restate the code.

Components and templates:
- Standalone components; do not set `standalone: true` (default since v20) or `changeDetection: ChangeDetectionStrategy.OnPush` (default since v22).
- Inline templates for small components; external template and style paths relative to the component file.
- `input()`, `output()`, `model()` for two-way binding; `computed()` for derived state; `linkedSignal()` for state derived from several sources that must stay in sync.
- Import only the directives and pipes the template uses, never `CommonModule`.
- Use the async pipe for observables; do not assume globals such as `new Date()` are available in templates.
- `NgOptimizedImage` for static images (not for inline base64).
- Forms: Signal Forms (`@angular/forms/signals`) for new forms; otherwise reactive forms.

State and services:
- Signals for local state, changed with `update` and `set`.
- Lazy loading for feature routes.

Accessibility:
- Must pass AXE checks and meet WCAG AA: focus management, color contrast, ARIA attributes.

## Authentication

Sign-in is OIDC Authorization Code + PKCE through `angular-auth-oidc-client`. Code is in `frontend/src/app/core/auth/`.

- The client configuration (`GET /api/v1/system/client-config`) is loaded at startup and gives the OIDC settings, the UI feature flags and the center's time zone (`timeZone`). They come from `ClientConfigService` (`frontend/src/app/core/client-config.service.ts`): the flags are false until the configuration has loaded, `timeZone` is undefined, and `todayIn` (`shared/date/today.ts`) then uses the browser's zone. Tests replace the service with a stub such as `{ invitationEmails: () => true }`.
- `accessGuard` (`canActivateChild` on the root route tree) signs the visitor in, reloads `GET /api/v1/me` on every navigation and routes by status. Child routes declare the status they are for in `data.access`; the nearest ancestor route that declares it decides. A failed load redirects to `/unavailable` with `skipLocationChange`, so the address bar keeps the requested URL, and "Retry" repeats the load for the remembered target. Do the same for any new failed-load redirect.
- Public routes, such as the invitation landing page, sit outside `accessGuard`. A secret token from a link is kept only in `sessionStorage` across sign-in (as `InvitationSession` does), never in a URL, a redirect URI or the OIDC `state`.
- `authInterceptor` adds the bearer token to same-origin `/api/` requests except the public ones: add a new public endpoint to `frontend/src/app/core/auth/api-urls.ts`.
- `errorInterceptor`: 401 starts sign-in again once (a 401 after a fresh sign-in shows the startup error); 403 `not-invited` / `access-ended` reload the caller and open the access screen; 403 `forbidden` shows a snackbar. Handle other errors in the component that made the call.
- The current user is `CurrentUserService`. Build names with `displayName()` from `frontend/src/app/core/auth/user-name.ts`.
- The local Keycloak client comes from `infra/keycloak/mentorhub-realm.json`. The frontend relies on it being a public client with PKCE S256, with `http://localhost:4200/*` (the dev server) and `http://localhost:4300/*` (the Bombadil runs) as redirect and post-logout URIs.

## Permissions and list state

- The check is `CurrentUserService.hasPermission(permission)` (typed with the generated `Permission`); use it in components instead of reading `permissions` directly.
- A route tree that needs a permission declares `canActivateChild: [requirePermission('USERS_READ')]` (`frontend/src/app/core/auth/permission.guard.ts`); users without it are redirected to `/`. It uses `canActivateChild` so it runs again between sibling child routes. The API is still the authority: a 403 `forbidden` from a page's load sends the user to `/` (the error interceptor shows the snackbar).
- List state (search, filters, order, page) lives in the URL query and the page reads it through the parts in `frontend/src/app/shared/list/`, so reload and back restore it. Write the user's text untrimmed to the URL and trim only when calling the API. Detail pages link back with the list's last query (`UsersListState`).

## Styling

- Tailwind CSS v4 and Spartan UI (owned Helm primitives in `frontend/src/app/shared/ui/`); theme tokens are in `frontend/src/styles/tailwind.css` (decision 0007).
- Components take colors, typography and shapes only from semantic theme tokens (`bg-background`, `text-foreground`, `bg-primary`, `text-mh-link`, `font-display`, ...). No literal colors or `font-family` in components: themes and brand palette stay a token change.
- A token used in a new pairing (text on a surface, an indicator on a track) adds its pair to `frontend/src/styles/theme-contrast.spec.ts`.
- Screens follow `docs/ui/guidelines.md`.
- A popover that can be open while the page scrolls uses the scroll strategy in `frontend/src/app/shared/popover/` and stays below the site bar.

## Tests

- Vitest. Replace the `Api` service via `providers` (see `frontend/src/app/features/shell/shell.spec.ts`).
- Authentication tests replace `OidcSecurityService` (see `frontend/src/app/core/auth/auth.service.spec.ts`) or `AuthService` and `CurrentUserService` (guard, interceptors, components); no test talks to a real identity provider.
- A shared piece (a pure function, a shared component, a guard factory, a handler several actions use) is tested once, in its own spec or through the one host whose scenario it serves, one test per branch. Other hosts test only that they use it.
- Assert the result (the route, what is rendered, the request sent), not how often a dependency was called, and never what exists only in a test double. Stub a signal with a signal, so the test reads its state.
- Extend a test rather than copy it.
- No fixed waits: advance fake timers past a debounce, or wait for the result (`vi.waitFor`), rather than sleeping for real time.

## Pitfalls

- CDK, Spartan UI and overlay code reached by a static import in `app.config.ts`, interceptors or guards lands in the initial bundle together with everything lazy routes use from it. Load rarely used pieces with `import()` (for example `ToastService` in `frontend/src/app/core/auth/error.interceptor.ts`) and watch the initial-size budget in the build output.
- Angular requires Node ^24.15. An older default Node fails with `EBADENGINE`, including the Angular CLI MCP server.
- Angular conventions changed recently (standalone and `OnPush` by default, signal APIs, native control flow); older examples use the previous style. Follow [Angular conventions](#angular-conventions).

## Commands

| Task | Command |
|---|---|
| Install | `npm ci` |
| Dev server on :4200 (`/api` proxied to :8080) | `npm start` |
| The whole stack for a browser check, waited for with a time limit; agents start it only this way, in the foreground with the Bash tool's timeout at 600000 | `node scripts/stack.mjs start` (from the root; `stop <token>` stops what that run started) |
| Format | `npm run format` |
| Regenerate the API client | `npm run generate:api` |

Whether a package export exists in our versions, or what it does there: ask the `api-lookup` subagent instead of relying on memory: it inspects the installed package. The procedure is in `.claude/agents/api-lookup.md`.

The Angular CLI MCP server (`.mcp.json`) offers best practices, documentation search and examples for the installed Angular version. It starts with the default Node, so the default must satisfy `.nvmrc` (`nvm alias default 24`).

## Verification

The definition of done for frontend work. Run each command exactly in this form, in separate shell calls. `~/.nvm/nvm-exec` runs the command with the Node version from `.nvmrc`:

```bash
cd frontend && ~/.nvm/nvm-exec npm run format:check
cd frontend && ~/.nvm/nvm-exec npm run lint
cd frontend && ~/.nvm/nvm-exec npm test -- --watch=false
cd frontend && ~/.nvm/nvm-exec npm run build
```

- If `node_modules` is missing, run `cd frontend && ~/.nvm/nvm-exec npm ci` first.
- Formatting failures are fixed with `cd frontend && ~/.nvm/nvm-exec npm run format`.
- Without nvm, check `node -v` (^24.15) and run the same `npm` commands directly.
