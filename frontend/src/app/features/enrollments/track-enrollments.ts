import { HlmTooltipImports } from '@spartan-ng/helm/tooltip';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import {
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  output,
  resource,
  signal,
  viewChild,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { NgIcon, provideIcons } from '@ng-icons/core';
import {
  lucideEllipsisVertical,
  lucideLoaderCircle,
  lucidePlus,
  lucideRotateCcw,
  lucideTriangleAlert,
  lucideUserMinus,
  lucideUserPlus,
  lucideUsers,
} from '@ng-icons/lucide';
import type { BrnOverlayState } from '@spartan-ng/brain/overlay';
import { HlmPopoverImports } from '@spartan-ng/helm/popover';
import { HlmBadge } from '@spartan-ng/helm/badge';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmDropdownMenuImports } from '@spartan-ng/helm/dropdown-menu';
import { HlmLabel } from '@spartan-ng/helm/label';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { keepPrevious } from '../../shared/list/keep-previous';
import { ListQuery } from '../../shared/list/list-query';
import { NoMatches } from '../../shared/list/no-matches';
import { SearchField } from '../../shared/list/search-field';
import { ariaSortOf, Sort, SortColumn } from '../../shared/list/sort';
import { SortHeader } from '../../shared/list/sort-header';
import { SortSelect } from '../../shared/list/sort-select';
import { UrlSearch } from '../../shared/list/url-search';
import { UrlSort } from '../../shared/list/url-sort';
import { EnrollmentSort } from '../../core/api/models/enrollment-sort';
import { EnrollmentStatus } from '../../core/api/models/enrollment-status';
import { ENROLLMENT_STATUS } from '../../core/api/models/enrollment-status-array';
import { StudentInvitationState } from './student-invitation-state';
import { Api } from '../../core/api/api';
import { endCohort } from '../../core/api/fn/cohorts/end-cohort';
import { createCohort } from '../../core/api/fn/cohorts/create-cohort';
import { addCohortEnrollments } from '../../core/api/fn/cohorts/add-cohort-enrollments';
import { assignCohortMentors } from '../../core/api/fn/cohorts/assign-cohort-mentors';
import { listCohortMentorCandidates } from '../../core/api/fn/cohorts/list-cohort-mentor-candidates';
import { removeCohortMentor } from '../../core/api/fn/cohorts/remove-cohort-mentor';
import { deleteCohort } from '../../core/api/fn/cohorts/delete-cohort';
import { listCohortCandidates } from '../../core/api/fn/cohorts/list-cohort-candidates';
import { listNewCohortCandidates } from '../../core/api/fn/cohorts/list-new-cohort-candidates';
import { listTrackCohorts } from '../../core/api/fn/cohorts/list-track-cohorts';
import { removeCohortEnrollment } from '../../core/api/fn/cohorts/remove-cohort-enrollment';
import { endEnrollment } from '../../core/api/fn/enrollments/end-enrollment';
import { returnEnrollment } from '../../core/api/fn/enrollments/return-enrollment';
import { removeEnrollmentMentor } from '../../core/api/fn/enrollments/remove-enrollment-mentor';
import { enrollStudent } from '../../core/api/fn/enrollments/enroll-student';
import { enrollNewStudent } from '../../core/api/fn/enrollments/enroll-new-student';
import { getEnrollmentInvitationLink } from '../../core/api/fn/enrollments/get-enrollment-invitation-link';
import { reissueEnrollmentInvitationLink } from '../../core/api/fn/enrollments/reissue-enrollment-invitation-link';
import { InvitationLink } from '../../core/api/models/invitation-link';
import { correctEnrollmentStudent } from '../../core/api/fn/enrollments/correct-enrollment-student';
import {
  CorrectStudentDialog,
  CorrectStudentDialogData,
  CorrectStudentFieldError,
} from './correct-student-dialog';
import { EnrollmentLinkDialog, EnrollmentLinkDialogData } from './enrollment-link-dialog';
import { listEnrollmentCandidates } from '../../core/api/fn/enrollments/list-enrollment-candidates';
import { listTrackEnrollments } from '../../core/api/fn/enrollments/list-track-enrollments';
import { Cohort } from '../../core/api/models/cohort';
import { CohortMentor } from '../../core/api/models/cohort-mentor';
import { EnrollmentMentor } from '../../core/api/models/enrollment-mentor';
import { TrackEnrollment } from '../../core/api/models/track-enrollment';
import { TrackStatus } from '../../core/api/models/track-status';
import { PROBLEM, problemOf } from '../../core/problem';
import { DATE_FORMAT, formatCalendarDate } from '../../shared/date/date-format';
import { OUTCOME_LABELS } from '../../shared/enrollment-outcome/outcome-labels';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/confirm-dialog/confirm-dialog';
import { Paginator } from '../../shared/paginator/paginator';
import { ScrollIntoViewOnChange } from '../../shared/scroll/scroll-into-view-on-change';
import { ToastService } from '../../shared/toast/toast.service';
import { BelowHeaderScrolls } from '../../shared/popover/below-header-scroll';
import { AssignmentMark } from '../tracks/assignment-mark';
import { NotSignedInMark } from '../tracks/not-signed-in-mark';
import {
  AssignCohortMentorsDialog,
  AssignCohortMentorsDialogData,
} from './assign-cohort-mentors-dialog';
import { AssignMentorDialog, AssignMentorResult } from './assign-mentor-dialog';
import {
  CohortMentorsButton,
  CohortMentorsLine,
  REMOVE_MENTOR_BUTTON_CLASS,
} from './cohort-mentors';
import { activeFirst, isInactive, mentorsText } from './cohort-mentors-text';
import { CandidateLoader, PICKER_PAGE_SIZE } from './cohort-candidate-picker';
import {
  CohortFormErrors,
  CohortFormValue,
  CohortStudentsDialog,
  CohortStudentsDialogData,
} from './cohort-dialogs';
import { EndEnrollmentDialog, EndEnrollmentDialogData } from './end-enrollment-dialog';
import { OutcomeBadge } from '../../shared/enrollment-outcome/outcome-badge';
import { EnrollStudentDialog, EnrollStudentDialogData } from './enroll-student-dialog';
import { CurrentUserService } from '../../core/auth/current-user.service';
import { Email } from '../../shared/email/email';
import { firstValueFrom } from 'rxjs';

interface ActionMenuItem {
  key: string;
  label: string;
  testId: string;
  destructive?: boolean;
}

const PAGE_SIZE = 25;
const PAGE_PARAM = 'enrollmentsPage';
const COHORT_PARAM = 'cohort';
const NO_COHORTS: Cohort[] = [];
const SEARCH_LIMIT = 100;

type StatusFilter = EnrollmentStatus | '';
const STATUS_FILTER_LABELS: Record<StatusFilter, string> = {
  '': 'All',
  ACTIVE: 'Active',
  ENDED: 'Ended',
};

const DEFAULT_SORT: Sort<EnrollmentSort> = { by: 'STUDENT', direction: 'ASC' };
// Short, so that the chosen one is not cut in the phone's half-width select.
const DATE_OPTIONS = (name: string) => ({ DESC: `${name}: newest`, ASC: `${name}: oldest` });
const SORT_COLUMNS: Record<EnrollmentSort, SortColumn<EnrollmentSort>> = {
  STUDENT: {
    key: 'STUDENT',
    label: 'Student',
    first: 'ASC',
    options: { ASC: 'Student: A to Z', DESC: 'Student: Z to A' },
  },
  START_DATE: {
    key: 'START_DATE',
    label: 'Start date',
    first: 'DESC',
    options: DATE_OPTIONS('Start'),
  },
  END_DATE: { key: 'END_DATE', label: 'End date', first: 'DESC', options: DATE_OPTIONS('End') },
};

const HEADER_ITEMS: ActionMenuItem[] = [
  { key: 'create', label: 'Create cohort', testId: 'track-actions-create-cohort' },
  { key: 'enroll', label: 'Enroll student', testId: 'track-actions-enroll' },
];
const ADD_STUDENTS_ITEM: ActionMenuItem = {
  key: 'add',
  label: 'Add students',
  testId: 'cohort-menu-add-students',
};
const ASSIGN_MENTORS_ITEM: ActionMenuItem = {
  key: 'mentors',
  label: 'Assign mentors',
  testId: 'cohort-menu-assign-mentors',
};
const END_COHORT_ITEM: ActionMenuItem = {
  key: 'end',
  label: 'End cohort',
  testId: 'cohort-menu-end',
};
const DELETE_ITEM: ActionMenuItem = {
  key: 'delete',
  label: 'Delete',
  testId: 'cohort-menu-delete',
  destructive: true,
};
const END_ITEM: ActionMenuItem = {
  key: 'end',
  label: 'End enrollment',
  testId: 'enrollment-menu-end',
};
const ASSIGN_ITEM: ActionMenuItem = {
  key: 'assign',
  label: 'Assign mentor',
  testId: 'enrollment-menu-assign-mentor',
};

const CORRECT_ITEM: ActionMenuItem = {
  key: 'correct',
  label: 'Correct student',
  testId: 'enrollment-menu-correct',
};
const COPY_LINK_ITEM: ActionMenuItem = {
  key: 'copy-link',
  label: 'Copy link',
  testId: 'enrollment-menu-copy-link',
};
const NEW_LINK_ITEM: ActionMenuItem = {
  key: 'new-link',
  label: 'New link',
  testId: 'enrollment-menu-new-link',
};

const studentsText = (n: number) => `${n} ${n === 1 ? 'student' : 'students'}`;
const enrollmentsText = (n: number) => `${n} ${n === 1 ? 'enrollment' : 'enrollments'}`;

/** The enrollments of a track and its cohorts, for a user with ENROLLMENTS_READ (ENR-7, COH-8). */
@Component({
  selector: 'app-track-enrollments',
  imports: [
    HlmTooltipImports,
    ScrollIntoViewOnChange,
    Email,
    DatePipe,
    NgTemplateOutlet,
    NgIcon,
    HlmButton,
    HlmCardImports,
    AssignmentMark,
    NotSignedInMark,
    StudentInvitationState,
    CohortMentorsButton,
    CohortMentorsLine,
    HlmBadge,
    OutcomeBadge,
    HlmPopoverImports,
    Paginator,
    HlmDropdownMenuImports,
    HlmLabel,
    HlmSelectImports,
    SearchField,
    NoMatches,
    SortHeader,
    SortSelect,
    RouterLink,
  ],
  providers: [
    provideIcons({
      lucideEllipsisVertical,
      lucideLoaderCircle,
      lucidePlus,
      lucideRotateCcw,
      lucideTriangleAlert,
      lucideUserMinus,
      lucideUserPlus,
      lucideUsers,
    }),
  ],
  template: `
    <div
      hlmCard
      class="scroll-mt-20 overflow-visible"
      data-testid="enrollments-card"
      data-focus-region
      [appScrollIntoViewOnChange]="pageIndex()"
    >
      <div hlmCardHeader class="items-center">
        <h2 hlmCardTitle tabindex="-1" data-focus-fallback class="font-bold outline-none">
          Enrollments
        </h2>
        @if (canChange()) {
          <div hlmCardAction class="row-span-1 flex items-center gap-2 self-center">
            <div class="hidden items-center gap-2 md:flex">
              <button
                hlmBtn
                variant="outline"
                size="sm"
                type="button"
                data-testid="create-cohort"
                (click)="createCohortDialog()"
              >
                <ng-icon name="lucideUsers" aria-hidden="true" />
                Create cohort
              </button>
              <button
                hlmBtn
                variant="outline"
                size="sm"
                type="button"
                data-testid="enroll-student"
                (click)="enroll()"
              >
                <ng-icon name="lucidePlus" aria-hidden="true" />
                Enroll student
              </button>
            </div>
            <button
              type="button"
              class="md:hidden inline-flex size-11 items-center justify-center rounded-md text-muted-foreground transition-colors outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring aria-expanded:bg-muted aria-expanded:text-foreground"
              [hlmDropdownMenuTrigger]="headerMenu"
              align="end"
              aria-label="Track actions"
              data-testid="track-actions-menu"
            >
              <ng-icon name="lucideEllipsisVertical" size="18" aria-hidden="true" />
            </button>
            <ng-template #headerMenu>
              <hlm-dropdown-menu class="w-48">
                @for (item of headerItems; track item.key) {
                  <button
                    type="button"
                    hlmDropdownMenuItem
                    class="min-h-11 md:min-h-8"
                    [variant]="item.destructive ? 'destructive' : 'default'"
                    [attr.data-testid]="item.testId"
                    (triggered)="onHeaderAction(item.key)"
                  >
                    {{ item.label }}
                  </button>
                }
              </hlm-dropdown-menu>
            </ng-template>
          </div>
        }
      </div>
      <div hlmCardContent class="space-y-3" [attr.aria-busy]="enrollments.isLoading()">
        @if (enrollments.error()) {
          <div class="flex flex-wrap items-center gap-3">
            <p role="alert" class="text-sm text-destructive">Could not load the enrollments.</p>
            <button hlmBtn variant="outline" size="sm" type="button" (click)="enrollments.reload()">
              Retry
            </button>
          </div>
        }
        @if (cohorts.error()) {
          <div class="flex flex-wrap items-center gap-3">
            <p class="text-sm text-destructive">Could not load the cohorts.</p>
            <button hlmBtn variant="outline" size="sm" type="button" (click)="cohorts.reload()">
              Try again
            </button>
          </div>
        }
        <div [class]="hasCohorts() ? 'md:grid md:grid-cols-[17.5rem_minmax(0,1fr)] md:gap-6' : ''">
          @if (hasCohorts()) {
            <nav
              aria-label="Cohorts"
              data-testid="cohort-list"
              class="hidden min-w-0 border-e border-border pe-4 md:block"
            >
              <h3 class="mb-2 text-sm font-bold">Cohorts</h3>
              <ul class="flex flex-col gap-1">
                <li [class]="rowFrame(selectedCohort() === null)">
                  <div class="flex items-center">
                    <button
                      type="button"
                      data-testid="cohort-all"
                      class="flex min-w-0 flex-1 flex-col rounded-md px-2.5 py-2 text-start outline-none focus-visible:ring-2 focus-visible:ring-ring"
                      [attr.aria-current]="selectedCohort() === null ? 'true' : null"
                      (click)="choose(null)"
                    >
                      <span class="font-semibold">
                        @if (selectedCohort() === null) {
                          <span aria-hidden="true">✓ </span>
                        }
                        All enrollments
                      </span>
                      <span class="text-xs" [class]="subtle(selectedCohort() === null)">{{
                        enrollmentsText(totalEnrollments())
                      }}</span>
                    </button>
                  </div>
                </li>
                @for (c of cohortItems(); track c.id) {
                  @let on = selectedCohort()?.id === c.id;
                  <li data-focus-item [class]="rowFrame(on)">
                    <div class="flex items-center">
                      <button
                        type="button"
                        data-testid="cohort-item"
                        data-focus-replacement
                        class="flex min-w-0 flex-1 flex-col rounded-md px-2.5 py-2 text-start outline-none focus-visible:ring-2 focus-visible:ring-ring"
                        [attr.data-cohort-id]="c.id"
                        [attr.aria-current]="on ? 'true' : null"
                        (click)="choose(c.id)"
                      >
                        <span class="font-semibold break-words">
                          @if (on) {
                            <span aria-hidden="true">✓ </span>
                          }
                          {{ c.name }}
                        </span>
                        <span class="text-xs" [class]="subtle(on)"
                          >Starts {{ c.startDate | date: dateFormat }} ·
                          {{ studentsText(c.enrollmentCount)
                          }}{{ c.endedEnrollmentCount > 0 ? ',' : '' }}
                          @if (c.endedEnrollmentCount > 0) {
                            <b class="font-semibold text-foreground"
                              >{{ c.endedEnrollmentCount }} ended</b
                            >
                          }
                        </span>
                      </button>
                      @if (on && canChange()) {
                        <ng-container
                          *ngTemplateOutlet="cohortActions; context: { $implicit: c }"
                        />
                      }
                    </div>
                    @if (c.mentors.length > 0) {
                      <app-cohort-mentors-button
                        class="ms-1.5 me-2"
                        [cohort]="c"
                        [onItem]="on"
                        [canRemove]="canChange()"
                        (remove)="removeCohortMentorDialog(c, $event)"
                      />
                    } @else if (c.enrollmentCount > 0 || c.endedEnrollmentCount === 0) {
                      <span class="block px-3.5 pb-2 text-xs" [class]="subtle(on)">No mentors</span>
                    }
                  </li>
                }
              </ul>
            </nav>
          }
          <div class="relative min-w-0 space-y-3">
            @if (hasCohorts()) {
              <div class="space-y-2 md:hidden">
                <div class="flex items-end gap-1.5">
                  <div class="flex min-w-0 flex-1 flex-col gap-2">
                    <label for="cohort-select" class="text-sm font-medium">Cohort</label>
                    <select
                      id="cohort-select"
                      data-testid="cohort-select"
                      class="h-11 w-full min-w-0 rounded-md border border-input bg-transparent px-2.5 text-base shadow-xs outline-none focus-visible:border-ring focus-visible:ring-2 focus-visible:ring-ring dark:bg-input/30"
                      (change)="choose($any($event.target).value || null)"
                    >
                      <option value="" [selected]="selectedCohort() === null">
                        All enrollments ({{ totalEnrollments() }})
                      </option>
                      @for (c of cohortItems(); track c.id) {
                        <option [value]="c.id" [selected]="selectedCohort()?.id === c.id">
                          {{ c.name }} - {{ countsText(c) }}
                        </option>
                      }
                    </select>
                  </div>
                  @if (selectedCohort(); as c) {
                    @if (canChange()) {
                      <ng-container *ngTemplateOutlet="cohortActions; context: { $implicit: c }" />
                    }
                  }
                </div>
                @if (selectedCohort(); as c) {
                  <p data-testid="cohort-info" class="text-sm text-muted-foreground">
                    Starts {{ c.startDate | date: dateFormat }} ·
                    {{ countsText(c) }}
                  </p>
                }
              </div>
            }
            @if (selectedCohort(); as c) {
              <app-cohort-mentors-line
                data-focus-item="chosen-cohort"
                [cohort]="c"
                [canRemove]="canChange()"
                (remove)="removeCohortMentorDialog(c, $event)"
              />
            }
            <div class="grid grid-cols-2 items-end gap-3 md:flex md:flex-wrap md:gap-4">
              <app-search-field
                class="col-span-2 md:min-w-56 md:flex-1"
                inputId="enrollments-search"
                label="Search by name or email"
                [maxLength]="searchLimit"
                [value]="search.text()"
                (valueChange)="search.onInput($event)"
              />
              <div class="flex min-w-0 flex-col gap-2.5 md:w-44">
                <label hlmLabel for="enrollments-status">Status</label>
                <hlm-select
                  [value]="statusFilter()"
                  [itemToString]="statusText"
                  (valueChange)="setStatus($event ?? '')"
                >
                  <!-- In the card's dark theme the muted text of "All" (no value to the select) and of the chevron under the pointer are below AA. -->
                  <hlm-select-trigger
                    buttonId="enrollments-status"
                    class="w-full dark:data-placeholder:text-foreground dark:hover:[&>ng-icon]:text-foreground"
                  >
                    <hlm-select-value placeholder="All" />
                  </hlm-select-trigger>
                  <hlm-select-content *hlmSelectPortal>
                    @for (s of statusFilters; track s) {
                      <hlm-select-item [value]="s">{{ statusText(s) }}</hlm-select-item>
                    }
                  </hlm-select-content>
                </hlm-select>
              </div>
              <app-sort-select
                class="min-w-0 md:hidden"
                inputId="enrollments-sort"
                [columns]="sortOptions"
                [sort]="sort()"
                (sortChange)="urlSort.set($event)"
              />
            </div>
            <!-- The indicator lies over the results, so that loading moves nothing; it follows the scroll. -->
            <div class="relative" [class.min-h-24]="enrollments.isLoading()">
              @if (enrollments.isLoading()) {
                <div class="pointer-events-none absolute inset-0 z-10">
                  <div role="status" class="sticky top-20 flex justify-center pt-10">
                    <div
                      class="flex size-12 items-center justify-center rounded-full bg-card/90 shadow-md ring-1 ring-border"
                    >
                      <ng-icon
                        name="lucideLoaderCircle"
                        size="28"
                        class="animate-spin text-primary motion-reduce:animate-none"
                        aria-hidden="true"
                      />
                      <span class="sr-only">Loading enrollments</span>
                    </div>
                  </div>
                </div>
              }
              <div class="space-y-3">
                @if (loaded(); as page) {
                  @if (page.items.length > 0) {
                    <table class="w-full text-sm md:table-fixed max-md:block">
                      <colgroup class="max-md:hidden">
                        <col class="w-[30%]" />
                        <col class="w-26" />
                        <col class="w-26" />
                        @if (hasCohorts()) {
                          <col class="w-[16%]" />
                        }
                        <col />
                        @if (canChange()) {
                          <col class="w-14" />
                        }
                      </colgroup>
                      <thead class="max-md:hidden">
                        <tr
                          class="border-b border-border text-[11px] font-normal tracking-wider text-muted-foreground uppercase"
                        >
                          <th
                            scope="col"
                            class="pb-1.5 text-start font-normal"
                            [attr.aria-sort]="ariaSort(sort(), 'STUDENT')"
                          >
                            <app-sort-header
                              [column]="sortColumns.STUDENT"
                              [sort]="sort()"
                              (sortChange)="urlSort.set($event)"
                            />
                          </th>
                          <th
                            scope="col"
                            class="pb-1.5 text-start font-normal"
                            [attr.aria-sort]="ariaSort(sort(), 'START_DATE')"
                          >
                            <app-sort-header
                              [column]="sortColumns.START_DATE"
                              [sort]="sort()"
                              (sortChange)="urlSort.set($event)"
                            />
                          </th>
                          <th
                            scope="col"
                            class="pb-1.5 text-start font-normal"
                            [attr.aria-sort]="ariaSort(sort(), 'END_DATE')"
                          >
                            <app-sort-header
                              [column]="sortColumns.END_DATE"
                              [sort]="sort()"
                              (sortChange)="urlSort.set($event)"
                            />
                          </th>
                          @if (hasCohorts()) {
                            <th scope="col" class="pb-1.5 text-start font-normal">Cohort</th>
                          }
                          <th scope="col" class="pb-1.5 text-start font-normal">Mentors</th>
                          @if (canChange()) {
                            <th scope="col" class="pb-1.5 text-end font-normal">
                              <span class="sr-only">Actions</span>
                            </th>
                          }
                        </tr>
                      </thead>
                      <tbody class="max-md:block">
                        @for (e of page.items; track e.id) {
                          <tr
                            data-focus-item
                            class="border-b border-border last:border-b-0 max-md:relative max-md:flex max-md:flex-col max-md:gap-1.5 max-md:py-3"
                          >
                            <td class="min-w-0 py-2.5 pe-3 align-middle max-md:py-0 max-md:pe-12">
                              <div class="flex min-w-0 flex-col gap-1">
                                <div class="flex flex-wrap items-center gap-2">
                                  @if (canOpenUsers()) {
                                    <a
                                      data-testid="student-link"
                                      class="font-medium wrap-anywhere text-mh-link hover:text-mh-link-hover hover:underline focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                                      [routerLink]="['/users', e.student.id]"
                                      >{{ e.student.name }}</a
                                    >
                                  } @else {
                                    <span class="font-medium wrap-anywhere">{{
                                      e.student.name
                                    }}</span>
                                  }
                                  @if (e.outcome) {
                                    <app-outcome-badge [outcome]="e.outcome" />
                                  }
                                  @if (e.status === 'ACTIVE' && e.student.disabled) {
                                    <app-assignment-mark label="Disabled" />
                                  }
                                  @if (e.status === 'ACTIVE' && !e.student.studentRole) {
                                    <app-assignment-mark label="No student role" />
                                  }
                                  @if (e.status === 'ACTIVE' && !e.student.signedIn) {
                                    <app-not-signed-in-mark />
                                  }
                                </div>
                                <span
                                  class="block truncate font-mono text-xs text-muted-foreground"
                                  [attr.title]="e.student.email"
                                  >{{ e.student.email }}</span
                                >
                                @if (
                                  canEnroll() && e.status === 'ACTIVE' && e.invitation;
                                  as invitation
                                ) {
                                  <app-student-invitation-state [invitation]="invitation" />
                                }
                              </div>
                            </td>
                            <td class="py-2.5 pe-3 align-middle text-muted-foreground max-md:py-0">
                              <span class="md:hidden">Started </span>
                              <time [attr.datetime]="e.startDate">{{
                                e.startDate | date: dateFormat
                              }}</time>
                            </td>
                            <td
                              class="py-2.5 pe-3 align-middle text-muted-foreground max-md:py-0"
                              [class.max-md:hidden]="!e.endDate"
                            >
                              @if (e.endDate) {
                                <span class="md:hidden">Ended </span>
                                <time [attr.datetime]="e.endDate">{{
                                  e.endDate | date: dateFormat
                                }}</time>
                              } @else {
                                <span aria-hidden="true">—</span>
                                <span class="sr-only">Not ended</span>
                              }
                            </td>
                            @if (hasCohorts()) {
                              <td class="py-2.5 pe-3 align-middle max-md:py-0">
                                <span class="md:hidden">Cohort: </span>
                                <span
                                  data-testid="enrollment-cohort"
                                  class="inline-flex max-w-full items-center rounded-full border px-2 py-0.5 align-middle text-xs font-medium"
                                  [class]="
                                    e.cohort
                                      ? 'border-transparent bg-secondary text-secondary-foreground'
                                      : 'border-border text-muted-foreground'
                                  "
                                  ><span class="truncate">{{
                                    e.cohort?.name ?? 'No cohort'
                                  }}</span></span
                                >
                              </td>
                            }
                            <td class="py-2.5 pe-3 align-middle max-md:py-0">
                              <div
                                #mg
                                role="group"
                                aria-label="Mentors"
                                class="relative flex min-w-0 flex-wrap items-center gap-x-2 gap-y-0.5 text-sm text-muted-foreground"
                              >
                                @let ms = ordered(e.mentors);
                                @if (ms.length > 0) {
                                  @let first = ms[0];
                                  <span class="shrink-0 md:hidden">{{
                                    ms.length > 1 ? 'Mentors:' : 'Mentor:'
                                  }}</span>
                                  <hlm-popover
                                    [scrollStrategy]="scrolls.for(e.id + ':first')"
                                    [attachTo]="mg"
                                    class="min-w-0"
                                    align="start"
                                    sideOffset="6"
                                    [state]="popoverState(e.id, first.id)"
                                    (stateChanged)="onPopover(e.id, first.id, $event)"
                                  >
                                    <button
                                      hlmPopoverTrigger
                                      type="button"
                                      class="flex max-w-full min-w-0 items-center gap-2 rounded-sm text-start text-muted-foreground hover:text-foreground hover:underline focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                                      [hlmTooltip]="isMarked(first) ? markOnly(first) : ''"
                                      [tooltipDisabled]="popoverState(e.id, first.id) === 'open'"
                                      [attr.aria-label]="mentorLabel(first)"
                                    >
                                      <span>{{ first.name }}</span>
                                      @if (isMarked(first)) {
                                        <ng-icon
                                          name="lucideTriangleAlert"
                                          size="14"
                                          class="shrink-0 !text-mh-warning-soft-foreground opacity-100"
                                          aria-hidden="true"
                                        />
                                      }
                                      @if (first.throughCohort) {
                                        <span
                                          class="inline-flex shrink-0 items-center"
                                          title="Through cohort"
                                          aria-hidden="true"
                                          ><ng-icon name="lucideUsers" size="14"
                                        /></span>
                                      }
                                      <span class="sr-only">{{ markText(first) }}</span>
                                    </button>
                                    <hlm-popover-content
                                      *hlmPopoverPortal
                                      class="max-h-[inherit] w-72 max-w-[calc(100vw-2rem)] overflow-y-auto p-3"
                                      [attr.aria-label]="'Mentors of ' + e.student.name"
                                    >
                                      <ng-container
                                        *ngTemplateOutlet="
                                          mentorCard;
                                          context: { $implicit: first, e: e }
                                        "
                                      />
                                    </hlm-popover-content>
                                  </hlm-popover>
                                  @if (ms.length > 1) {
                                    <hlm-popover
                                      [scrollStrategy]="scrolls.for(e.id + ':more')"
                                      [attachTo]="mg"
                                      align="start"
                                      sideOffset="6"
                                      [state]="popoverState(e.id, '+')"
                                      (stateChanged)="onPopover(e.id, '+', $event)"
                                    >
                                      <button
                                        hlmPopoverTrigger
                                        type="button"
                                        class="flex shrink-0 items-center gap-0.5 rounded-sm px-1 hover:text-foreground hover:underline focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                                        [hlmTooltip]="inactiveCount(ms) > 0 ? moreLabel(ms) : ''"
                                        [tooltipDisabled]="popoverState(e.id, '+') === 'open'"
                                        [attr.aria-label]="moreLabel(ms)"
                                      >
                                        +{{ ms.length - 1 }}
                                        @if (inactiveCount(ms) > 0) {
                                          <ng-icon
                                            name="lucideTriangleAlert"
                                            size="14"
                                            class="!text-mh-warning-soft-foreground opacity-100"
                                            aria-hidden="true"
                                          />
                                        }
                                      </button>
                                      <hlm-popover-content
                                        *hlmPopoverPortal
                                        class="max-h-[inherit] w-72 max-w-[calc(100vw-2rem)] gap-0 divide-y overflow-y-auto p-3"
                                        [attr.aria-label]="'Mentors of ' + e.student.name"
                                      >
                                        @for (m of ms.slice(1); track m.id) {
                                          <div class="py-2 first:pt-0 last:pb-0">
                                            <ng-container
                                              *ngTemplateOutlet="
                                                mentorCard;
                                                context: { $implicit: m, e: e }
                                              "
                                            />
                                          </div>
                                        }
                                      </hlm-popover-content>
                                    </hlm-popover>
                                  }
                                } @else {
                                  <span aria-hidden="true" class="text-muted-foreground/60">—</span>
                                  <span class="sr-only">No mentor</span>
                                }
                              </div>
                            </td>
                            @if (canChange()) {
                              <td
                                class="py-1 text-end align-middle max-md:absolute max-md:inset-e-0 max-md:top-1/2 max-md:-translate-y-1/2 max-md:py-0"
                              >
                                @if (e.status === 'ENDED') {
                                  <button
                                    type="button"
                                    data-testid="enrollment-return"
                                    data-focus-replacement
                                    class="inline-flex size-11 items-center justify-center rounded-md text-muted-foreground transition-colors outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring md:size-8"
                                    hlmTooltip="Return"
                                    [attr.aria-label]="'Return enrollment of ' + e.student.name"
                                    (click)="returnDialog(e)"
                                  >
                                    <ng-icon name="lucideRotateCcw" size="18" aria-hidden="true" />
                                  </button>
                                } @else {
                                  @let items = rowItems().get(e.id) ?? [];
                                  <div
                                    class="flex items-center justify-end gap-0.5 max-md:flex-col"
                                  >
                                    <button
                                      type="button"
                                      class="inline-flex size-11 items-center justify-center rounded-md text-muted-foreground transition-colors outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring aria-expanded:bg-muted aria-expanded:text-foreground md:size-8"
                                      [hlmDropdownMenuTrigger]="rowMenu"
                                      align="end"
                                      [attr.aria-label]="'Actions for ' + e.student.name"
                                      data-testid="enrollment-actions-menu"
                                      data-focus-replacement
                                    >
                                      <ng-icon
                                        name="lucideEllipsisVertical"
                                        size="18"
                                        aria-hidden="true"
                                      />
                                    </button>
                                  </div>
                                  <ng-template #rowMenu>
                                    <hlm-dropdown-menu class="w-48">
                                      @for (item of items; track item.key) {
                                        <button
                                          type="button"
                                          hlmDropdownMenuItem
                                          class="min-h-11 md:min-h-8"
                                          [variant]="item.destructive ? 'destructive' : 'default'"
                                          [attr.data-testid]="item.testId"
                                          (triggered)="onRowAction(e, item.key)"
                                        >
                                          {{ item.label }}
                                        </button>
                                      }
                                    </hlm-dropdown-menu>
                                  </ng-template>
                                }
                              </td>
                            }
                          </tr>
                        }
                      </tbody>
                    </table>
                  } @else if (page.totalItems > 0) {
                    <p class="text-xs text-muted-foreground">No students on this page.</p>
                  } @else if (!enrollments.isLoading() && !enrollments.error()) {
                    @if (hasFilters()) {
                      <div
                        class="flex flex-col items-center gap-3 px-2 py-6.5 text-center text-sm text-muted-foreground"
                      >
                        <app-no-matches
                          message="No students match the filters."
                          (clearFilters)="clearFilters()"
                        />
                      </div>
                    } @else if (selectedCohort(); as c) {
                      <div data-testid="cohort-empty" class="space-y-1.5 px-2 py-6.5 text-center">
                        <p class="text-sm text-muted-foreground">
                          No students in {{ c.name }} yet.
                        </p>
                        @if (canChange()) {
                          <p class="text-sm text-muted-foreground md:hidden">
                            Use the menu next to the cohort to add students.
                          </p>
                        }
                      </div>
                    } @else {
                      <p
                        data-testid="enrollments-empty"
                        class="px-2 py-6.5 text-center text-sm text-muted-foreground"
                      >
                        No students enrolled yet
                      </p>
                    }
                  }
                  @if (page.totalItems > PAGE_SIZE || (page.totalItems > 0 && pageIndex() > 0)) {
                    <app-paginator
                      borderless
                      [totalItems]="page.totalItems"
                      [pageSize]="PAGE_SIZE"
                      [pageIndex]="pageIndex()"
                      (pageChange)="onPage($event)"
                    />
                  }
                }
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
    <ng-template #cohortActions let-c>
      <button
        type="button"
        class="me-1 shrink-0 inline-flex size-11 items-center justify-center rounded-md text-muted-foreground transition-colors outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring aria-expanded:bg-muted aria-expanded:text-foreground md:size-8"
        [hlmDropdownMenuTrigger]="cohortMenu"
        align="end"
        [attr.aria-label]="'Actions for ' + c.name"
        data-testid="cohort-actions-menu"
        data-focus-replacement="chosen-cohort"
      >
        <ng-icon name="lucideEllipsisVertical" size="18" aria-hidden="true" />
      </button>
      <ng-template #cohortMenu>
        <hlm-dropdown-menu class="w-48">
          @for (item of cohortMenuItems(c); track item.key) {
            <button
              type="button"
              hlmDropdownMenuItem
              class="min-h-11 md:min-h-8"
              [variant]="item.destructive ? 'destructive' : 'default'"
              [attr.data-testid]="item.testId"
              (triggered)="onCohortAction(c, item.key)"
            >
              {{ item.label }}
            </button>
          }
        </hlm-dropdown-menu>
      </ng-template>
    </ng-template>
    <ng-template #mentorCard let-m let-e="e">
      <div class="flex items-center justify-between gap-3">
        <div class="flex min-w-0 flex-col gap-1">
          <span class="font-medium break-words">{{ m.name }}</span>
          <span class="font-mono text-xs break-all text-muted-foreground"
            ><app-email [value]="m.email"
          /></span>
          @if (isMarked(m) || m.throughCohort) {
            <div class="flex flex-wrap gap-1.5 pt-1">
              @if (m.disabled) {
                <app-assignment-mark label="Disabled" />
              }
              @if (!m.mentorRole) {
                <app-assignment-mark label="No mentor role" />
              }
              @if (m.throughCohort) {
                <span hlmBadge variant="outline" class="border-input text-foreground">
                  <ng-icon name="lucideUsers" aria-hidden="true" />
                  Through cohort
                </span>
              }
            </div>
          }
        </div>
        @if (canChange() && e.status === 'ACTIVE' && !m.throughCohort) {
          <button
            hlmBtn
            variant="outline"
            size="icon-sm"
            type="button"
            hlmTooltip="Remove"
            [attr.aria-label]="'Remove ' + m.name"
            [class]="removeClass"
            (click)="closePopovers(); removeMentor(e, m)"
          >
            <ng-icon name="lucideUserMinus" aria-hidden="true" />
            <span class="sr-only">Remove</span>
          </button>
        }
      </div>
    </ng-template>
  `,
})
export class TrackEnrollments {
  protected readonly dateFormat = DATE_FORMAT;
  readonly trackId = input.required<string>();
  readonly canEnroll = input.required<boolean>();
  readonly trackStatus = input.required<TrackStatus>();
  readonly trackName = input<string>();
  /** A student was enrolled or a cohort changed: the track's history has a new entry. */
  readonly enrolled = output<void>();
  /** The server refused a change and the message was shown: reload the track. */
  readonly refused = output<void>();

  private readonly api = inject(Api);
  private readonly dialog = inject(HlmDialogService);
  private readonly toast = inject(ToastService);
  private readonly currentUser = inject(CurrentUserService);
  protected readonly scrolls = new BelowHeaderScrolls();
  /** The user page needs USERS_READ: without it the name stays plain text. */
  protected readonly canOpenUsers = computed(() => this.currentUser.hasPermission('USERS_READ'));

  protected readonly PAGE_SIZE = PAGE_SIZE;
  protected readonly headerItems = HEADER_ITEMS;
  protected readonly removeClass = REMOVE_MENTOR_BUTTON_CLASS;
  protected readonly studentsText = studentsText;
  protected readonly enrollmentsText = enrollmentsText;

  protected countsText(c: Cohort): string {
    return c.endedEnrollmentCount > 0
      ? `${studentsText(c.enrollmentCount)}, ${c.endedEnrollmentCount} ended`
      : studentsText(c.enrollmentCount);
  }

  /** Shows the cohorts and the enrollments as they are now. */
  reload(): void {
    this.cohorts.reload();
    this.enrollments.reload();
    this.allTotal.reload();
  }

  /** The track says whether the caller may change. */
  protected readonly canChange = computed(
    () => this.canEnroll() && this.trackStatus() === 'ACTIVE',
  );

  private readonly query = new ListQuery({ pageParam: PAGE_PARAM });
  protected readonly search = new UrlSearch(this.query);
  protected readonly statusFilter = this.query.oneOf('status', ENROLLMENT_STATUS, '' as const);
  protected readonly urlSort = new UrlSort(this.query, Object.values(SORT_COLUMNS), DEFAULT_SORT);
  protected readonly sort = this.urlSort.sort;
  protected readonly pageIndex = this.query.pageIndex;
  private readonly cohortParam = this.query.text(COHORT_PARAM);
  private readonly q = computed(() => this.search.q().trim().slice(0, SEARCH_LIMIT));
  protected readonly hasFilters = computed(() => this.q() !== '' || this.statusFilter() !== '');
  private readonly searchField = viewChild.required(SearchField);
  protected readonly searchLimit = SEARCH_LIMIT;
  protected readonly statusFilters: StatusFilter[] = ['', ...ENROLLMENT_STATUS];
  protected readonly statusText = (value: StatusFilter): string => STATUS_FILTER_LABELS[value];
  protected readonly sortColumns = SORT_COLUMNS;
  protected readonly sortOptions = Object.values(SORT_COLUMNS);
  protected readonly ariaSort = ariaSortOf<EnrollmentSort>;

  protected setStatus(value: StatusFilter): void {
    this.query.set({ status: value || null });
  }

  protected clearFilters(): void {
    // the button is about to disappear with the state it belongs to
    this.searchField().focus();
    this.search.clear();
    this.query.clear('q', 'status');
  }

  protected readonly cohorts = resource({
    params: () => this.trackId(),
    loader: async ({ params }) => (await this.api.invoke(listTrackCohorts, { id: params })).items,
  });
  /** The last loaded cohorts: they stay on screen while a reload runs. */
  protected readonly cohortItems = linkedSignal<Cohort[] | undefined, Cohort[]>({
    source: () => (this.cohorts.hasValue() ? this.cohorts.value() : undefined),
    computation: (items, previous) => items ?? previous?.value ?? NO_COHORTS,
  });
  protected readonly hasCohorts = computed(() => this.cohortItems().length > 0);
  /** The cohort of the URL; one that no longer exists counts as none. */
  protected readonly selectedCohort = computed(
    () => this.cohortItems().find((c) => c.id === this.cohortParam()) ?? null,
  );
  /** Until the cohorts are known the URL's cohort is trusted, so the first load is not repeated. */
  private readonly cohortFilter = computed(() =>
    this.cohorts.hasValue()
      ? (this.selectedCohort()?.id ?? undefined)
      : this.cohortParam() || undefined,
  );

  protected readonly enrollments = resource({
    params: () => {
      const { by, direction } = this.sort();
      return {
        id: this.trackId(),
        page: this.pageIndex(),
        cohortId: this.cohortFilter(),
        q: this.q() || undefined,
        status: this.statusFilter() || undefined,
        sort: by === DEFAULT_SORT.by ? undefined : by,
        direction: direction === DEFAULT_SORT.direction ? undefined : direction,
      };
    },
    loader: ({ params }) => this.api.invoke(listTrackEnrollments, { ...params, size: PAGE_SIZE }),
  });
  /** The last loaded page: it stays on screen while the next one loads. */
  protected readonly loaded = keepPrevious(this.enrollments);

  protected readonly rowItems = computed(
    () =>
      new Map<string, ActionMenuItem[]>(
        (this.loaded()?.items ?? []).map((e) => {
          // A mentor is not assigned to a student who is disabled or without the student role (ENR-7).
          const assign = e.student.disabled || !e.student.studentRole ? [] : [ASSIGN_ITEM];
          // The invitation of a student who has not signed in (ENR-7); the server refuses a disabled student's.
          const correct = e.student.signedIn ? [] : [CORRECT_ITEM];
          const links = e.student.signedIn ? [] : [COPY_LINK_ITEM, NEW_LINK_ITEM];
          return [
            e.id,
            e.cohort
              ? [
                  ...correct,
                  ...assign,
                  ...links,
                  END_ITEM,
                  {
                    key: 'take-out',
                    label: `Take out of ${e.cohort.name}`,
                    testId: 'enrollment-menu-take-out',
                    destructive: true,
                  },
                ]
              : [...correct, ...assign, ...links, END_ITEM],
          ] as const;
        }),
      ),
  );

  /** The list shows a part of the track's enrollments. */
  private readonly narrowed = computed(
    () => this.cohortFilter() !== undefined || this.hasFilters(),
  );
  /** The size of the unfiltered list, asked only while the list is narrowed beside the cohorts. */
  private readonly allTotal = resource({
    params: () => (this.narrowed() && this.hasCohorts() ? this.trackId() : undefined),
    loader: async ({ params }) =>
      (await this.api.invoke(listTrackEnrollments, { id: params, page: 0, size: 1 })).totalItems,
  });
  /** All the track's enrollments, those in no cohort included. */
  protected readonly totalEnrollments = linkedSignal<number | undefined, number>({
    // not `loaded`: the page kept while the next one loads may be a narrowed one
    source: () => {
      if (this.narrowed()) {
        return this.allTotal.hasValue() ? this.allTotal.value() : undefined;
      }
      return this.enrollments.hasValue() ? this.enrollments.value().totalItems : undefined;
    },
    computation: (n, previous) => n ?? previous?.value ?? 0,
  });

  protected rowFrame(on: boolean): string {
    return `rounded-lg border ${
      on
        ? 'border-primary border-s-4 bg-accent text-accent-foreground'
        : 'border-transparent hover:bg-muted/60'
    }`;
  }

  protected subtle(on: boolean): string {
    return on ? 'text-accent-foreground' : 'text-muted-foreground';
  }

  /** The mentor whose popover is open, as `enrollmentId/mentorId`. */
  private readonly openPopover = signal<string | null>(null);

  protected popoverState(enrollmentId: string, mentorId: string): BrnOverlayState {
    return this.openPopover() === `${enrollmentId}/${mentorId}` ? 'open' : 'closed';
  }

  protected onPopover(enrollmentId: string, mentorId: string, state: BrnOverlayState): void {
    const key = `${enrollmentId}/${mentorId}`;
    if (state === 'open') {
      this.openPopover.set(key);
    } else if (this.openPopover() === key) {
      this.openPopover.set(null);
    }
  }

  protected closePopovers(): void {
    this.openPopover.set(null);
  }

  /** Active mentors first, so the name shown in the row is one that can act. */
  protected ordered(mentors: EnrollmentMentor[]): EnrollmentMentor[] {
    return [...mentors].sort((a, b) => Number(this.isMarked(a)) - Number(this.isMarked(b)));
  }

  /** Marked mentors behind "+N", counted without repeating the mark words. */
  protected inactiveCount(ms: EnrollmentMentor[]): number {
    return ms.slice(1).filter((m) => this.isMarked(m)).length;
  }

  protected moreLabel(ms: EnrollmentMentor[]): string {
    const inactive = this.inactiveCount(ms);
    const more = ms.length - 1;
    return `${more} more ${more === 1 ? 'mentor' : 'mentors'}${inactive > 0 ? `, ${inactive} inactive` : ''}`;
  }

  protected markOnly(m: EnrollmentMentor): string {
    return this.markText(m).slice(2);
  }

  protected isMarked(m: EnrollmentMentor): boolean {
    return m.disabled || !m.mentorRole;
  }

  /** The marks as words, so a mark is never carried by the dimmed avatar alone. */
  protected markText(m: EnrollmentMentor): string {
    const marks = [m.disabled ? 'Disabled' : '', m.mentorRole ? '' : 'No mentor role'].filter(
      Boolean,
    );
    return marks.length > 0 ? `, ${marks.join(', ')}` : '';
  }

  protected mentorLabel(m: EnrollmentMentor): string {
    return `${m.name}${this.markText(m)}${m.throughCohort ? ', through cohort' : ''}`;
  }

  protected onPage(index: number): void {
    this.query.setPage(index);
  }

  protected choose(id: string | null): void {
    this.query.set({ [COHORT_PARAM]: id });
  }

  protected onHeaderAction(key: string): void {
    if (key === 'create') {
      this.createCohortDialog();
    } else {
      this.enroll();
    }
  }

  protected cohortMenuItems(cohort: Cohort): ActionMenuItem[] {
    if (cohort.enrollmentCount === 0 && cohort.endedEnrollmentCount === 0) {
      return [ADD_STUDENTS_ITEM, ASSIGN_MENTORS_ITEM, DELETE_ITEM];
    }
    // A finished cohort (no active enrollment) takes no mentors: the server answers 409 (COH-9).
    return cohort.enrollmentCount > 0
      ? [ADD_STUDENTS_ITEM, ASSIGN_MENTORS_ITEM, END_COHORT_ITEM]
      : [ADD_STUDENTS_ITEM];
  }

  protected onCohortAction(cohort: Cohort, key: string): void {
    if (key === 'add') {
      this.addStudentsDialog(cohort);
    } else if (key === 'mentors') {
      this.assignMentorsDialog(cohort);
    } else if (key === 'end') {
      this.endCohortDialog(cohort);
    } else {
      void this.deleteCohortDialog(cohort);
    }
  }

  protected onRowAction(e: TrackEnrollment, key: string): void {
    if (key === 'assign') {
      void this.assignMentor(e.id, e.student.name);
    } else if (key === 'correct') {
      this.correctDialog(e);
    } else if (key === 'copy-link') {
      void this.copyLink(e);
    } else if (key === 'new-link') {
      void this.newLink(e);
    } else if (key === 'end') {
      this.endDialog(e);
    } else if (e.cohort) {
      void this.takeOut(e, e.cohort);
    }
  }

  private candidateLoader(cohort: { id: string; name: string } | null): CandidateLoader {
    const id = this.trackId();
    const cohortId = cohort?.id ?? null;
    return async (q, withoutCohort, page) => {
      const params = { id, q: q || undefined, withoutCohort, page, size: PICKER_PAGE_SIZE };
      try {
        return cohortId
          ? await this.api.invoke(listCohortCandidates, { ...params, cohortId })
          : await this.api.invoke(listNewCohortCandidates, params);
      } catch (error) {
        if (this.explainRefusal(error, cohort ?? undefined)) {
          return null;
        }
        throw error;
      }
    };
  }

  protected createCohortDialog(): void {
    const id = this.trackId();
    const data: CohortStudentsDialogData = {
      mode: 'create',
      load: this.candidateLoader(null),
      save: async (value: CohortFormValue): Promise<boolean | CohortFormErrors> => {
        try {
          const created = await this.api.invoke(createCohort, {
            id,
            body: {
              name: value.name,
              startDate: value.startDate,
              enrollmentIds: value.candidates.map((c) => c.id),
            },
          });
          this.say(`Cohort ${created.name} created`, { duration: 5000, politeness: 'polite' });
          this.afterChange(created.id);
          return true;
        } catch (error) {
          if (this.explainRefusal(error)) {
            return true;
          }
          const problem = problemOf(error);
          if (problem?.type === PROBLEM.validationFailed) {
            const errors: CohortFormErrors = {
              name: problem.errors.find((e) => e.field === 'name')?.message,
              startDate: problem.errors.find((e) => e.field === 'startDate')?.message,
            };
            if (errors.name || errors.startDate) {
              return errors;
            }
          }
          if (problem?.status !== 403) {
            this.say('Could not create the cohort. Try again.');
          }
          return false;
        }
      },
    };
    this.dialog.open(CohortStudentsDialog, { contentClass: 'sm:max-w-[640px]', context: data });
  }

  protected addStudentsDialog(cohort: Cohort): void {
    const id = this.trackId();
    const data: CohortStudentsDialogData = {
      mode: 'add',
      cohortName: cohort.name,
      load: this.candidateLoader(cohort),
      save: async (value: CohortFormValue) => {
        try {
          await this.api.invoke(addCohortEnrollments, {
            id,
            cohortId: cohort.id,
            body: { enrollmentIds: value.candidates.map((c) => c.id) },
          });
          const n = value.candidates.length;
          this.say(`${studentsText(n)} added to ${cohort.name}`, {
            duration: 5000,
            politeness: 'polite',
          });
          this.afterChange(null);
          return true;
        } catch (error) {
          if (this.explainRefusal(error, cohort)) {
            return true;
          }
          if (problemOf(error)?.status !== 403) {
            this.say('Could not add the students. Try again.');
          }
          return false;
        }
      },
    };
    this.dialog.open(CohortStudentsDialog, { contentClass: 'sm:max-w-[640px]', context: data });
  }

  private async takeOut(e: TrackEnrollment, cohort: { id: string; name: string }): Promise<void> {
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[420px]',
      context: {
        title: `Take ${e.student.name} out of ${cohort.name}?`,
        text: `${e.student.name} stays enrolled on this track, in no cohort.`,
        confirmLabel: 'Take out',
        destructive: true,
        testIds: { dialog: 'take-out-dialog', confirm: 'take-out-confirm' },
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    try {
      await this.api.invoke(removeCohortEnrollment, {
        id: this.trackId(),
        cohortId: cohort.id,
        enrollmentId: e.id,
      });
    } catch (error) {
      if (!this.explainRefusal(error, cohort) && problemOf(error)?.status !== 403) {
        this.say('Could not take the student out of the cohort. Try again.');
      }
      return;
    }
    this.say(`${e.student.name} taken out of ${cohort.name}`, {
      duration: 5000,
      politeness: 'polite',
    });
    this.afterChange(null);
  }

  private deletionText(cohort: Cohort): string {
    const mentors = activeFirst(cohort.mentors);
    if (mentors.length === 0) {
      return 'The cohort has no students. Its entries in the history stay.';
    }
    const names = mentors.map((m) => m.name).join(', ');
    return `The cohort has no students. Its ${mentorsText(mentors.length)}, ${names}, ${mentors.length === 1 ? 'is' : 'are'} removed with it. Its entries in the history stay.`;
  }

  protected assignMentorsDialog(cohort: Cohort): void {
    const id = this.trackId();
    const data: AssignCohortMentorsDialogData = {
      cohortName: cohort.name,
      load: async (q, page) => {
        try {
          return await this.api.invoke(listCohortMentorCandidates, {
            id,
            cohortId: cohort.id,
            q: q || undefined,
            page,
            size: PICKER_PAGE_SIZE,
          });
        } catch (error) {
          if (this.explainRefusal(error, cohort)) {
            return null;
          }
          throw error;
        }
      },
      save: async (userIds) => {
        try {
          await this.api.invoke(assignCohortMentors, {
            id,
            cohortId: cohort.id,
            body: { userIds },
          });
        } catch (error) {
          if (this.explainRefusal(error, cohort)) {
            return true;
          }
          if (problemOf(error)?.status !== 403) {
            this.say('Could not assign the mentors. Try again.');
          }
          return false;
        }
        this.say(`${mentorsText(userIds.length)} assigned to ${cohort.name}`, {
          duration: 5000,
          politeness: 'polite',
        });
        this.afterMentorsChange();
        return true;
      },
    };
    this.dialog.open(AssignCohortMentorsDialog, {
      contentClass: 'sm:max-w-[560px]',
      context: data,
    });
  }

  protected async removeCohortMentorDialog(cohort: Cohort, mentor: CohortMentor): Promise<void> {
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[420px]',
      context: {
        title: `Remove ${mentor.name} as a mentor of ${cohort.name}?`,
        text: `They stop leading the students of ${cohort.name} through the cohort. A student they lead through their own enrollment stays with them. They can be assigned again later.`,
        confirmLabel: 'Remove',
        destructive: true,
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    try {
      await this.api.invoke(removeCohortMentor, {
        id: this.trackId(),
        cohortId: cohort.id,
        userId: mentor.id,
      });
    } catch (error) {
      if (!this.explainRefusal(error, cohort) && problemOf(error)?.status !== 403) {
        this.say('Could not remove the mentor. Try again.');
      }
      return;
    }
    this.say(`${mentor.name} removed as a mentor of ${cohort.name}`, {
      duration: 5000,
      politeness: 'polite',
    });
    this.afterMentorsChange();
  }

  /** The mentors of a cohort changed: the cohorts and the through-cohort marks, and the history. */
  private afterMentorsChange(): void {
    this.cohorts.reload();
    this.enrollments.reload();
    this.enrolled.emit();
  }

  private async deleteCohortDialog(cohort: Cohort): Promise<void> {
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[420px]',
      context: {
        title: `Delete ${cohort.name}?`,
        text: this.deletionText(cohort),
        confirmLabel: 'Delete',
        destructive: true,
        testIds: { dialog: 'delete-cohort-dialog', confirm: 'delete-cohort-confirm' },
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    try {
      await this.api.invoke(deleteCohort, { id: this.trackId(), cohortId: cohort.id });
    } catch (error) {
      if (!this.explainRefusal(error, cohort) && problemOf(error)?.status !== 403) {
        this.say('Could not delete the cohort. Try again.');
      }
      return;
    }
    this.say(`${cohort.name} deleted`, { duration: 5000, politeness: 'polite' });
    this.afterChange(null);
  }

  /** The cohorts changed: reload them and the list (a new cohort is chosen), and tell the page about the history. */
  private afterChange(choose: string | null): void {
    this.cohorts.reload();
    if (choose && choose !== this.selectedCohort()?.id) {
      this.choose(choose);
    } else {
      this.enrollments.reload();
    }
    this.enrolled.emit();
  }

  protected enroll(): void {
    const id = this.trackId();
    const data: EnrollStudentDialogData = {
      cohorts: this.cohortItems(),
      trackName: this.trackName(),
      load: async (q) => {
        try {
          return await this.api.invoke(listEnrollmentCandidates, {
            id,
            q: q || undefined,
            size: PAGE_SIZE,
          });
        } catch (error) {
          if (this.explainRefusal(error)) {
            return null;
          }
          throw error;
        }
      },
      enroll: async (studentId, startDate, cohortId) => {
        try {
          await this.api.invoke(enrollStudent, {
            id,
            body: { studentId, startDate, ...(cohortId ? { cohortId } : {}) },
          });
        } catch (error) {
          if (this.explainRefusal(error)) {
            return true;
          }
          const problem = problemOf(error);
          const dateError = problem?.errors.find((e) => e.field === 'startDate');
          if (problem?.type === PROBLEM.validationFailed && dateError) {
            return dateError.message;
          }
          if (problem?.status !== 403) {
            this.say('Could not enroll the student. Try again.');
          }
          return false;
        }
        this.say('Student enrolled', { duration: 5000, politeness: 'polite' });
        this.reload();
        this.enrolled.emit();
        return true;
      },
      enrollNew: async (input) => {
        let created;
        try {
          created = await this.api.invoke(enrollNewStudent, {
            id,
            body: {
              firstName: input.firstName,
              ...(input.lastName ? { lastName: input.lastName } : {}),
              email: input.email,
              startDate: input.startDate,
              ...(input.cohortId ? { cohortId: input.cohortId } : {}),
              ...(input.sendEmail === null ? {} : { sendEmail: input.sendEmail }),
            },
          });
        } catch (error) {
          if (this.explainRefusal(error)) {
            return true;
          }
          const problem = problemOf(error);
          if (problem?.type === PROBLEM.userExists) {
            return {
              field: 'email' as const,
              message:
                'This person is already in MentorHub. If they can be enrolled, choose them under "Existing student".',
            };
          }
          if (problem?.type === PROBLEM.invitationExists) {
            return {
              field: 'email' as const,
              message:
                'This person is already invited with other roles. They can be enrolled once they accept the invitation or an administrator revokes it.',
            };
          }
          const fieldError = problem?.errors.find(
            (e) =>
              problem.type === PROBLEM.validationFailed &&
              ['firstName', 'lastName', 'email', 'startDate'].includes(e.field),
          );
          if (fieldError) {
            return {
              field: fieldError.field as 'firstName' | 'lastName' | 'email' | 'startDate',
              message: fieldError.message,
            };
          }
          if (problem?.status !== 403) {
            this.say('Could not enroll the student. Try again.');
          }
          return false;
        }
        this.say('Student enrolled', { duration: 5000, politeness: 'polite' });
        this.reload();
        this.enrolled.emit();
        return created;
      },
    };
    this.dialog.open(EnrollStudentDialog, {
      contentClass: 'sm:max-w-[520px]',
      context: data,
      autoFocus: '#enroll-student-search',
    });
  }

  /** Copies the link of the invitation of the enrollment's student (ENR-7); the clipboard write starts inside the click. */
  protected async copyLink(e: TrackEnrollment): Promise<void> {
    const fetched = this.api.invoke(getEnrollmentInvitationLink, { id: e.id });
    fetched.catch(() => undefined);
    try {
      let copied = false;
      if (typeof ClipboardItem !== 'undefined' && navigator.clipboard?.write) {
        const blob = fetched.then((l) => new Blob([l.link], { type: 'text/plain' }));
        try {
          await navigator.clipboard.write([new ClipboardItem({ 'text/plain': blob })]);
          copied = true;
        } catch {
          // fall back to writeText below
        }
      }
      const link = await fetched;
      if (!copied) {
        try {
          await navigator.clipboard.writeText(link.link);
          copied = true;
        } catch {
          // no clipboard at all: the copy view lets the user copy by hand
        }
      }
      if (copied) {
        this.say('Link copied', { duration: 5000, politeness: 'polite' });
      } else {
        this.dialog.open<void, EnrollmentLinkDialogData>(EnrollmentLinkDialog, {
          contentClass: 'sm:max-w-[520px]',
          context: { link, mode: 'copy' },
          autoFocus: '#invitation-link-field',
        });
      }
    } catch (error) {
      this.linkFailed(error, e, true);
    }
  }

  /** Gives a new link (or a new invitation) after a confirmation that says which of the two happens (ENR-7). */
  protected async newLink(e: TrackEnrollment): Promise<void> {
    const name = e.student.name;
    let open = true;
    try {
      await this.api.invoke(getEnrollmentInvitationLink, { id: e.id });
    } catch (error) {
      const problem = problemOf(error);
      if (problem?.type === PROBLEM.invitationClosed) {
        open = false;
      } else if (problem?.type !== PROBLEM.invitationExpired) {
        this.linkFailed(error, e);
        return;
      }
    }
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[420px]',
      context: {
        title: `Get a new link for ${e.student.email}?`,
        text: open
          ? `The previous link will stop working. The new link is shown to you, to pass on to ${name}.`
          : `No invitation is open for this student, so a new invitation is created. Its link is shown to you, to pass on to ${name}.`,
        confirmLabel: 'Get a new link',
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    let link: InvitationLink;
    try {
      link = await this.api.invoke(reissueEnrollmentInvitationLink, { id: e.id });
    } catch (error) {
      this.linkFailed(error, e);
      return;
    }
    // The old link is already invalid, and a created invitation is new history.
    this.enrolled.emit();
    this.dialog.open<void, EnrollmentLinkDialogData>(EnrollmentLinkDialog, {
      contentClass: 'sm:max-w-[520px]',
      context: { link, mode: 'new' },
      autoFocus: '#invitation-link-field',
    });
  }

  /** The correction of a student who has not signed in (ENR-21). */
  protected correctDialog(e: TrackEnrollment): void {
    const data: CorrectStudentDialogData = {
      studentName: e.student.name,
      firstName: e.student.firstName ?? '',
      lastName: e.student.lastName ?? '',
      email: e.student.email,
      hasOpenInvitation: !!e.invitation && e.invitation.status !== 'NONE',
      hadEmail: !!e.invitation?.lastEmail,
      correct: async (input) => {
        let result;
        try {
          result = await this.api.invoke(correctEnrollmentStudent, {
            id: e.id,
            body: {
              firstName: input.firstName,
              lastName: input.lastName,
              email: input.email,
              ...(input.sendEmail === null ? {} : { sendEmail: input.sendEmail }),
            },
          });
        } catch (error) {
          return this.correctionFailed(error);
        }
        this.enrollments.reload();
        this.enrolled.emit();
        return result;
      },
    };
    this.dialog.open(CorrectStudentDialog, {
      contentClass: 'sm:max-w-[520px]',
      context: data,
      autoFocus: '#correct-first-name',
    });
  }

  private correctionFailed(error: unknown): boolean | CorrectStudentFieldError {
    const problem = problemOf(error);
    const assertive = { politeness: 'assertive' } as const;
    const shown = 'The enrollments are shown as they are now.';
    let message: string | null = null;
    if (problem?.type === PROBLEM.enrollmentNotActive) {
      message = `This enrollment has already ended, so the student was not corrected. ${shown}`;
    } else if (problem?.type === PROBLEM.studentSignedIn) {
      message = `This student has already signed in, so their name and email are their own now. ${shown}`;
    } else if (problem?.type === PROBLEM.studentNotEligible) {
      message = `The student was not corrected: they are disabled or hold another role, and only an administrator corrects their account. ${shown}`;
    }
    if (message) {
      this.say(message, assertive);
      this.reload();
      this.refused.emit();
      return true;
    }
    if (problem?.type === PROBLEM.userExists) {
      return { field: 'email', message: 'This email belongs to another person in MentorHub.' };
    }
    if (problem?.type === PROBLEM.invitationExists) {
      return {
        field: 'email',
        message: "This email or the student's invitation is in use with other roles.",
      };
    }
    if (problem?.type === PROBLEM.emailUnavailable) {
      return {
        field: 'email',
        message: 'Sending email is not available. Reload the page and try again.',
      };
    }
    const fieldError = problem?.errors.find(
      (f) =>
        problem.type === PROBLEM.validationFailed &&
        ['firstName', 'lastName', 'email'].includes(f.field),
    );
    if (fieldError) {
      return {
        field: fieldError.field as 'firstName' | 'lastName' | 'email',
        message: fieldError.message,
      };
    }
    if (problem?.status !== 403) {
      this.say('Could not correct the student. Try again.');
    }
    return false;
  }

  /** `fromCopy`: the failure is that of "Copy link", where a closed or expired invitation also means the list is out of date (INV-17.3). */
  private linkFailed(error: unknown, e: TrackEnrollment, fromCopy = false): void {
    const problem = problemOf(error);
    const name = e.student.name;
    const assertive = { politeness: 'assertive' } as const;
    if (fromCopy && (problem?.type === PROBLEM.invitationClosed || problem?.status === 404)) {
      this.say(
        `The invitation of ${name} is closed. The enrollments are shown as they are now.`,
        assertive,
      );
      this.reload();
    } else if (fromCopy && problem?.type === PROBLEM.invitationExpired) {
      this.say(
        `The invitation of ${name} has expired. Use "New link" to get a new one.`,
        assertive,
      );
      this.reload();
    } else if (
      problem?.type === PROBLEM.invitationClosed ||
      problem?.type === PROBLEM.invitationExpired
    ) {
      this.say(
        `The invitation of ${name} is closed or has expired. Use "New link" to get one.`,
        assertive,
      );
    } else if (problem?.type === PROBLEM.studentSignedIn) {
      this.say(
        `${name} has already signed in, so there is no invitation to share. The enrollments are shown as they are now.`,
        assertive,
      );
      this.reload();
      this.refused.emit();
    } else if (problem?.type === PROBLEM.studentNotEligible) {
      this.say(
        'No link was given: the student is disabled or no longer has the student role. The enrollments are shown as they are now.',
        assertive,
      );
      this.reload();
      this.refused.emit();
    } else if (problem?.type === PROBLEM.invitationExists) {
      this.say(
        'This student has an invitation with other roles, so no link can be given here. An administrator can handle it.',
        assertive,
      );
    } else if (!this.explainProblem(problem) && problem?.status !== 403) {
      this.say('Something went wrong. Try again.');
    }
  }

  protected async assignMentor(enrollmentId: string, studentName: string): Promise<void> {
    const ref = this.dialog.open<AssignMentorResult | undefined>(AssignMentorDialog, {
      contentClass: 'sm:max-w-[520px]',
      context: { enrollmentId, studentName },
    });
    const result = await firstValueFrom(ref.closed$);
    if (result === true) {
      this.say('Mentor assigned', { duration: 5000, politeness: 'polite' });
      this.enrollments.reload();
      this.enrolled.emit();
    } else if (result === 'refused') {
      this.say(
        'That user can no longer be assigned: they must be active, hold the mentor role and be a mentor of this track. The enrollments are shown as they are now.',
        { politeness: 'assertive' },
      );
      this.enrollments.reload();
      this.refused.emit();
    } else if (result === PROBLEM.studentNotEligible) {
      this.say(
        'No mentor was assigned: the student is disabled or no longer has the student role. The enrollments are shown as they are now.',
        { politeness: 'assertive' },
      );
      this.enrollments.reload();
      this.refused.emit();
    } else if (result) {
      // The texts and the reload are those of the other actions.
      this.explainProblem({ status: 409, type: result });
    }
  }

  protected endDialog(e: TrackEnrollment): void {
    const data: EndEnrollmentDialogData = {
      kind: 'enrollment',
      studentName: e.student.name,
      trackName: this.trackName(),
      startDate: e.startDate,
      end: async (endDate, outcome) => {
        try {
          await this.api.invoke(endEnrollment, { id: e.id, body: { endDate, outcome } });
        } catch (error) {
          if (this.explainRefusal(error)) {
            return true;
          }
          const problem = problemOf(error);
          if (problem?.type === PROBLEM.validationFailed) {
            const field = (name: string) => problem.errors.find((x) => x.field === name)?.message;
            if (field('endDate') || field('outcome')) {
              return { endDate: field('endDate'), outcome: field('outcome') };
            }
          }
          if (problem?.status !== 403) {
            this.say('Could not end the enrollment. Try again.');
          }
          return false;
        }
        this.say(`Enrollment of ${e.student.name} ended`, {
          duration: 5000,
          politeness: 'polite',
        });
        this.reload();
        this.enrolled.emit();
        return true;
      },
    };
    this.dialog.open(EndEnrollmentDialog, { contentClass: 'sm:max-w-[520px]', context: data });
  }

  private endCohortDialog(cohort: Cohort): void {
    const data: EndEnrollmentDialogData = {
      kind: 'cohort',
      name: cohort.name,
      activeEnrollments: cohort.enrollmentCount,
      end: async (endDate, outcome) => {
        try {
          await this.api.invoke(endCohort, {
            id: this.trackId(),
            cohortId: cohort.id,
            body: { endDate, outcome },
          });
        } catch (error) {
          if (this.explainRefusal(error, cohort)) {
            return true;
          }
          const problem = problemOf(error);
          if (problem?.type === PROBLEM.validationFailed) {
            if (problem.errors.some((x) => x.field === 'endDate')) {
              return { endDate: 'This date does not suit every active enrollment of the cohort.' };
            }
          }
          if (problem?.status !== 403) {
            this.say('Could not end the cohort. Try again.');
          }
          return false;
        }
        this.say(`${cohort.name} ended`, { duration: 5000, politeness: 'polite' });
        this.reload();
        this.enrolled.emit();
        return true;
      },
    };
    this.dialog.open(EndEnrollmentDialog, { contentClass: 'sm:max-w-[520px]', context: data });
  }

  protected async returnDialog(e: TrackEnrollment): Promise<void> {
    const name = e.student.name;
    const cleared = [
      e.endDate ? `its end date, ${formatCalendarDate(e.endDate)},` : '',
      e.outcome ? `its outcome, ${OUTCOME_LABELS[e.outcome]},` : '',
    ].filter(Boolean);
    const leads = e.cohort
      ? `Its cohort, ${e.cohort.name}, and its mentors lead it again`
      : 'Its mentors lead it again';
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[520px]',
      context: {
        title: `Return the enrollment of ${name}?`,
        text: `The enrollment${this.trackName() ? ` on ${this.trackName()}` : ''} becomes active again; ${cleared.join(' and ')} ${cleared.length > 1 ? 'are' : 'is'} cleared. ${leads}; a mentor who is no longer a mentor of the track is removed from it.`,
        confirmLabel: 'Return enrollment',
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    try {
      await this.api.invoke(returnEnrollment, { id: e.id });
    } catch (error) {
      const problem = problemOf(error);
      if (problem?.type === PROBLEM.studentAlreadyEnrolled) {
        this.say(
          `${name} already has an active enrollment, so this one cannot be returned. The enrollments are shown as they are now.`,
          { politeness: 'assertive' },
        );
        this.reload();
        this.refused.emit();
      } else if (!this.explainRefusal(error) && problem?.status !== 403) {
        this.say('Could not return the enrollment. Try again.');
      }
      return;
    }
    this.say(`Enrollment of ${name} returned`, { duration: 5000, politeness: 'polite' });
    this.reload();
    this.enrolled.emit();
  }

  protected async removeMentor(e: TrackEnrollment, mentor: EnrollmentMentor): Promise<void> {
    const enrollmentId = e.id;
    const studentName = e.student.name;
    const through = e.cohort
      ? this.cohortItems()
          .find((c) => c.id === e.cohort?.id)
          ?.mentors.some((m) => m.id === mentor.id && !isInactive(m))
      : false;
    const ref = this.dialog.open<boolean, ConfirmDialogData>(ConfirmDialog, {
      contentClass: 'sm:max-w-[420px]',
      context: {
        title: `Remove ${mentor.name} as a mentor of ${studentName}?`,
        text:
          through && e.cohort
            ? `They stop being a mentor of this student, but still lead ${studentName} through ${e.cohort.name}. They can be assigned again later.`
            : 'They stop being a mentor of this student. They can be assigned again later.',
        confirmLabel: 'Remove',
        destructive: true,
      },
    });
    if (!(await firstValueFrom(ref.closed$))) {
      return;
    }
    try {
      await this.api.invoke(removeEnrollmentMentor, { id: enrollmentId, userId: mentor.id });
    } catch (error) {
      if (problemOf(error)?.status === 404) {
        this.say('This enrollment no longer exists. It is shown as it is now.', {
          politeness: 'assertive',
        });
        this.enrollments.reload();
        this.refused.emit();
      } else if (problemOf(error)?.status !== 403) {
        this.say('Could not remove the mentor. Try again.');
      }
      return;
    }
    this.say(`${mentor.name} removed`, { duration: 5000, politeness: 'polite' });
    this.enrollments.reload();
    this.enrolled.emit();
  }

  /** A new snackbar replaces the previous one, so a refusal does not linger beside the next result. */
  private say(
    message: string,
    options?: { duration?: number; politeness?: 'polite' | 'assertive' },
  ) {
    this.toast.dismissAll();
    this.toast.show(message, options);
  }

  /** Explains a 409 and shows the cohorts and the enrollments as they are now; false for any other error. */
  private explainRefusal(error: unknown, cohort?: { id: string; name: string }): boolean {
    return this.explainProblem(problemOf(error), cohort);
  }

  private explainProblem(
    problem: { status: number; type: string | null } | null,
    cohort?: { id: string; name: string },
  ): boolean {
    const type = problem?.type;
    if (type === PROBLEM.trackArchived) {
      this.say(
        "This track is archived, so its students and cohorts can't be changed. It is shown as it is now.",
        { politeness: 'assertive' },
      );
    } else if (type === PROBLEM.cohortNotActive) {
      this.say('This cohort has already ended. The cohorts are shown as they are now.', {
        politeness: 'assertive',
      });
    } else if (type === PROBLEM.enrollmentNotActive) {
      this.say('This enrollment has already ended. The enrollments are shown as they are now.', {
        politeness: 'assertive',
      });
    } else if (type === PROBLEM.studentNotEligible) {
      this.say(
        'That student can no longer be enrolled: they must be active, hold the student role and have no active enrollment.',
        { politeness: 'assertive' },
      );
    } else if (type === PROBLEM.studentAlreadyEnrolled) {
      this.say('That student is already enrolled on a track.', { politeness: 'assertive' });
    } else if (type === PROBLEM.cohortNotEligible) {
      this.say('That cohort is no longer on this track. The cohorts are shown as they are now.', {
        politeness: 'assertive',
      });
    } else if (type === PROBLEM.enrollmentNotEligible) {
      this.say(
        'One of the chosen students is no longer enrolled on this track, so nothing was saved. The cohorts and the enrollments are shown as they are now.',
        { politeness: 'assertive' },
      );
    } else if (type === PROBLEM.cohortNotEmpty) {
      this.say(
        `${cohort?.name ?? 'The cohort'} cannot be deleted: a student was added to it. The cohorts are shown as they are now.`,
        { politeness: 'assertive' },
      );
    } else if (type === PROBLEM.mentorNotEligible) {
      this.say(
        'That user can no longer be assigned: they must be active, hold the mentor role and be a mentor of this track. No mentor was assigned. The cohorts are shown as they are now.',
        { politeness: 'assertive' },
      );
    } else if (problem?.status === 404 && cohort) {
      this.say(`${cohort.name} no longer exists. The cohorts are shown as they are now.`, {
        politeness: 'assertive',
      });
    } else {
      return false;
    }
    this.reload();
    this.refused.emit();
    return true;
  }
}
