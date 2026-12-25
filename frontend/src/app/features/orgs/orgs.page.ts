import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { I18nService } from '../../core/i18n/i18n.service';
import { OrgDetail, OrgSummary, RseReport } from '../../core/models/models';
import { OrganizationService } from '../../core/services/api.services';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/services/error-message';
import { ToastService } from '../../core/services/toast.service';
import { IconComponent } from '../../shared/components/icon.component';

/**
 * Organisations: NGO/club/company cohorts, sponsored missions and the CSR report.
 * No payment ever happens here; a sponsored mission only carries a budget and equipment.
 */
@Component({
  selector: 'app-orgs-page',
  imports: [ReactiveFormsModule, RouterLink, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <a routerLink="/profile" class="icon-btn" [attr.aria-label]="i18n.t('common.back')">
          <app-icon name="chevron-left" />
        </a>
        <h1>{{ i18n.t('orgs.title') }}</h1>
      </header>

      <p class="muted">{{ i18n.t('orgs.subtitle') }}</p>

      @if (detail(); as d) {
        <!-- ------------------------------------------------------------ detail -->
        <a routerLink="/orgs" class="small back-link">← {{ i18n.t('orgs.backToList') }}</a>

        <section class="card org-head">
          <div class="row">
            <h2>{{ d.organization.name }}</h2>
            @if (d.organization.demo) {
              <span class="pill">{{ i18n.t('orgs.demo') }}</span>
            }
          </div>
          <p class="small muted">
            {{ i18n.t('orgs.kind.' + d.organization.kind) }} · {{ d.organization.city }}
            · {{ d.organization.memberCount }} {{ i18n.t('orgs.members').toLowerCase() }}
          </p>
          @if (d.organization.description) {
            <p>{{ d.organization.description }}</p>
          }
          @if (d.myRole) {
            <span class="pill">{{ i18n.t('orgs.myRole', { role: i18n.t('orgs.role.' + d.myRole) }) }}</span>
          }
        </section>

        <div class="segmented" role="tablist">
          <button type="button" role="tab" [class.active]="tab() === 'members'" (click)="tab.set('members')">
            {{ i18n.t('orgs.members') }}
          </button>
          <button type="button" role="tab" [class.active]="tab() === 'missions'" (click)="tab.set('missions')">
            {{ i18n.t('orgs.missions') }}
          </button>
          @if (d.myRole) {
            <button type="button" role="tab" [class.active]="tab() === 'impact'" (click)="openImpact()">
              {{ i18n.t('orgs.impactTab') }}
            </button>
          }
        </div>

        @switch (tab()) {
          @case ('members') {
            <section class="card">
              @if (d.members.length === 0) {
                <p class="muted small">{{ i18n.t('orgs.noMembers') }}</p>
              } @else {
                <ul class="list-reset">
                  @for (m of d.members; track m.userId) {
                    <li class="line">
                      <span class="grow">
                        <strong>{{ m.displayName }}</strong>
                        <span class="small muted">
                          {{ i18n.t('orgs.role.' + m.role) }} · {{ i18n.t('orgs.verifiedMissions', { count: m.missions }) }}
                        </span>
                      </span>
                      @if (m.email) {
                        <span class="small muted">{{ m.email }}</span>
                      }
                    </li>
                  }
                </ul>
              }

              @if (canManage()) {
                <form class="inline-form" [formGroup]="inviteForm" (ngSubmit)="invite()">
                  <input
                    class="input"
                    type="email"
                    formControlName="email"
                    [placeholder]="i18n.t('orgs.emailPlaceholder')"
                    [attr.aria-label]="i18n.t('common.email')"
                  />
                  <select class="input role" formControlName="role" [attr.aria-label]="i18n.t('orgs.role')">
                    <option value="MEMBER">{{ i18n.t('orgs.role.MEMBER') }}</option>
                    <option value="MANAGER">{{ i18n.t('orgs.role.MANAGER') }}</option>
                  </select>
                  <button class="btn btn-primary sm" type="submit" [disabled]="busy()">
                    {{ i18n.t('orgs.invite') }}
                  </button>
                </form>
              }
            </section>
          }
          @case ('missions') {
            <section class="card">
              @if (d.missions.length === 0) {
                <p class="muted small">{{ i18n.t('orgs.noMissions') }}</p>
              } @else {
                <ul class="list-reset">
                  @for (m of d.missions; track m.id) {
                    <li class="mission">
                      <strong>{{ m.title }}</strong>
                      @if (m.zone) {
                        <span class="small muted">{{ m.zone }}</span>
                      }
                      @if (m.description) {
                        <p class="small">{{ m.description }}</p>
                      }
                      <span class="pills">
                        @if (m.budgetMad) {
                          <span class="pill">{{ i18n.t('orgs.budget') }} : {{ i18n.number(m.budgetMad) }}</span>
                        }
                        @if (m.rewardDescription) {
                          <span class="pill gold">{{ m.rewardDescription }}</span>
                        }
                        @if (m.equipment) {
                          <span class="pill">{{ m.equipment }}</span>
                        }
                      </span>
                    </li>
                  }
                </ul>
              }

              @if (canManage()) {
                <form class="mission-form" [formGroup]="missionForm" (ngSubmit)="addMission()">
                  <h3>{{ i18n.t('orgs.addMission') }}</h3>
                  <input class="input" formControlName="title" [placeholder]="i18n.t('orgs.missionTitle')" />
                  <div class="two">
                    <input class="input" formControlName="zone" [placeholder]="i18n.t('orgs.zone')" />
                    <input class="input" type="number" formControlName="budgetMad" [placeholder]="i18n.t('orgs.budget')" />
                  </div>
                  <input class="input" formControlName="rewardDescription" [placeholder]="i18n.t('orgs.reward')" />
                  <input class="input" formControlName="equipment" [placeholder]="i18n.t('orgs.equipment')" />
                  <button class="btn btn-primary sm" type="submit" [disabled]="busy()">
                    {{ i18n.t('orgs.addMission') }}
                  </button>
                </form>
              }
            </section>
          }
          @case ('impact') {
            @if (report(); as r) {
              <section class="card">
                <h3 class="card-title">{{ i18n.t('orgs.impactTab') }}</h3>
                <p class="small muted">
                  {{ i18n.t('orgs.period') }} : {{ i18n.date(r.from, 'date') }} – {{ i18n.date(r.to, 'date') }}
                </p>
                <div class="rse">
                  <div><strong>{{ i18n.number(r.cleanups) }}</strong><span>{{ i18n.t('impact.missions') }}</span></div>
                  <div><strong>{{ i18n.number(r.volunteers) }}</strong><span>{{ i18n.t('impact.volunteers') }}</span></div>
                  <div><strong>{{ i18n.number(r.volunteerHours, 1) }}</strong><span>{{ i18n.t('impact.hours') }}</span></div>
                  <div>
                    <strong>{{ i18n.t('impact.kgValue', { low: i18n.number(r.kgLow), high: i18n.number(r.kgHigh) }) }}</strong>
                    <span>{{ i18n.t('impact.kg') }}</span>
                  </div>
                </div>
                <p class="note">{{ i18n.t('impact.estimates') }}</p>
                <button type="button" class="btn btn-dark block" (click)="downloadPdf()" [disabled]="busy()">
                  <app-icon name="arrow_right" [size]="18" /> {{ i18n.t('orgs.pdf') }}
                </button>
                <p class="small muted">{{ i18n.t('orgs.generated', { date: i18n.date(r.generatedAt, 'short') }) }}</p>
              </section>
            } @else {
              <div class="skeleton" style="height: 180px"></div>
            }
          }
        }
      } @else {
        <!-- ------------------------------------------------------------ list + create -->
        @if (auth.isLoggedIn() && !creating()) {
          <button type="button" class="btn btn-outline block" (click)="startCreate()">
            <app-icon name="plus" [size]="18" /> {{ i18n.t('orgs.create') }}
          </button>
        }

        @if (creating()) {
          <form class="card create-form" [formGroup]="createForm" (ngSubmit)="create()">
            <input class="input" formControlName="name" [placeholder]="i18n.t('common.name')" />
            <div class="two">
              <select class="input" formControlName="kind">
                <option value="NGO">{{ i18n.t('orgs.kind.NGO') }}</option>
                <option value="CLUB">{{ i18n.t('orgs.kind.CLUB') }}</option>
                <option value="COMPANY">{{ i18n.t('orgs.kind.COMPANY') }}</option>
              </select>
              <input class="input" formControlName="city" [placeholder]="i18n.t('common.city')" />
            </div>
            <input class="input" formControlName="contactEmail" [placeholder]="i18n.t('orgs.contact')" />
            <textarea class="input" formControlName="description" [placeholder]="i18n.t('common.description')"></textarea>
            <button class="btn btn-primary block" type="submit" [disabled]="busy()">
              {{ i18n.t('common.save') }}
            </button>
          </form>
        }

        @if (loading()) {
          <div class="skeleton" style="height: 140px"></div>
        } @else if (organisations().length === 0) {
          <p class="empty card">{{ i18n.t('orgs.empty') }}</p>
        } @else {
          <div class="list">
            @for (o of organisations(); track o.id) {
              <a class="card org" [routerLink]="['/orgs', o.id]">
                <span class="grow">
                  <strong>{{ o.name }}</strong>
                  <span class="small muted">
                    {{ i18n.t('orgs.kind.' + o.kind) }} · {{ o.city }} · {{ o.memberCount }}
                    {{ i18n.t('orgs.members').toLowerCase() }}
                  </span>
                </span>
                @if (o.demo) {
                  <span class="pill">{{ i18n.t('orgs.demo') }}</span>
                }
                <app-icon name="chevron-right" [size]="18" />
              </a>
            }
          </div>
        }
      }
    </div>
  `,
  styles: `
    .back-link {
      align-self: flex-start;
      font-weight: 800;
      color: var(--ink-2);
    }
    .org-head {
      display: flex;
      flex-direction: column;
      gap: 8px;
      align-items: flex-start;
    }
    .row {
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .list-reset {
      list-style: none;
      margin: 0;
      padding: 0;
      display: flex;
      flex-direction: column;
      gap: 12px;
    }
    .line {
      display: flex;
      align-items: center;
      gap: 10px;
    }
    .mission {
      display: flex;
      flex-direction: column;
      gap: 4px;
      padding-bottom: 10px;
      border-bottom: 1px solid var(--line);
      &:last-child {
        border-bottom: 0;
      }
    }
    .pills {
      display: flex;
      gap: 6px;
      flex-wrap: wrap;
    }
    .inline-form {
      display: grid;
      grid-template-columns: 1fr auto auto;
      gap: 8px;
      margin-top: 14px;
    }
    .role {
      min-width: 110px;
    }
    .mission-form,
    .create-form {
      display: flex;
      flex-direction: column;
      gap: 10px;
      margin-top: 14px;
    }
    .two {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 8px;
    }
    .rse {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 10px;
      margin: 12px 0;
      div {
        background: var(--brand-50);
        border-radius: var(--radius-sm);
        padding: 10px;
        display: flex;
        flex-direction: column;
      }
      strong {
        font-size: 20px;
      }
      span {
        font-size: 12px;
        color: var(--ink-2);
      }
    }
    .note {
      font-size: 12px;
      color: var(--ink-2);
      margin-bottom: 10px;
    }
    .org {
      display: flex;
      align-items: center;
      gap: 10px;
    }
  `,
})
export class OrgsPage {
  protected readonly i18n = inject(I18nService);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(OrganizationService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  /** Route parameter `:id` when a single organisation is open. */
  readonly id = input<string>();

  protected readonly organisations = signal<OrgSummary[]>([]);
  protected readonly detail = signal<OrgDetail | null>(null);
  protected readonly report = signal<RseReport | null>(null);
  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly creating = signal(false);
  protected readonly tab = signal<'members' | 'missions' | 'impact'>('members');

  protected readonly canManage = computed(() => {
    const role = this.detail()?.myRole;
    return role === 'OWNER' || role === 'MANAGER';
  });

  protected readonly createForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(80)]],
    kind: ['NGO'],
    city: ['casablanca'],
    contactEmail: [''],
    description: [''],
  });

  protected readonly inviteForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    role: ['MEMBER'],
  });

  protected readonly missionForm = this.fb.group({
    title: ['', [Validators.required, Validators.maxLength(120)]],
    zone: [''],
    budgetMad: [''],
    rewardDescription: [''],
    equipment: [''],
  });

  constructor() {
    effect(() => {
      const raw = this.id();
      if (raw) void this.loadDetail(Number(raw));
      else void this.loadList();
    });
  }

  protected startCreate(): void {
    this.creating.set(true);
  }

  protected async create(): Promise<void> {
    if (this.createForm.invalid) {
      this.createForm.markAllAsTouched();
      return;
    }
    const v = this.createForm.getRawValue();
    this.busy.set(true);
    try {
      const detail = await firstValueFrom(
        this.api.create({
          name: v.name.trim(),
          kind: v.kind,
          city: v.city.trim() || 'casablanca',
          description: v.description.trim() || null,
          contactEmail: v.contactEmail.trim() || null,
        }),
      );
      this.creating.set(false);
      this.toast.success(this.i18n.t('orgs.created'));
      await this.router.navigate(['/orgs', detail.organization.id]);
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    } finally {
      this.busy.set(false);
    }
  }

  protected async invite(): Promise<void> {
    const org = this.detail();
    if (!org || this.inviteForm.invalid) {
      this.inviteForm.markAllAsTouched();
      return;
    }
    const v = this.inviteForm.getRawValue();
    this.busy.set(true);
    try {
      const updated = await firstValueFrom(
        this.api.invite(org.organization.id, v.email.trim().toLowerCase(), v.role),
      );
      this.detail.set(updated);
      this.inviteForm.reset({ email: '', role: 'MEMBER' });
      this.toast.success(this.i18n.t('orgs.invited'));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    } finally {
      this.busy.set(false);
    }
  }

  protected async addMission(): Promise<void> {
    const org = this.detail();
    if (!org || this.missionForm.invalid) {
      this.missionForm.markAllAsTouched();
      return;
    }
    const v = this.missionForm.getRawValue();
    this.busy.set(true);
    try {
      const updated = await firstValueFrom(
        this.api.addMission(org.organization.id, {
          spotId: null,
          zone: v.zone.trim() || null,
          title: v.title.trim(),
          description: null,
          rewardDescription: v.rewardDescription.trim() || null,
          budgetMad: v.budgetMad ? Number(v.budgetMad) : null,
          equipment: v.equipment.trim() || null,
          startsAt: null,
          endsAt: null,
        }),
      );
      this.detail.set(updated);
      this.missionForm.reset({ title: '', zone: '', budgetMad: '', rewardDescription: '', equipment: '' });
      this.toast.success(this.i18n.t('orgs.missionAdded'));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    } finally {
      this.busy.set(false);
    }
  }

  protected openImpact(): void {
    this.tab.set('impact');
    void this.loadReport();
  }

  protected async downloadPdf(): Promise<void> {
    const org = this.detail();
    if (!org) return;
    this.busy.set(true);
    try {
      const blob = await firstValueFrom(this.api.impactPdf(org.organization.id));
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = `impact-rse-${org.organization.slug}.pdf`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    } finally {
      this.busy.set(false);
    }
  }

  private async loadList(): Promise<void> {
    this.loading.set(true);
    try {
      this.organisations.set(await firstValueFrom(this.api.list()));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('orgs.loadFailed')));
    } finally {
      this.loading.set(false);
    }
  }

  private async loadDetail(id: number): Promise<void> {
    this.loading.set(true);
    this.tab.set('members');
    this.report.set(null);
    try {
      this.detail.set(await firstValueFrom(this.api.get(id)));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('orgs.loadFailed')));
      await this.router.navigateByUrl('/orgs');
    } finally {
      this.loading.set(false);
    }
  }

  private async loadReport(): Promise<void> {
    const org = this.detail();
    if (!org) return;
    try {
      this.report.set(await firstValueFrom(this.api.impact(org.organization.id)));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    }
  }
}
