import { Component, computed, effect, inject, resource, viewChild } from '@angular/core';
import { Params, Router, RouterLink } from '@angular/router';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucidePlus } from '@ng-icons/lucide';
import { HlmBadge } from '@spartan-ng/helm/badge';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmLabel } from '@spartan-ng/helm/label';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { HlmTableImports } from '@spartan-ng/helm/table';
import { Api } from '../../core/api/api';
import { listUsers } from '../../core/api/fn/users/list-users';
import { Role } from '../../core/api/models/role';
import { RoleFilter } from '../../core/api/models/role-filter';
import { ROLE_FILTER } from '../../core/api/models/role-filter-array';
import { USER_STATUS } from '../../core/api/models/user-status-array';
import { UserStatus } from '../../core/api/models/user-status';
import { UserSummary } from '../../core/api/models/user-summary';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { displayName } from '../../core/auth/user-name';
import { isForbidden } from '../../core/problem';
import { Avatar } from '../../shared/avatar/avatar';
import { ProgressBar } from '../../shared/progress-bar/progress-bar';
import { keepPrevious } from '../../shared/list/keep-previous';
import { NoMatches } from '../../shared/list/no-matches';
import { ListQuery } from '../../shared/list/list-query';
import { SearchField } from '../../shared/list/search-field';
import { UrlSearch } from '../../shared/list/url-search';
import { Paginator } from '../../shared/paginator/paginator';
import { Unavailable } from '../../shared/unavailable/unavailable';
import { ROLE_LABELS, STATUS_LABELS } from './labels';
import { UsersListState } from './users-list-state';
import { Email } from '../../shared/email/email';

const PAGE_SIZE = 25;
const SEARCH_LIMIT = 100;

@Component({
  selector: 'app-users-list',
  imports: [
    ProgressBar,
    Email,
    RouterLink,
    NgIcon,
    HlmButton,
    HlmBadge,
    SearchField,
    NoMatches,
    HlmLabel,
    HlmSelectImports,
    HlmTableImports,
    Avatar,
    Paginator,
    Unavailable,
  ],
  providers: [provideIcons({ lucidePlus })],
  templateUrl: './users-list.html',
})
export class UsersList {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly dialog = inject(HlmDialogService);
  private readonly currentUser = inject(CurrentUserService);
  private readonly listState = inject(UsersListState);

  private readonly query = new ListQuery();
  protected readonly search = new UrlSearch(this.query);
  private readonly q = this.search.q;
  protected readonly status = this.query.oneOf('status', USER_STATUS, '' as const);
  protected readonly role = this.query.oneOf('role', ROLE_FILTER, '' as const);
  protected readonly pageIndex = this.query.pageIndex;
  private readonly searchField = viewChild.required(SearchField);
  protected readonly hasFilters = computed(
    () => this.q().trim() !== '' || this.status() !== '' || this.role() !== '',
  );

  protected readonly canInvite = computed(() => this.currentUser.hasPermission('USERS_INVITE'));

  protected readonly users = resource({
    params: () => ({
      q: this.q().trim().slice(0, SEARCH_LIMIT),
      status: this.status(),
      role: this.role(),
      page: this.pageIndex(),
    }),
    loader: ({ params }) =>
      this.api.invoke(listUsers, {
        q: params.q || undefined,
        status: params.status || undefined,
        role: params.role || undefined,
        page: params.page,
        size: PAGE_SIZE,
      }),
  });
  /** A failed load that is not a refusal; a refusal sends the user home. */
  protected readonly failed = computed(
    () => !!this.users.error() && !isForbidden(this.users.error()),
  );
  protected readonly loaded = keepPrevious(this.users);
  protected readonly rows = computed(() => this.loaded()?.items ?? []);

  protected readonly statuses = USER_STATUS;
  protected readonly roleFilters = ROLE_FILTER;
  protected readonly pageSize = PAGE_SIZE;
  protected readonly searchLimit = SEARCH_LIMIT;
  protected readonly statusLabels = STATUS_LABELS;
  protected readonly statusFilterLabel = (value: UserStatus | ''): string =>
    value === '' ? 'All' : STATUS_LABELS[value];
  protected readonly roleFilterText = (value: RoleFilter | ''): string =>
    value === '' ? 'Any role' : this.roleFilterLabel(value);

  constructor() {
    effect(() => {
      if (isForbidden(this.users.error())) {
        void this.router.navigateByUrl('/');
      }
    });
    effect(() => {
      const query: Params = {};
      const params = this.query.params();
      for (const key of params.keys) {
        query[key] = params.get(key);
      }
      this.listState.query.set(query);
    });
  }

  protected async invite(): Promise<void> {
    // loaded on demand: the dialog and its form code are needed only when someone invites
    const { InviteDialog } = await import('../invitations/invite-dialog');
    this.dialog.open(InviteDialog, { contentClass: 'sm:max-w-[520px]' });
  }

  protected name(user: UserSummary): string {
    return displayName(user);
  }

  protected roleLabel(role: Role): string {
    return ROLE_LABELS[role];
  }

  protected statusLabel(status: UserStatus): string {
    return STATUS_LABELS[status];
  }

  protected roleFilterLabel(role: RoleFilter): string {
    return role === 'NONE' ? 'No roles' : ROLE_LABELS[role];
  }

  protected setStatus(value: UserStatus | ''): void {
    this.query.set({ status: value || null });
  }

  protected setRole(value: RoleFilter | ''): void {
    this.query.set({ role: value || null });
  }

  protected onPage(pageIndex: number): void {
    this.query.setPage(pageIndex);
  }

  protected clearFilters(): void {
    // the button is about to disappear with the state it belongs to
    this.searchField().focus();
    this.search.clear();
    this.query.clear('q', 'status', 'role');
  }
}
