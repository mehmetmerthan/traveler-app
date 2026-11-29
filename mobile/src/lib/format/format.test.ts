import { i18n, initI18n } from '@/lib/i18n';

import {
  formatBytes,
  formatCount,
  formatCountry,
  formatDate,
  formatDateTime,
  formatDistance,
  formatNumber,
  formatPoints,
  formatRelativeTime,
  formatTime,
  pluralCategory,
} from './index';

initI18n('en');
const t = (lng: 'tr' | 'en') => (key: string, options?: Record<string, unknown>) =>
  i18n.t(key, { ...options, lng }) as string;

describe('numbers and points', () => {
  it('uses a dot for thousands in Turkish and a comma in English', () => {
    expect(formatPoints(12450, 'tr')).toBe('12.450');
    expect(formatPoints(12450, 'en')).toBe('12,450');
    expect(formatNumber(1234567, 'tr')).toBe('1.234.567');
    expect(formatNumber(999, 'tr')).toBe('999');
  });

  it('uses the locale decimal separator and handles negatives', () => {
    expect(formatNumber(1234.5, 'tr', 1)).toBe('1.234,5');
    expect(formatNumber(1234.5, 'en', 1)).toBe('1,234.5');
    expect(formatNumber(-1500, 'en')).toBe('-1,500');
    expect(formatNumber(-0.04, 'en', 1)).toBe('0.0');
  });
});

describe('distance', () => {
  it('shows meters under one kilometer', () => {
    expect(formatDistance(850, 'tr')).toBe('850 m');
    expect(formatDistance(999.4, 'en')).toBe('999 m');
  });

  it('shows kilometers with one decimal and the locale separator', () => {
    expect(formatDistance(1250, 'tr')).toBe('1,3 km');
    expect(formatDistance(1250, 'en')).toBe('1.3 km');
    expect(formatDistance(1000, 'tr')).toBe('1,0 km');
    expect(formatDistance(999.7, 'en')).toBe('1.0 km');
    expect(formatDistance(12040, 'en')).toBe('12.0 km');
  });
});

describe('plural counts', () => {
  it('follows each language rule', () => {
    expect(pluralCategory('en', 1)).toBe('one');
    expect(pluralCategory('en', 0)).toBe('other');
    expect(pluralCategory('tr', 1)).toBe('other');
    expect(formatCount(t('en'), 'en', 'format.units.checkIns', 1)).toBe('1 check-in');
    expect(formatCount(t('en'), 'en', 'format.units.checkIns', 2400)).toBe('2,400 check-ins');
    expect(formatCount(t('tr'), 'tr', 'format.units.followers', 1)).toBe('1 takipçi');
    expect(formatCount(t('tr'), 'tr', 'format.units.points', 2400)).toBe('2.400 puan');
  });
});

describe('dates', () => {
  // Built from local parts so the assertions hold in any time zone.
  const date = new Date(2026, 10, 28, 14, 5);

  it('formats dates in both languages', () => {
    expect(formatDate(date, 'tr')).toMatch(/28 Kas 2026/);
    expect(formatDate(date, 'en')).toMatch(/Nov 28, 2026/);
    expect(formatDate(date, 'tr', 'long')).toMatch(/28 Kasım 2026/);
  });

  it('formats time in both languages', () => {
    expect(formatTime(date, 'tr')).toBe('14:05');
    expect(formatTime(date, 'en')).toMatch(/2:05\s?PM/);
  });

  it('combines date and time', () => {
    expect(formatDateTime(date, 'en', t('en'))).toMatch(/Nov 28, 2026 at 2:05\s?PM/);
    expect(formatDateTime(date, 'tr', t('tr'))).toMatch(/28 Kas 2026, 14:05/);
  });

  it('returns an empty string for an invalid date', () => {
    expect(formatDate('not a date', 'en')).toBe('');
    expect(formatRelativeTime('not a date', 'en', t('en'))).toBe('');
  });
});

describe('relative time', () => {
  const now = new Date(2026, 10, 28, 12, 0, 0);
  const ago = (seconds: number) => new Date(now.getTime() - seconds * 1000);

  it('reads naturally in English', () => {
    const en = (seconds: number) => formatRelativeTime(ago(seconds), 'en', t('en'), now);
    expect(en(10)).toBe('just now');
    expect(en(60)).toBe('1 minute ago');
    expect(en(5 * 60)).toBe('5 minutes ago');
    expect(en(3 * 3600)).toBe('3 hours ago');
    expect(en(2 * 86400)).toBe('2 days ago');
    expect(en(14 * 86400)).toBe('2 weeks ago');
  });

  it('reads naturally in Turkish', () => {
    const tr = (seconds: number) => formatRelativeTime(ago(seconds), 'tr', t('tr'), now);
    expect(tr(10)).toBe('şimdi');
    expect(tr(60)).toBe('1 dakika önce');
    expect(tr(3 * 3600)).toBe('3 saat önce');
    expect(tr(2 * 86400)).toBe('2 gün önce');
    expect(tr(7 * 86400)).toBe('1 hafta önce');
  });

  it('falls back to the absolute date after four weeks and treats the future as now', () => {
    expect(formatRelativeTime(ago(40 * 86400), 'en', t('en'), now)).toMatch(/Oct 19, 2026/);
    expect(formatRelativeTime(ago(-30), 'en', t('en'), now)).toBe('just now');
  });
});

describe('file size', () => {
  it('formats kilobytes and megabytes with the locale decimal', () => {
    expect(formatBytes(512 * 1024, 'en')).toBe('512 KB');
    expect(formatBytes(2.5 * 1024 * 1024, 'tr')).toBe('2,5 MB');
  });
});

describe('formatCountry', () => {
  it('names a country or falls back to the code when the runtime cannot', () => {
    const name = formatCountry('TR', 'en');
    expect(['Turkey', 'Türkiye', 'TR']).toContain(name);
    const spy = jest.spyOn(Intl, 'DisplayNames').mockImplementation(() => {
      throw new Error('DisplayNames is not available');
    });
    try {
      expect(formatCountry('TR', 'tr')).toBe('TR');
    } finally {
      spy.mockRestore();
    }
  });
});
