import { formatBytes, formatDistance, formatNumber } from '../format';
import type { LanguageCode } from '../i18n/languages';
import { normalizeError, isKnownErrorCode } from './errors';

type Translate = (key: string, options?: Record<string, unknown>) => string;

function num(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

/**
 * The localized, user-facing message for any failure (BR-23). Raw server text is never shown:
 * the message comes from the code, enriched with its details where they help (wait time,
 * distance, size limit). Unknown codes and unrecognized failures get the generic fallback.
 */
export function errorMessage(error: unknown, t: Translate, lang: LanguageCode): string {
  const { code, details } = normalizeError(error);
  if (!isKnownErrorCode(code)) return t('errors.fallback');

  switch (code) {
    case 'RATE_LIMITED': {
      const seconds = num(details.retryAfterSeconds);
      if (seconds !== null && seconds > 0) {
        const wait = Math.ceil(seconds);
        return t(`errors.RATE_LIMITED_WAIT.${lang === 'en' && wait === 1 ? 'one' : 'other'}`, {
          seconds: formatNumber(wait, lang),
        });
      }
      break;
    }
    case 'TOO_FAR_FROM_PLACE': {
      const distance = num(details.distanceMeters);
      const allowed = num(details.allowedMeters);
      if (distance !== null && allowed !== null) {
        return t('errors.TOO_FAR_FROM_PLACE_DETAIL', {
          distance: formatDistance(distance, lang),
          allowed: formatDistance(allowed, lang),
        });
      }
      break;
    }
    case 'LOCATION_INACCURATE': {
      const meters = num(details.maxAccuracyMeters);
      if (meters !== null) {
        return t('errors.LOCATION_INACCURATE_DETAIL', { meters: formatDistance(meters, lang) });
      }
      break;
    }
    case 'MEDIA_TOO_LARGE': {
      const maxBytes = num(details.maxBytes);
      if (maxBytes !== null) {
        return t('errors.MEDIA_TOO_LARGE_DETAIL', { size: formatBytes(maxBytes, lang) });
      }
      break;
    }
  }
  return t(`errors.${code}`);
}
