// Development tools only: the production build replaces this file with dev-tools.prod.ts. A new tool also adds a
// string only it contains to frontend/scripts/check-prod-build.mjs, which looks for nothing else (a prototype needs
// none: its route path holds `dev/prototypes`).
import { HttpInterceptorFn } from '@angular/common/http';
import { Provider } from '@angular/core';
import { Routes } from '@angular/router';
import { DEV_TOOL } from '../app/core/dev/dev-tool';
import { failureInterceptor } from '../app/core/dev/failure-interceptor';
import { FailureSwitch } from '../app/core/dev/failure-switch';

export const devToolsProviders: Provider[] = [{ provide: DEV_TOOL, useValue: FailureSwitch }];

// last in the chain, closest to the network
export const devToolsInterceptors: HttpInterceptorFn[] = [failureInterceptor];

// Pages inside the shell that exist only in development. The prototype of a screen goes here under
// `dev/prototypes/<change>`, lazily loaded, and is removed before the pull request of its change.
export const devToolsRoutes: Routes = [];
