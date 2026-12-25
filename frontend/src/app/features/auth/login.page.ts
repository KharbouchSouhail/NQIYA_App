import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';

import { I18nService } from '../../core/i18n/i18n.service';
import { ConfigService } from '../../core/services/api.services';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/services/error-message';
import { ToastService } from '../../core/services/toast.service';
import { IconComponent } from '../../shared/components/icon.component';
import { LanguageSwitcherComponent } from '../../shared/components/language-switcher.component';
import { LogoComponent } from '../../shared/components/logo.component';

/** Passwordless login: email → 6-digit code, plus the jury demo entry when the server enables it. */
@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, LogoComponent, IconComponent, LanguageSwitcherComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page login">
      <a routerLink="/map" class="icon-btn back" [attr.aria-label]="i18n.t('login.back')">
        <app-icon name="chevron-left" />
      </a>
      <div class="lang"><app-language-switcher /></div>

      <section class="hero">
        <app-logo [size]="56" />
        <h1>
          {{ i18n.t('login.tagline1') }}<br />{{ i18n.t('login.tagline2') }}<br />
          <em>{{ i18n.t('login.tagline3') }}</em>
        </h1>
        <p class="muted">{{ i18n.t('login.subtitle') }}</p>
      </section>

      @if (step() === 'email') {
        <form class="card form pop-in" [formGroup]="emailForm" (ngSubmit)="sendCode()">
          <div class="field">
            <label for="email">{{ i18n.t('common.email') }}</label>
            <input
              id="email"
              class="input"
              type="email"
              formControlName="email"
              autocomplete="email"
              inputmode="email"
              placeholder="you@example.com"
            />
            @if (emailForm.controls.email.touched && emailForm.controls.email.invalid) {
              <span class="error">{{ i18n.t('login.invalidEmail') }}</span>
            }
          </div>
          <button class="btn btn-primary block lg" type="submit" [disabled]="busy()">
            @if (busy()) {
              <span class="spinner"></span>
            }
            {{ i18n.t('login.send') }}
          </button>
        </form>
      } @else {
        <form class="card form pop-in" [formGroup]="codeForm" (ngSubmit)="verify()">
          <p class="small muted">
            {{ i18n.t('login.sentTo') }} <strong>{{ email() }}</strong>.
            <button type="button" class="link" (click)="step.set('email')">{{ i18n.t('login.change') }}</button>
          </p>
          @if (devCode()) {
            <p class="pill gold">{{ i18n.t('login.devCode') }} {{ devCode() }}</p>
          }
          <div class="field">
            <label for="code">{{ i18n.t('login.code') }}</label>
            <input
              id="code"
              class="input code"
              type="text"
              formControlName="code"
              inputmode="numeric"
              autocomplete="one-time-code"
              maxlength="6"
              placeholder="••••••"
            />
          </div>
          <button class="btn btn-primary block lg" type="submit" [disabled]="busy() || codeForm.invalid">
            @if (busy()) {
              <span class="spinner"></span>
            }
            {{ i18n.t('login.verify') }}
          </button>
          <button type="button" class="btn btn-ghost block" (click)="sendCode()" [disabled]="busy()">
            {{ i18n.t('login.resend') }}
          </button>
        </form>
      }

      @if (demoMode()) {
        <div class="demo">
          <button type="button" class="btn btn-dark block" (click)="demo()" [disabled]="busy()">
            <app-icon name="sparkles" [size]="18" /> {{ i18n.t('login.demo') }}
          </button>
          <p class="small muted">{{ i18n.t('login.demoHint') }}</p>
        </div>
      }
    </div>
  `,
  styles: `
    .login {
      padding-bottom: 32px;
      justify-content: center;
      position: relative;
    }
    .back {
      position: absolute;
      top: calc(16px + var(--safe-top));
      inset-inline-start: 16px;
    }
    .lang {
      position: absolute;
      top: calc(16px + var(--safe-top));
      inset-inline-end: 16px;
    }
    .hero {
      display: flex;
      flex-direction: column;
      gap: 14px;
      margin-bottom: 8px;
    }
    h1 {
      font-size: 34px;
      color: var(--brand-900);
      em {
        font-style: normal;
        color: var(--brand-600);
      }
    }
    .form {
      display: flex;
      flex-direction: column;
      gap: 14px;
      padding: 20px;
    }
    .link {
      border: 0;
      background: none;
      color: var(--brand-700);
      font-weight: 800;
      cursor: pointer;
      padding: 0 4px;
    }
    .demo {
      display: flex;
      flex-direction: column;
      gap: 6px;
      text-align: center;
    }
  `,
})
export class LoginPage {
  protected readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder).nonNullable;

  /** Return URL, bound from the `?next=` query parameter. */
  readonly next = input<string>();

  protected readonly demoMode = toSignal(
    inject(ConfigService).config$.pipe(map((c) => c.demoMode)),
    { initialValue: false },
  );

  protected readonly step = signal<'email' | 'code'>('email');
  protected readonly busy = signal(false);
  protected readonly email = signal('');
  protected readonly devCode = signal<string | null>(null);

  protected readonly emailForm = this.fb.group({ email: ['', [Validators.required, Validators.email]] });
  protected readonly codeForm = this.fb.group({ code: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]] });

  protected async sendCode(): Promise<void> {
    if (this.emailForm.invalid) {
      this.emailForm.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    try {
      const email = this.emailForm.getRawValue().email.trim();
      const res = await this.auth.requestCode(email);
      this.email.set(email);
      this.devCode.set(res.devCode);
      this.step.set('code');
      this.toast.success(this.i18n.t('login.sent'));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    } finally {
      this.busy.set(false);
    }
  }

  protected async verify(): Promise<void> {
    this.busy.set(true);
    try {
      const res = await this.auth.verify(this.email(), this.codeForm.getRawValue().code);
      this.toast.success(
        this.i18n.t(res.newUser ? 'login.welcomeNew' : 'login.welcomeBack', { name: res.user.displayName }),
      );
      await this.goNext();
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
      this.codeForm.reset();
    } finally {
      this.busy.set(false);
    }
  }

  protected async demo(): Promise<void> {
    this.busy.set(true);
    try {
      const res = await this.auth.demoLogin();
      this.toast.success(this.i18n.t('login.welcomeBack', { name: res.user.displayName }));
      await this.goNext();
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    } finally {
      this.busy.set(false);
    }
  }

  private async goNext(): Promise<void> {
    const target = this.next();
    await this.router.navigateByUrl(target && target.startsWith('/') && !target.startsWith('//') ? target : '/map');
  }
}
