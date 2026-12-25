import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { HistoryItem } from '../../core/models/models';
import { RANK_STYLES } from '../../core/models/ranks';
import { I18nService } from '../../core/i18n/i18n.service';
import { BadgeService, ConfigService, HistoryService } from '../../core/services/api.services';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/services/error-message';
import { SpotService } from '../../core/services/spot.service';
import { ToastService } from '../../core/services/toast.service';
import { IconComponent, IconName } from '../../shared/components/icon.component';
import { LanguageSwitcherComponent } from '../../shared/components/language-switcher.component';
import { RankBadgeComponent } from '../../shared/components/rank-badge.component';
import { TicketSheetComponent } from '../spot/ticket-sheet.component';

const HISTORY_ICONS: Record<HistoryItem['type'], IconName> = {
  CLEANUP: 'leaf',
  ORGANIZER_BONUS: 'star',
  RANK_UP_GIFT: 'gift',
  PURCHASE: 'store',
};

@Component({
  selector: 'app-profile-page',
  imports: [
    FormsModule,
    RouterLink,
    IconComponent,
    RankBadgeComponent,
    TicketSheetComponent,
    LanguageSwitcherComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './profile.page.html',
  styleUrl: './profile.page.scss',
})
export class ProfilePage implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly i18n = inject(I18nService);
  private readonly historyApi = inject(HistoryService);
  private readonly badgeApi = inject(BadgeService);
  private readonly spots = inject(SpotService);
  private readonly toast = inject(ToastService);

  protected readonly history = rxResource({ stream: () => this.historyApi.history() });
  protected readonly cleanups = rxResource({ stream: () => this.spots.myCleanups() });
  protected readonly badges = rxResource({ stream: () => this.badgeApi.catalogue() });
  protected readonly config = toSignal(inject(ConfigService).config$);

  protected readonly tab = signal<'history' | 'cleanups' | 'ranks' | 'badges'>('history');
  protected readonly showTicket = signal(false);
  protected readonly editing = signal(false);
  protected nameDraft = '';

  protected readonly rankStyle = computed(() => {
    const me = this.auth.me();
    return me ? RANK_STYLES[me.rank.current] : null;
  });
  protected readonly rankStyles = RANK_STYLES;
  protected readonly historyIcons = HISTORY_ICONS;

  ngOnInit(): void {
    void this.auth.refreshMe().catch(() => undefined);
  }

  protected startEdit(): void {
    this.nameDraft = this.auth.me()?.displayName ?? '';
    this.editing.set(true);
  }

  protected async saveName(): Promise<void> {
    const name = this.nameDraft.trim();
    if (name.length < 2) {
      this.toast.error(this.i18n.t('profile.nameTooShort'));
      return;
    }
    try {
      await this.auth.updateName(name);
      this.editing.set(false);
      this.toast.success(this.i18n.t('profile.nameUpdated'));
    } catch (e) {
      this.toast.error(errorMessage(e, this.i18n.t('common.error')));
    }
  }
}
