import { ChangeDetectionStrategy, Component, inject } from '@angular/core';

import { I18nService } from '../../core/i18n/i18n.service';

/** Three-way language switch. The document `dir` follows the chosen language automatically. */
@Component({
  selector: 'app-language-switcher',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="segmented compact" role="group" aria-label="Language">
      @for (l of i18n.langs; track l.code) {
        <button
          type="button"
          [class.active]="i18n.lang() === l.code"
          [attr.aria-pressed]="i18n.lang() === l.code"
          (click)="i18n.set(l.code)"
        >
          {{ l.code.toUpperCase() }}
        </button>
      }
    </div>
  `,
  styles: `
    .compact {
      width: fit-content;
      padding: 3px;
      button {
        min-height: 30px;
        min-width: 42px;
        font-size: 12px;
        letter-spacing: 0.02em;
      }
    }
  `,
})
export class LanguageSwitcherComponent {
  protected readonly i18n = inject(I18nService);
}
