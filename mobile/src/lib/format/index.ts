/**
 * Locale-aware formatting (P1-04). Pure functions that take the UI language explicitly; the
 * `useFormat()` hook binds them to the current language.
 *
 * Hermes ships `Intl.NumberFormat` and `Intl.DateTimeFormat` but its documentation does not list
 * `Intl.PluralRules` or `Intl.RelativeTimeFormat`. So: numbers use explicit separators per
 * language (no dependence on device locale data), plural categories are chosen by the small
 * rule table below, relative times are i18n strings, and only date and time rendering uses
 * `Intl.DateTimeFormat` (with a plain numeric fallback). Dates are shown in the device's local
 * time zone, which is what a traveler expects to see.
 */
import type { LanguageCode } from '../i18n/languages';

export type Translate = (key: string, options?: Record<string, unknown>) => string;

type Separators = { thousands: string; decimal: string };

const separators: Record<LanguageCode, Separators> = {
  tr: { thousands: '.', decimal: ',' },
  en: { thousands: ',', decimal: '.' },
};

const intlLocales: Record<LanguageCode, string> = { tr: 'tr-TR', en: 'en-US' };

/** Plural category for a count: Turkish has no plural distinction, English separates exactly 1. */
export function pluralCategory(lang: LanguageCode, count: number): 'one' | 'other' {
  if (lang === 'tr') return 'other';
  return Math.abs(count) === 1 ? 'one' : 'other';
}

/** Formats a number with the language's separators. `fractionDigits` fixes the decimals. */
export function formatNumber(value: number, lang: LanguageCode, fractionDigits = 0): string {
  if (!Number.isFinite(value)) return '';
  const { thousands, decimal } = separators[lang];
  const fixed = Math.abs(value).toFixed(fractionDigits);
  const [whole, fraction] = fixed.split('.');
  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, thousands);
  const sign = value < 0 && Number(fixed) !== 0 ? '-' : '';
  return `${sign}${grouped}${fraction ? decimal + fraction : ''}`;
}

/** Points are whole numbers: "12.450" in Turkish, "12,450" in English. */
export function formatPoints(points: number, lang: LanguageCode): string {
  return formatNumber(Math.round(points), lang);
}

/** Meters under 1 km ("850 m"), kilometers with one decimal above ("1,3 km" / "1.3 km"). */
export function formatDistance(meters: number, lang: LanguageCode): string {
  const rounded = Math.round(meters);
  if (rounded < 1000) return `${formatNumber(rounded, lang)} m`;
  return `${formatNumber(meters / 1000, lang, 1)} km`;
}

/** A count with its noun by plural rule, from `${baseKey}.one` / `${baseKey}.other` strings. */
export function formatCount(t: Translate, lang: LanguageCode, baseKey: string, count: number) {
  return t(`${baseKey}.${pluralCategory(lang, count)}`, { count: formatNumber(count, lang) });
}

export type DateStyle = 'short' | 'medium' | 'long';

const dateOptions: Record<DateStyle, Intl.DateTimeFormatOptions> = {
  short: { day: 'numeric', month: 'numeric', year: 'numeric' },
  medium: { day: 'numeric', month: 'short', year: 'numeric' },
  long: { day: 'numeric', month: 'long', year: 'numeric' },
};

function pad(value: number): string {
  return value < 10 ? `0${value}` : String(value);
}

function toDate(value: Date | number | string): Date {
  return value instanceof Date ? value : new Date(value);
}

function intl(
  lang: LanguageCode,
  options: Intl.DateTimeFormatOptions,
  date: Date,
  fallback: () => string,
): string {
  try {
    return new Intl.DateTimeFormat(intlLocales[lang], options).format(date);
  } catch {
    return fallback();
  }
}

/** "28 Kas 2026" / "Nov 28, 2026" in the device's local time. */
export function formatDate(
  value: Date | number | string,
  lang: LanguageCode,
  style: DateStyle = 'medium',
): string {
  const date = toDate(value);
  if (Number.isNaN(date.getTime())) return '';
  return intl(
    lang,
    dateOptions[style],
    date,
    () => `${pad(date.getDate())}.${pad(date.getMonth() + 1)}.${date.getFullYear()}`,
  );
}

/** "14:05" in Turkish, "2:05 PM" in English, device local time. */
export function formatTime(value: Date | number | string, lang: LanguageCode): string {
  const date = toDate(value);
  if (Number.isNaN(date.getTime())) return '';
  return intl(
    lang,
    { hour: 'numeric', minute: '2-digit' },
    date,
    () => `${pad(date.getHours())}:${pad(date.getMinutes())}`,
  );
}

export function formatDateTime(
  value: Date | number | string,
  lang: LanguageCode,
  t: Translate,
): string {
  return t('format.dateTime', {
    date: formatDate(value, lang),
    time: formatTime(value, lang),
  });
}

const minute = 60;
const hour = 60 * minute;
const day = 24 * hour;
const week = 7 * day;

/**
 * "just now", "3 minutes ago", "3 hours ago", "2 days ago", "1 week ago"; older than four weeks
 * falls back to the absolute date. Dates slightly in the future (clock skew) read "just now".
 */
export function formatRelativeTime(
  value: Date | number | string,
  lang: LanguageCode,
  t: Translate,
  now: Date | number = Date.now(),
): string {
  const date = toDate(value);
  if (Number.isNaN(date.getTime())) return '';
  const seconds = Math.max(0, Math.floor((toDate(now).getTime() - date.getTime()) / 1000));
  if (seconds < minute) return t('format.relative.now');
  const units: [number, string][] = [
    [hour, 'minute'],
    [day, 'hour'],
    [week, 'day'],
    [week * 4, 'week'],
  ];
  const sizes: Record<string, number> = { minute, hour, day, week };
  for (const [limit, unit] of units) {
    if (seconds < limit) {
      const count = Math.floor(seconds / sizes[unit]);
      return t(`format.relative.${unit}.${pluralCategory(lang, count)}`, {
        count: formatNumber(count, lang),
      });
    }
  }
  return formatDate(date, lang);
}

/** File size for messages: "850 KB" or "2,5 MB" (binary megabytes, one decimal). */
export function formatBytes(bytes: number, lang: LanguageCode): string {
  if (bytes < 1024 * 1024) return `${formatNumber(Math.max(1, Math.round(bytes / 1024)), lang)} KB`;
  return `${formatNumber(bytes / (1024 * 1024), lang, 1)} MB`;
}

/**
 * The country's name in the UI language ("Türkiye" / "Turkey") from an ISO 3166-1 alpha-2 code.
 * `Intl.DisplayNames` may be missing on a runtime; then the code itself is shown.
 */
export function formatCountry(code: string, lang: LanguageCode): string {
  try {
    const names = new Intl.DisplayNames([intlLocales[lang]], { type: 'region' });
    return names.of(code) ?? code;
  } catch {
    return code;
  }
}
