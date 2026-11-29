import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  ElementRef,
  computed,
  effect,
  inject,
  linkedSignal,
  resource,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowLeft, lucidePencil } from '@ng-icons/lucide';
import { HlmBadge } from '@spartan-ng/helm/badge';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmCheckbox } from '@spartan-ng/helm/checkbox';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmLabel } from '@spartan-ng/helm/label';
import { firstValueFrom } from 'rxjs';
import { Api } from '../../core/api/api';
import { disableUser } from '../../core/api/fn/users/disable-user';
import { enableUser } from '../../core/api/fn/users/enable-user';
import { getUser } from '../../core/api/fn/users/get-user';
import { getUserHistory } from '../../core/api/fn/users/get-user-history';
import { setUserRoles } from '../../core/api/fn/users/set-user-roles';
import { updateUserProfile } from '../../core/api/fn/users/update-user-profile';
import { DisableRequest } from '../../core/api/models/disable-request';
import { HistoryEntry } from '../../core/api/models/history-entry';
import { ProfileUpdate } from '../../core/api/models/profile-update';
import { Role } from '../../core/api/models/role';
import { ROLE } from '../../core/api/models/role-array';
import { UserDetails } from '../../core/api/models/user-details';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { displayName } from '../../core/auth/user-name';
import { PROBLEM, isForbidden, problemOf } from '../../core/problem';
import { Avatar } from '../../shared/avatar/avatar';
import { ProgressBar } from '../../shared/progress-bar/progress-bar';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/confirm-dialog/confirm-dialog';
import { Loading } from '../../shared/loading/loading';
import { ProfileForm, ProfileValues } from '../../shared/profile-form/profile-form';
import { ToastService } from '../../shared/toast/toast.service';
import { Unavailable } from '../../shared/unavailable/unavailable';
import { DisableDialog, DisableDialogData } from './disable-dialog';
import { describeEntry } from './history-text';
import { REASON_LABELS, ROLE_LABELS, STATUS_LABELS } from './labels';
import { UsersListState } from './users-list-state';
import { Email } from '../../shared/email/email';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

@Component({
  selector: 'app-user-page',
  imports: [
    ProgressBar,
    Email,
    DatePipe,
    RouterLink,
    NgIcon,
    HlmButton,
    HlmCardImports,
    HlmCheckbox,
    HlmBadge,
    HlmLabel,
    Avatar,
    Loading,
    ProfileForm,
    Unavailable,
  ],
  providers: [provideIcons({ lucideArrowLeft, lucidePencil })],
  templateUrl: './user-page.html',
})
export class UserPage {
  private readonly api = inject(Api);
  private readonly dialog = inject(HlmDialogService);
  private readonly toast = inject(ToastService);
  private readonly currentUser = inject(CurrentUserService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  protected readonly listState = inject(UsersListState);

  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  private readonly routeParams = toSignal(this.route.paramMap, {
    initialValue: this.route.snapshot.paramMap,
  });
  private readonly id = computed(() => this.routeParams().get('id') ?? '');

  protected readonly user = resource({
    params: () => this.id(),
    loader: async ({ params }): Promise<UserDetails | null> => {
      if (!UUID.test(params)) {
        return null;
      }
      try {
        return await this.api.invoke(getUser, { id: params });
      } catch (error) {
        if (error instanceof HttpErrorResponse && (error.status === 404 || error.status === 400)) {
          return null;
        }
        throw error;
      }
    },
  });

  protected readonly failed = computed(
    () => !!this.user.error() && !isForbidden(this.user.error()),
  );
  protected readonly canManage = computed(() => this.currentUser.hasPermission('USERS_MANAGE'));
  protected readonly isSelf = computed(() => {
    const user = this.user.hasValue() ? this.user.value() : null;
    return !!user && this.currentUser.user()?.id === user.id;
  });

  protected readonly editing = signal(false);
  protected readonly selectedRoles = linkedSignal<UserDetails | null | undefined, Role[]>({
    source: () => (this.user.hasValue() ? this.user.value() : null),
    computation: (user) => [...(user?.roles ?? [])],
  });
  protected readonly rolesChanged = computed(() => {
    const user = this.user.hasValue() ? this.user.value() : null;
    const selected = this.selectedRoles();
    return (
      !!user &&
      (selected.length !== user.roles.length || selected.some((r) => !user.roles.includes(r)))
    );
  });
  protected readonly savingRoles = signal(false);

  protected readonly entries = signal<HistoryEntry[]>([]);
  protected readonly historyTotal = signal(0);
  protected readonly historyLoading = signal(false);
  protected readonly historyFailed = signal(false);
  private nextHistoryPage = 0;
  private historyRequest = 0;

  protected readonly roles = ROLE;
  protected readonly roleLabels = ROLE_LABELS;
  protected readonly reasonLabels = REASON_LABELS;
  protected readonly statusLabels = STATUS_LABELS;

  constructor() {
    effect(() => {
      if (isForbidden(this.user.error())) {
        void this.router.navigateByUrl('/');
      }
    });
    effect(() => {
      const id = this.id();
      untracked(() => {
        this.editing.set(false);
        this.entries.set([]);
        this.historyTotal.set(0);
        if (UUID.test(id)) {
          void this.loadHistory(true);
        }
      });
    });
  }

  protected name(user: UserDetails): string {
    return displayName(user);
  }

  protected disabledSummary(user: UserDetails): string {
    const reason = user.disabledReason ? REASON_LABELS[user.disabledReason] : '';
    return [reason, user.disabledComment].filter(Boolean).join(' — ');
  }

  protected describe(entry: HistoryEntry): string {
    return describeEntry(entry);
  }

  protected profileValues(user: UserDetails): ProfileValues {
    return user;
  }

  protected hasRole(role: Role): boolean {
    return this.selectedRoles().includes(role);
  }

  protected toggleRole(role: Role, checked: boolean): void {
    this.selectedRoles.update((current) =>
      ROLE.filter((r) => (r === role ? checked : current.includes(r))),
    );
  }

  protected resetRoles(user: UserDetails): void {
    this.selectedRoles.set([...user.roles]);
  }

  protected async loadHistory(reset: boolean): Promise<void> {
    const request = ++this.historyRequest;
    const page = reset ? 0 : this.nextHistoryPage;
    this.historyLoading.set(true);
    this.historyFailed.set(false);
    try {
      const result = await this.api.invoke(getUserHistory, { id: this.id(), page });
      if (request !== this.historyRequest) {
        return;
      }
      this.entries.update((current) => (reset ? result.items : [...current, ...result.items]));
      this.historyTotal.set(result.totalItems);
      this.nextHistoryPage = page + 1;
    } catch {
      if (request === this.historyRequest) {
        this.historyFailed.set(true);
      }
    } finally {
      if (request === this.historyRequest) {
        this.historyLoading.set(false);
      }
    }
  }

  protected saveProfile = async (body: ProfileUpdate): Promise<ProfileValues> => {
    const updated = await this.api.invoke(updateUserProfile, { id: this.id(), body });
    this.applied(updated, 'Profile saved', true);
    return updated;
  };

  protected async disable(user: UserDetails): Promise<void> {
    if (this.isSelf()) {
      return;
    }
    const ref = this.dialog.open<UserDetails, DisableDialogData>(DisableDialog, {
      contentClass: 'sm:max-w-[480px]',
      context: {
        name: this.name(user),
        save: (body: DisableRequest) => this.api.invoke(disableUser, { id: user.id, body }),
      },
    });
    const updated = await firstValueFrom(ref.closed$);
    if (updated) {
      this.applied(updated, 'User disabled', false);
      this.heading()?.nativeElement.focus();
    }
  }

  protected async enable(user: UserDetails): Promise<void> {
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[420px]',
      context: {
        title: `Enable ${this.name(user)}?`,
        text: 'They will be able to sign in again.',
        confirmLabel: 'Enable',
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    try {
      this.applied(await this.api.invoke(enableUser, { id: user.id }), 'User enabled', false);
      this.heading()?.nativeElement.focus();
    } catch (error) {
      this.showError(error, 'Could not enable the user. Try again.');
    }
  }

  protected async saveRoles(user: UserDetails): Promise<void> {
    this.savingRoles.set(true);
    try {
      const updated = await this.api.invoke(setUserRoles, {
        id: user.id,
        body: { roles: this.selectedRoles() },
      });
      this.applied(updated, 'Roles saved', true);
    } catch (error) {
      this.showError(error, 'Could not save the roles. Try again.');
    } finally {
      this.savingRoles.set(false);
    }
  }

  private applied(updated: UserDetails, message: string, refreshMe: boolean): void {
    this.user.set(updated);
    void this.loadHistory(true);
    this.toast.show(message, { duration: 5000, politeness: 'polite' });
    if (refreshMe && this.currentUser.user()?.id === updated.id) {
      this.currentUser.load().catch(() => undefined);
    }
  }

  private showError(error: unknown, fallback: string): void {
    const problem = problemOf(error);
    if (problem?.type === PROBLEM.selfLockout) {
      this.toast.show("You can't lock yourself out.", { politeness: 'assertive' });
    } else if (problem?.type === PROBLEM.lastAdmin) {
      this.toast.show('MentorHub must keep at least one active administrator.', {
        politeness: 'assertive',
      });
    } else if (problem?.status !== 403) {
      this.toast.show(fallback);
    }
  }
}
