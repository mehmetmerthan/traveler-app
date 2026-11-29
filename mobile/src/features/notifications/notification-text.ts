import type { Translate } from '@/lib/format';
import type { LanguageCode } from '@/lib/i18n/languages';

import { isKnownType, type NotificationItem } from './notification-model';

/** "November 2026" / "Kasım 2026" from the server's `YYYY-MM`; the raw value when it is not one. */
export function formatMonth(month: string | null | undefined, lang: LanguageCode): string {
  const match = /^(\d{4})-(\d{2})$/.exec(month ?? '');
  if (!match) return month ?? '';
  const date = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, 1));
  if (Number.isNaN(date.getTime())) return month ?? '';
  return new Intl.DateTimeFormat(lang === 'en' ? 'en-GB' : 'tr-TR', {
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(date);
}

/**
 * The localized sentence of a notification, built from its type and references (BR-15.3: the
 * server sends no display text). Optional references pick a richer wording when present
 * (`...WithPlace`); an unknown type from a newer server gets a neutral sentence.
 */
export function notificationSentence(
  notification: NotificationItem,
  t: Translate,
  lang: LanguageCode,
): string {
  if (!isKnownType(notification.type)) return t('notifications.text.UNKNOWN');
  const actor = notification.actor;
  const name = actor ? `${actor.firstName} ${actor.lastName}`.trim() || actor.username : '';
  const base = `notifications.text.${notification.type}`;
  switch (notification.type) {
    case 'CHECKIN_LIKED':
    case 'CHECKIN_COMMENTED': {
      const place = notification.checkIn?.place.name;
      return place ? t(`${base}WithPlace`, { name, place }) : t(base, { name });
    }
    case 'BADGE_EARNED': {
      const badge = notification.badge?.name;
      return badge ? t(`${base}Named`, { badge }) : t(base);
    }
    case 'CHALLENGE_COMPLETED': {
      const challenge = notification.challenge?.title;
      return challenge ? t(`${base}Named`, { challenge }) : t(base);
    }
    case 'MONTHLY_CHAMPION':
      return t(base, { month: formatMonth(notification.month, lang) });
    default:
      return t(base, { name });
  }
}
