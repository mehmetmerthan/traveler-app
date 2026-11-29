import { useCallback, useMemo } from 'react';
import { useTranslation } from 'react-i18next';

import type { LanguageCode } from '../i18n/languages';
import {
  formatCount,
  formatCountry,
  formatDate,
  formatDateTime,
  formatDistance,
  formatNumber,
  formatPoints,
  formatRelativeTime,
  formatTime,
  type DateStyle,
  type Translate,
} from './index';

/** `t` with a plain `(key, options) => string` signature, for the pure helpers in this folder. */
export function useTranslate(): { translate: Translate; lang: LanguageCode } {
  const { t, i18n } = useTranslation();
  const lang: LanguageCode = i18n.language === 'en' ? 'en' : 'tr';
  const translate = useCallback<Translate>((key, options) => t(key, options ?? {}) as string, [t]);
  return { translate, lang };
}

/** The formatters bound to the current UI language; they re-bind when the language changes. */
export function useFormat() {
  const { translate: t, lang } = useTranslate();
  return useMemo(
    () => ({
      lang,
      number: (value: number, fractionDigits?: number) => formatNumber(value, lang, fractionDigits),
      points: (value: number) => formatPoints(value, lang),
      country: (code: string) => formatCountry(code, lang),
      distance: (meters: number) => formatDistance(meters, lang),
      count: (baseKey: string, count: number) => formatCount(t, lang, baseKey, count),
      date: (value: Date | number | string, style?: DateStyle) => formatDate(value, lang, style),
      time: (value: Date | number | string) => formatTime(value, lang),
      dateTime: (value: Date | number | string) => formatDateTime(value, lang, t),
      relative: (value: Date | number | string, now?: Date | number) =>
        formatRelativeTime(value, lang, t, now),
    }),
    [lang, t],
  );
}
