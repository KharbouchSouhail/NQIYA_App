import { TitleCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';

import { I18nService } from '../../core/i18n/i18n.service';
import { ImpactService } from '../../core/services/api.services';
import { IconComponent } from '../../shared/components/icon.component';

/** Public impact dashboard. Everything comes from cleaned missions; weights are AI estimates. */
@Component({
  selector: 'app-impact-page',
  imports: [RouterLink, IconComponent, TitleCasePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <a routerLink="/map" class="icon-btn" [attr.aria-label]="i18n.t('common.back')">
          <app-icon name="chevron-left" />
        </a>
        <h1>{{ i18n.t('impact.title') }}</h1>
      </header>

      <p class="muted">{{ i18n.t('impact.subtitle') }}</p>

      @if (overall.isLoading()) {
        <div class="skeleton" style="height: 200px"></div>
      } @else if (overall.value(); as total) {
        <section class="hero card">
          <div class="headline">
            <span class="big">{{ i18n.number(total.missions) }}</span>
            <span class="small muted">{{ i18n.t('impact.missions') }}</span>
          </div>
          <div class="grid">
            <div class="stat">
              <app-icon name="users" [size]="20" />
              <strong>{{ i18n.number(total.volunteers) }}</strong>
              <span>{{ i18n.t('impact.volunteers') }}</span>
            </div>
            <div class="stat">
              <app-icon name="clock" [size]="20" />
              <strong>{{ i18n.number(total.volunteerHours, 1) }}</strong>
              <span>{{ i18n.t('impact.hours') }}</span>
            </div>
            <div class="stat">
              <app-icon name="leaf" [size]="20" />
              <strong>{{ i18n.t('impact.kgValue', { low: i18n.number(total.kgLow), high: i18n.number(total.kgHigh) }) }}</strong>
              <span>{{ i18n.t('impact.kg') }}</span>
            </div>
            <div class="stat">
              <app-icon name="pin" [size]="20" />
              <strong>{{ i18n.number(total.neighborhoods) }}</strong>
              <span>{{ i18n.t('impact.neighborhoods') }}</span>
            </div>
          </div>
          @if (total.city) {
            <p class="pill">{{ cityName() }}</p>
          }
        </section>

        <p class="note">
          <app-icon name="sparkles" [size]="16" />
          {{ i18n.t('impact.estimates') }}
        </p>
      } @else if (overall.error()) {
        <p class="empty card">{{ i18n.t('impact.loadFailed') }}</p>
      }

      <section class="card">
        <h2 class="card-title">{{ i18n.t('impact.byCity') }}</h2>
        @if (cities.isLoading()) {
          <div class="skeleton" style="height: 120px"></div>
        } @else if ((cities.value() ?? []).length === 0) {
          <p class="muted small">{{ i18n.t('impact.empty') }}</p>
        } @else {
          <ul class="cities">
            @for (c of cities.value(); track c.city) {
              <li>
                <button type="button" class="city" [class.active]="city() === c.city" (click)="select(c.city)">
                  <span class="name">{{ c.city | titlecase }}</span>
                  <span class="small muted">
                    {{ c.missions }} · {{ i18n.number(c.kgLow) }}–{{ i18n.number(c.kgHigh) }} kg
                  </span>
                </button>
              </li>
            }
            <li>
              <button type="button" class="city" [class.active]="city() === null" (click)="select(null)">
                <span class="name">{{ i18n.t('impact.allCities') }}</span>
              </button>
            </li>
          </ul>
        }
      </section>
    </div>
  `,
  styles: `
    .hero {
      display: flex;
      flex-direction: column;
      gap: 14px;
      background: linear-gradient(160deg, var(--brand-800), var(--brand-600));
      color: #fff;
      border: 0;
    }
    .headline {
      display: flex;
      align-items: baseline;
      gap: 8px;
    }
    .big {
      font-size: 44px;
      font-weight: 900;
      line-height: 1;
    }
    .hero .muted {
      color: rgba(255, 255, 255, 0.75);
    }
    .grid {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 10px;
    }
    .stat {
      background: rgba(255, 255, 255, 0.14);
      border-radius: var(--radius-sm);
      padding: 12px;
      display: flex;
      flex-direction: column;
      gap: 2px;
      strong {
        font-size: 20px;
      }
      span {
        font-size: 12px;
        opacity: 0.85;
      }
    }
    .hero .pill {
      align-self: flex-start;
      background: rgba(255, 255, 255, 0.2);
      color: #fff;
    }
    .note {
      display: flex;
      align-items: center;
      gap: 8px;
      font-size: 12.5px;
      color: var(--ink-2);
    }
    .cities {
      list-style: none;
      margin: 0;
      padding: 0;
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .city {
      width: 100%;
      display: flex;
      justify-content: space-between;
      gap: 12px;
      align-items: center;
      padding: 10px 12px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--line);
      background: var(--surface);
      cursor: pointer;
      text-align: start;
      &.active {
        border-color: var(--brand-500);
        background: var(--brand-50);
      }
    }
    .name {
      font-weight: 800;
    }
  `,
})
export class ImpactPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(ImpactService);

  protected readonly city = signal<string | null>(null);
  protected readonly overall = rxResource({ stream: () => this.api.overall(this.city() ?? undefined) });
  protected readonly cities = rxResource({ stream: () => this.api.byCity() });

  protected readonly cityName = computed(() => {
    const slug = this.city();
    const match = this.cities.value()?.find((c) => c.city === slug);
    return match?.city ?? slug ?? '';
  });

  protected select(city: string | null): void {
    this.city.set(city);
  }
}
