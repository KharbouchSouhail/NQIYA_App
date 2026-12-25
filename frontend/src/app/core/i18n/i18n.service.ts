import { DOCUMENT } from '@angular/common';
import { computed, effect, inject, Injectable, signal } from '@angular/core';

import { DICTIONARIES, Lang, LANGS } from './dictionaries';

const STORAGE_KEY = 'nqiya.lang';

type DateKind = 'short' | 'long' | 'date' | 'monthYear';

const DATE_OPTIONS: Record<DateKind, Intl.DateTimeFormatOptions> = {
  short: { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' },
  long: { weekday: 'long', day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' },
  date: { day: 'numeric', month: 'short', year: 'numeric' },
  monthYear: { month: 'short', year: 'numeric' },
};

const LOCALES: Record<Lang, string> = { fr: 'fr-MA', ar: 'ar-MA', en: 'en-GB' };

/**
 * Tiny signal-based i18n with no runtime dependency. Templates call `i18n.t('key')` (or `i18n.date(...)`);
 * switching the language updates the document `lang`/`dir`, so RTL needs no extra layout code.
 */
@Injectable({ providedIn: 'root' })
export class I18nService {
  private readonly doc = inject(DOCUMENT);

  private readonly langSignal = signal<Lang>(storedLang());
  readonly lang = this.langSignal.asReadonly();
  readonly langs = LANGS;
  readonly dir = computed<'ltr' | 'rtl'>(() => (this.lang() === 'ar' ? 'rtl' : 'ltr'));
  readonly isRtl = computed(() => this.dir() === 'rtl');
  readonly locale = computed(() => LOCALES[this.lang()]);

  constructor() {
    effect(() => {
      const lang = this.lang();
      const root = this.doc.documentElement;
      root.setAttribute('lang', lang);
      root.setAttribute('dir', this.dir());
      root.classList.toggle('rtl', lang === 'ar');
      try {
        localStorage.setItem(STORAGE_KEY, lang);
      } catch {
        /* storage unavailable */
      }
    });
  }

  set(lang: Lang): void {
    this.langSignal.set(lang);
  }

  cycle(): void {
    const order = this.langs.map((l) => l.code);
    const index = order.indexOf(this.lang());
    this.set(order[(index + 1) % order.length]);
  }

  /** Short label of the active language, e.g. `FR`. */
  readonly shortLabel = computed(() => this.lang().toUpperCase());

  /** Translate a key. Unknown keys fall back to French, then to the key itself. */
  t(key: string, params?: Record<string, string | number>): string {
    const lang = this.lang();
    const text = DICTIONARIES[lang][key] ?? DICTIONARIES.fr[key] ?? key;
    return params ? interpolate(text, params) : text;
  }

  /** Badge name/description come from the database; prefer the local dictionary when it exists. */
  badgeText(code: string, field: 'name' | 'description', fallback: string): string {
    const key = `badge.${code}.${field}`;
    const dictionaries = DICTIONARIES[this.lang()];
    return dictionaries[key] ?? fallback;
  }

  date(value: string | number | Date | null | undefined, kind: DateKind = 'short'): string {
    if (value == null) return '';
    const date = value instanceof Date ? value : new Date(value);
    if (Number.isNaN(date.getTime())) return '';
    return new Intl.DateTimeFormat(this.locale(), DATE_OPTIONS[kind]).format(date);
  }

  number(value: number | null | undefined, digits = 0): string {
    if (value == null || Number.isNaN(value)) return '0';
    return new Intl.NumberFormat(this.locale(), {
      minimumFractionDigits: digits,
      maximumFractionDigits: digits,
    }).format(value);
  }

  /** Category labels are enum names on the wire (`WASTE`, `SCHOOL`…). */
  category(value: string | null | undefined): string {
    return value ? this.t(`category.${value.toLowerCase()}`) : this.t('spot.noCategory');
  }

  /** Dirt level labels (`LOW`, `MEDIUM`, `HIGH`). */
  dirt(value: string | null | undefined): string {
    return value ? this.t(`dirt.${value.toUpperCase()}`) : '';
  }

  status(value: string): string {
    return this.t(`status.${value.toLowerCase()}`);
  }
}

function interpolate(text: string, params: Record<string, string | number>): string {
  let out = text;
  for (const [key, value] of Object.entries(params)) {
    out = out.split(`{${key}}`).join(String(value));
  }
  return out;
}

function storedLang(): Lang {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved === 'fr' || saved === 'ar' || saved === 'en') return saved;
  } catch {
    /* storage unavailable */
  }
  const browser = (navigator.language || 'fr').toLowerCase();
  if (browser.startsWith('ar')) return 'ar';
  if (browser.startsWith('en')) return 'en';
  return 'fr';
}
