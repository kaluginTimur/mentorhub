import { DatePipe } from '@angular/common';
import { Component, computed, inject, resource, signal } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideChevronDown, lucideChevronUp } from '@ng-icons/lucide';
import { HlmBadge } from '@spartan-ng/helm/badge';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { MyEnrollment } from '../../core/api/models/my-enrollment';
import { OutcomeBadge } from '../../shared/enrollment-outcome/outcome-badge';
import { Api } from '../../core/api/api';
import { listMyEnrollments } from '../../core/api/fn/enrollments/list-my-enrollments';
import { DATE_FORMAT } from '../../shared/date/date-format';
import { Loading } from '../../shared/loading/loading';
import { trackLabel } from '../../shared/track-label/track-label';
import { Unavailable } from '../../shared/unavailable/unavailable';
import { Email } from '../../shared/email/email';

/** The caller's own enrollment, and the coordinators and mentors to contact (ENR-8). */
@Component({
  selector: 'app-my-enrollment-page',
  imports: [
    Email,
    DatePipe,
    HlmCardImports,
    HlmBadge,
    HlmButton,
    NgIcon,
    OutcomeBadge,
    Loading,
    Unavailable,
  ],
  providers: [provideIcons({ lucideChevronDown, lucideChevronUp })],
  template: `
    @if (enrollments.error()) {
      <app-unavailable (retry)="enrollments.reload()" />
    } @else if (!enrollments.hasValue()) {
      <app-loading />
    } @else {
      <main class="mx-auto flex max-w-6xl flex-col gap-6 px-4 py-8 sm:px-6">
        <header class="flex flex-col gap-1">
          <h1 class="font-display text-2xl font-bold tracking-tight">My enrollment</h1>
          @if (single(); as e) {
            <p class="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted-foreground">
              <span class="font-medium break-words text-foreground">{{ label(e.track) }}</span>
              <span aria-hidden="true">·</span>
              <span>
                Enrolled from
                <time [attr.datetime]="e.startDate">{{ e.startDate | date: dateFormat }}</time>
              </span>
            </p>
          } @else if (noActive()) {
            <p class="text-sm text-muted-foreground">
              You have no active enrollment. Your earlier enrollments are below.
            </p>
          }
        </header>

        @if (single(); as e) {
          <div class="flex flex-col gap-6">
            <div hlmCard>
              <div hlmCardHeader>
                <h2 hlmCardTitle>Contacts</h2>
              </div>
              <div hlmCardContent class="grid gap-6 md:grid-cols-2 md:gap-8">
                <section aria-labelledby="my-coordinators">
                  <h3 id="my-coordinators" class="text-sm font-semibold">Coordinators</h3>
                  @if (e.coordinators.length > 0) {
                    <ul class="divide-y divide-border">
                      @for (c of e.coordinators; track c.email) {
                        <li class="flex flex-col gap-1 py-2.5">
                          <span class="font-medium break-words">{{ c.name }}</span>
                          <a
                            class="w-fit font-mono text-xs text-mh-link hover:text-mh-link-hover hover:underline"
                            [href]="'mailto:' + c.email"
                            ><app-email [value]="c.email"
                          /></a>
                          @if (c.phone) {
                            <span class="font-mono text-xs text-muted-foreground">{{
                              c.phone
                            }}</span>
                          }
                        </li>
                      }
                    </ul>
                  } @else {
                    <p class="pt-2 text-sm text-muted-foreground">
                      This track has no coordinator to contact
                    </p>
                  }
                </section>
                <section aria-labelledby="my-mentors">
                  <h3 id="my-mentors" class="text-sm font-semibold">Mentors</h3>
                  @if (e.mentors.length > 0) {
                    <ul class="divide-y divide-border">
                      @for (c of e.mentors; track c.email) {
                        <li class="flex flex-col gap-1 py-2.5">
                          <span class="font-medium break-words">{{ c.name }}</span>
                          <a
                            class="w-fit font-mono text-xs text-mh-link hover:text-mh-link-hover hover:underline"
                            [href]="'mailto:' + c.email"
                            ><app-email [value]="c.email"
                          /></a>
                          @if (c.phone) {
                            <span class="font-mono text-xs text-muted-foreground">{{
                              c.phone
                            }}</span>
                          }
                        </li>
                      }
                    </ul>
                  } @else {
                    <p class="pt-2 text-sm text-muted-foreground">
                      You have no mentor to contact yet
                    </p>
                  }
                </section>
              </div>
            </div>
          </div>
        } @else {
          @if (items().length > 0) {
            @for (e of items(); track e.id; let i = $index) {
              <section class="flex flex-col gap-3" [attr.aria-labelledby]="'enrollment-' + e.id">
                <div class="flex flex-col gap-1">
                  <h2
                    [id]="'enrollment-' + e.id"
                    class="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-lg font-bold break-words"
                  >
                    {{ label(e.track) }}
                    @if (e.outcome) {
                      <app-outcome-badge [outcome]="e.outcome" />
                    } @else {
                      <span hlmBadge variant="outline" class="border-input text-foreground"
                        >Active</span
                      >
                    }
                  </h2>
                  <p class="text-sm text-muted-foreground">
                    Enrolled from
                    <time [attr.datetime]="e.startDate">{{ e.startDate | date: dateFormat }}</time>
                    @if (e.endDate) {
                      <span aria-hidden="true"> · </span>ended
                      <time [attr.datetime]="e.endDate">{{ e.endDate | date: dateFormat }}</time>
                    }
                  </p>
                </div>
                <div hlmCard>
                  <div hlmCardHeader class="items-center">
                    <h3 hlmCardTitle class="font-bold">Contacts</h3>
                    @if (e.status === 'ENDED') {
                      <div hlmCardAction class="row-span-1 self-center">
                        <button
                          hlmBtn
                          variant="outline"
                          size="sm"
                          type="button"
                          [attr.aria-expanded]="isOpen(e, i)"
                          [attr.aria-controls]="'contacts-' + e.id"
                          (click)="toggle(e.id, isOpen(e, i))"
                        >
                          {{ isOpen(e, i) ? 'Hide contacts' : 'Show contacts' }}
                          <ng-icon
                            [name]="isOpen(e, i) ? 'lucideChevronUp' : 'lucideChevronDown'"
                            aria-hidden="true"
                          />
                        </button>
                      </div>
                    }
                  </div>
                  <div [id]="'contacts-' + e.id" [hidden]="e.status === 'ENDED' && !isOpen(e, i)">
                    @if (e.status !== 'ENDED' || isOpen(e, i)) {
                      <div hlmCardContent class="grid gap-6 md:grid-cols-2 md:gap-8">
                        <section aria-labelledby="my-coordinators">
                          <h3 id="my-coordinators" class="text-sm font-semibold">Coordinators</h3>
                          @if (e.coordinators.length > 0) {
                            <ul class="divide-y divide-border">
                              @for (c of e.coordinators; track c.email) {
                                <li class="flex flex-col gap-1 py-2.5">
                                  <span class="font-medium break-words">{{ c.name }}</span>
                                  <a
                                    class="w-fit font-mono text-xs text-mh-link hover:text-mh-link-hover hover:underline"
                                    [href]="'mailto:' + c.email"
                                    ><app-email [value]="c.email"
                                  /></a>
                                  @if (c.phone) {
                                    <span class="font-mono text-xs text-muted-foreground">{{
                                      c.phone
                                    }}</span>
                                  }
                                </li>
                              }
                            </ul>
                          } @else {
                            <p class="pt-2 text-sm text-muted-foreground">
                              This track has no coordinator to contact
                            </p>
                          }
                        </section>
                        <section aria-labelledby="my-mentors">
                          <h3 id="my-mentors" class="text-sm font-semibold">Mentors</h3>
                          @if (e.mentors.length > 0) {
                            <ul class="divide-y divide-border">
                              @for (c of e.mentors; track c.email) {
                                <li class="flex flex-col gap-1 py-2.5">
                                  <span class="font-medium break-words">{{ c.name }}</span>
                                  <a
                                    class="w-fit font-mono text-xs text-mh-link hover:text-mh-link-hover hover:underline"
                                    [href]="'mailto:' + c.email"
                                    ><app-email [value]="c.email"
                                  /></a>
                                  @if (c.phone) {
                                    <span class="font-mono text-xs text-muted-foreground">{{
                                      c.phone
                                    }}</span>
                                  }
                                </li>
                              }
                            </ul>
                          } @else {
                            <p class="pt-2 text-sm text-muted-foreground">
                              You have no mentor to contact yet
                            </p>
                          }
                        </section>
                      </div>
                    }
                  </div>
                </div>
              </section>
            }
          } @else {
            <div
              class="flex flex-col items-center justify-center gap-3 rounded-xl border border-dashed border-border bg-card px-4 py-12 text-center text-sm text-muted-foreground"
            >
              <p>You are not enrolled yet</p>
            </div>
          }
        }
      </main>
    }
  `,
})
export class MyEnrollmentPage {
  protected readonly dateFormat = DATE_FORMAT;
  private readonly api = inject(Api);

  protected readonly enrollments = resource({
    loader: () => this.api.invoke(listMyEnrollments),
  });
  private readonly items = computed(() => this.enrollments.value()?.items ?? []);
  /** The one enrollment of a student who never ended one: the page keeps its plain layout. */
  protected readonly single = computed(() => {
    const [only] = this.items();
    return this.items().length === 1 && only.status === 'ACTIVE' ? only : undefined;
  });
  protected readonly noActive = computed(
    () => this.items().length > 0 && !this.items().some((e) => e.status === 'ACTIVE'),
  );
  private readonly toggled = signal<Record<string, boolean>>({});

  /** Contacts of an ended enrollment are collapsed; the first block opens when none is active. */
  protected isOpen(e: MyEnrollment, index: number): boolean {
    return this.toggled()[e.id] ?? (this.noActive() && index === 0);
  }

  protected toggle(id: string, open: boolean): void {
    this.toggled.update((t) => ({ ...t, [id]: !open }));
  }
  protected readonly label = trackLabel;
}
