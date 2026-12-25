import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, shareReplay } from 'rxjs';

import { environment } from '../../../environments/environment';
import {
  ActionLog,
  AdminReview,
  AdminSpot,
  AdminStats,
  AdminUser,
  BadgeDto,
  City,
  HistoryItem,
  Impact,
  Leaderboard,
  OrgDetail,
  OrgSummary,
  Page,
  PublicConfig,
  PurchaseResult,
  ReviewState,
  Role,
  RseReport,
  SponsoredMission,
  Voucher,
  WalletItem,
} from '../models/models';

const API = environment.apiUrl;

@Injectable({ providedIn: 'root' })
export class LeaderboardService {
  private readonly http = inject(HttpClient);

  get(limit = 50): Observable<Leaderboard> {
    return this.http.get<Leaderboard>(`${API}/leaderboard`, { params: { limit } });
  }
}

@Injectable({ providedIn: 'root' })
export class ShopService {
  private readonly http = inject(HttpClient);

  catalogue(): Observable<Voucher[]> {
    return this.http.get<Voucher[]>(`${API}/shop/vouchers`);
  }

  buy(voucherId: number): Observable<PurchaseResult> {
    return this.http.post<PurchaseResult>(`${API}/shop/vouchers/${voucherId}/buy`, null);
  }

  wallet(): Observable<WalletItem[]> {
    return this.http.get<WalletItem[]>(`${API}/wallet`);
  }

  redeem(purchaseId: number): Observable<WalletItem> {
    return this.http.post<WalletItem>(`${API}/wallet/${purchaseId}/redeem`, null);
  }
}

@Injectable({ providedIn: 'root' })
export class HistoryService {
  private readonly http = inject(HttpClient);

  history(): Observable<HistoryItem[]> {
    return this.http.get<HistoryItem[]>(`${API}/me/history`);
  }
}

@Injectable({ providedIn: 'root' })
export class ConfigService {
  private readonly http = inject(HttpClient);

  /** Game rules rarely change: fetched once per session. */
  readonly config$ = this.http.get<PublicConfig>(`${API}/config`).pipe(shareReplay(1));
}

@Injectable({ providedIn: 'root' })
export class ImpactService {
  private readonly http = inject(HttpClient);

  overall(city?: string): Observable<Impact> {
    const params = new HttpParams();
    return this.http.get<Impact>(`${API}/impact`, city ? { params: params.set('city', city) } : {});
  }

  byCity(): Observable<Impact[]> {
    return this.http.get<Impact[]>(`${API}/impact/cities`);
  }
}

@Injectable({ providedIn: 'root' })
export class CityService {
  private readonly http = inject(HttpClient);

  list(): Observable<City[]> {
    return this.http.get<City[]>(`${API}/cities`);
  }
}

@Injectable({ providedIn: 'root' })
export class BadgeService {
  private readonly http = inject(HttpClient);

  /** Full catalogue, with `awardedAt` set on badges the user owns. */
  catalogue(): Observable<BadgeDto[]> {
    return this.http.get<BadgeDto[]>(`${API}/me/badges`);
  }
}

/** Owner-side recourse for a photo the AI refused. */
@Injectable({ providedIn: 'root' })
export class ReviewService {
  private readonly http = inject(HttpClient);

  request(photoId: string, note?: string): Observable<ReviewState> {
    return this.http.post<ReviewState>(`${API}/spots/reviews`, { photoId, note: note ?? null });
  }

  state(photoId: string): Observable<ReviewState> {
    return this.http.get<ReviewState>(`${API}/spots/reviews/${photoId}`);
  }
}

@Injectable({ providedIn: 'root' })
export class OrganizationService {
  private readonly http = inject(HttpClient);
  private readonly base = `${API}/orgs`;

  list(): Observable<OrgSummary[]> {
    return this.http.get<OrgSummary[]>(this.base);
  }

  mine(): Observable<OrgSummary[]> {
    return this.http.get<OrgSummary[]>(`${API}/me/orgs`);
  }

  get(id: number): Observable<OrgDetail> {
    return this.http.get<OrgDetail>(`${this.base}/${id}`);
  }

  create(body: {
    name: string;
    kind: string;
    city: string;
    description: string | null;
    contactEmail: string | null;
  }): Observable<OrgDetail> {
    return this.http.post<OrgDetail>(this.base, body);
  }

  invite(id: number, email: string, role: string): Observable<OrgDetail> {
    return this.http.post<OrgDetail>(`${this.base}/${id}/members`, { email, role });
  }

  addMission(
    id: number,
    body: {
      spotId: number | null;
      zone: string | null;
      title: string;
      description: string | null;
      rewardDescription: string | null;
      budgetMad: number | null;
      equipment: string | null;
      startsAt: string | null;
      endsAt: string | null;
    },
  ): Observable<OrgDetail> {
    return this.http.post<OrgDetail>(`${this.base}/${id}/missions`, body);
  }

  missions(id: number): Observable<SponsoredMission[]> {
    return this.http.get<SponsoredMission[]>(`${this.base}/${id}/missions`);
  }

  impact(id: number, from?: string, to?: string): Observable<RseReport> {
    return this.http.get<RseReport>(`${this.base}/${id}/impact`, { params: { ...(from ? { from } : {}), ...(to ? { to } : {}) } });
  }

  /** The CSR report is generated in French: standard PDF fonts cannot render Arabic. */
  impactPdf(id: number, from?: string, to?: string): Observable<Blob> {
    return this.http.get(`${this.base}/${id}/impact.pdf`, {
      params: { ...(from ? { from } : {}), ...(to ? { to } : {}) },
      responseType: 'blob',
    });
  }
}

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);
  private readonly base = `${API}/admin`;

  stats(): Observable<AdminStats> {
    return this.http.get<AdminStats>(`${this.base}/stats`);
  }

  spots(page = 0): Observable<Page<AdminSpot>> {
    return this.http.get<Page<AdminSpot>>(`${this.base}/spots`, { params: { page } });
  }

  closeSpot(id: number, reason?: string): Observable<void> {
    return this.http.post<void>(`${this.base}/spots/${id}/close`, { reason });
  }

  reopenSpot(id: number): Observable<void> {
    return this.http.post<void>(`${this.base}/spots/${id}/reopen`, {});
  }

  deleteSpot(id: number, reason?: string): Observable<void> {
    let params = new HttpParams();
    if (reason) params = params.set('reason', reason);
    return this.http.delete<void>(`${this.base}/spots/${id}`, { params });
  }

  users(q = '', page = 0): Observable<Page<AdminUser>> {
    return this.http.get<Page<AdminUser>>(`${this.base}/users`, { params: { q, page } });
  }

  setRole(userId: number, role: Role): Observable<void> {
    return this.http.put<void>(`${this.base}/users/${userId}/role`, { role });
  }

  log(page = 0): Observable<Page<ActionLog>> {
    return this.http.get<Page<ActionLog>>(`${this.base}/log`, { params: { page } });
  }

  /** Rejected photos whose owner asked for a human decision. */
  reviews(page = 0): Observable<Page<AdminReview>> {
    return this.http.get<Page<AdminReview>>(`${this.base}/reviews`, { params: { page } });
  }

  decideReview(photoId: string, approved: boolean, note?: string): Observable<void> {
    return this.http.post<void>(`${this.base}/reviews/${photoId}`, { approved, note: note ?? null });
  }
}
