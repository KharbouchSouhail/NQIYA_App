import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthResponse, Me, RequestCodeResponse } from '../models/models';

/** Where older versions kept the token; removed on startup. */
const LEGACY_TOKEN_KEY = 'nqiya.token';

/**
 * Session state, exposed as signals.
 * The short-lived access token lives in memory only, so an XSS can't read it from storage. The session itself is an
 * HttpOnly refresh cookie that scripts can't touch; it is exchanged for a new access token at startup and on 401.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly api = `${environment.apiUrl}`;

  private readonly tokenSignal = signal<string | null>(null);
  private readonly meSignal = signal<Me | null>(null);
  private restoring: Promise<void> | null = null;
  private refreshing: Promise<string | null> | null = null;

  readonly token = this.tokenSignal.asReadonly();
  readonly me = this.meSignal.asReadonly();
  readonly isLoggedIn = computed(() => this.tokenSignal() !== null);
  readonly isAdmin = computed(() => this.meSignal()?.role === 'ADMIN');

  /** Resumes the session from the refresh cookie. Runs once; every caller awaits the same attempt. Never throws. */
  restore(): Promise<void> {
    this.restoring ??= (async () => {
      removeLegacyToken();
      await this.refreshAccessToken();
    })();
    return this.restoring;
  }

  requestCode(email: string): Promise<RequestCodeResponse> {
    return firstValueFrom(this.http.post<RequestCodeResponse>(`${this.api}/auth/request-code`, { email }));
  }

  async verify(email: string, code: string): Promise<AuthResponse> {
    const res = await firstValueFrom(this.http.post<AuthResponse>(`${this.api}/auth/verify`, { email, code }));
    this.apply(res);
    return res;
  }

  /** Jury demo session, only available when the server runs with DEMO_MODE=true. */
  async demoLogin(): Promise<AuthResponse> {
    const res = await firstValueFrom(this.http.post<AuthResponse>(`${this.api}/auth/demo`, null));
    this.apply(res);
    return res;
  }

  /**
   * Trades the refresh cookie for a new access token. Concurrent callers share one request, since each refresh
   * rotates the cookie. Returns null (and clears the session) when the session is over.
   */
  refreshAccessToken(): Promise<string | null> {
    this.refreshing ??= this.doRefresh().finally(() => (this.refreshing = null));
    return this.refreshing;
  }

  async refreshMe(): Promise<Me> {
    const me = await firstValueFrom(this.http.get<Me>(`${this.api}/me`));
    this.meSignal.set(me);
    return me;
  }

  async updateName(displayName: string): Promise<Me> {
    const me = await firstValueFrom(this.http.patch<Me>(`${this.api}/me`, { displayName }));
    this.meSignal.set(me);
    return me;
  }

  /** Optimistically patch wallet numbers after a payout or purchase. */
  patchMe(patch: Partial<Me>): void {
    const current = this.meSignal();
    if (current) this.meSignal.set({ ...current, ...patch });
  }

  /** Revokes the session on the server too, so a copied cookie stops working. */
  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.http.post<void>(`${this.api}/auth/logout`, null));
    } catch {
      /* offline: the cookie expires on its own */
    }
    this.clear();
    void this.router.navigateByUrl('/map');
  }

  /** Drops the in-memory session. */
  clear(): void {
    this.tokenSignal.set(null);
    this.meSignal.set(null);
  }

  private async doRefresh(): Promise<string | null> {
    // Another tab may have rotated the cookie a moment ago: one retry picks up the new one.
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const res = await firstValueFrom(this.http.post<AuthResponse>(`${this.api}/auth/refresh`, null));
        this.apply(res);
        return res.token;
      } catch (err) {
        // NO_SESSION = no cookie at all (a visitor who never logged in): nothing to retry
        const retryable =
          err instanceof HttpErrorResponse && err.status === 401 && err.error?.code !== 'NO_SESSION' && attempt === 0;
        if (!retryable) break;
        await new Promise((resolve) => setTimeout(resolve, 600));
      }
    }
    this.clear();
    return null;
  }

  private apply(res: AuthResponse): void {
    this.tokenSignal.set(res.token);
    this.meSignal.set(res.user);
  }
}

function removeLegacyToken(): void {
  try {
    localStorage.removeItem(LEGACY_TOKEN_KEY);
  } catch {
    /* storage unavailable */
  }
}
