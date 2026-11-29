import type { Href } from 'expo-router';

import type { NotificationFieldsFragment } from '@/graphql/graphql';
import { routes } from '@/lib/routes';
import type { IconName } from '@/ui';
import type { ColorToken } from '@/ui/theme/colors';

/** A notification as the center and a push tap read it. */
export type NotificationItem = NotificationFieldsFragment;

/** The eight types of BR-15.1. Anything else is an unknown type from a newer server. */
export const knownNotificationTypes = [
  'NEW_FOLLOWER',
  'FOLLOW_REQUEST',
  'FOLLOW_REQUEST_ACCEPTED',
  'CHECKIN_LIKED',
  'CHECKIN_COMMENTED',
  'BADGE_EARNED',
  'CHALLENGE_COMPLETED',
  'MONTHLY_CHAMPION',
] as const;

export type KnownNotificationType = (typeof knownNotificationTypes)[number];

export function isKnownType(type: string): type is KnownNotificationType {
  return (knownNotificationTypes as readonly string[]).includes(type);
}

/** Icon and tint of a type, for the rows that have no actor avatar. */
export const typeAppearance: Record<
  KnownNotificationType,
  { icon: IconName; tone: ColorToken; background: ColorToken }
> = {
  NEW_FOLLOWER: { icon: 'account-plus-outline', tone: 'onPrimarySoft', background: 'primarySoft' },
  FOLLOW_REQUEST: {
    icon: 'account-clock-outline',
    tone: 'onWarningSoft',
    background: 'warningSoft',
  },
  FOLLOW_REQUEST_ACCEPTED: {
    icon: 'account-check-outline',
    tone: 'onSuccessSoft',
    background: 'successSoft',
  },
  CHECKIN_LIKED: { icon: 'heart', tone: 'onAccentSoft', background: 'accentSoft' },
  CHECKIN_COMMENTED: {
    icon: 'comment-text-outline',
    tone: 'onInfoSoft',
    background: 'infoSoft',
  },
  BADGE_EARNED: { icon: 'medal-outline', tone: 'onWarningSoft', background: 'warningSoft' },
  CHALLENGE_COMPLETED: {
    icon: 'flag-checkered',
    tone: 'onSuccessSoft',
    background: 'successSoft',
  },
  MONTHLY_CHAMPION: { icon: 'trophy-outline', tone: 'onWarningSoft', background: 'warningSoft' },
};

/**
 * Where a notification leads (NTF-4). The server's `target` and the references decide, never the
 * type alone; the one exception is a follow request, which opens the requests list where it can
 * be answered. A reference that is missing leaves nothing to open: `null`, and the row only
 * marks itself read. Targets of Phase 5 (badge, challenge, leaderboard) are routed to the screens
 * that exist today and fill in when those screens do.
 */
export function notificationHref(
  notification: Pick<
    NotificationItem,
    'type' | 'target' | 'actor' | 'checkIn' | 'comment' | 'badge'
  >,
  viewerId: string | null,
): Href | null {
  if (!isKnownType(notification.type)) return null;
  switch (notification.target) {
    case 'USER': {
      if (notification.type === 'FOLLOW_REQUEST') return routes.followRequests;
      const actor = notification.actor;
      if (!actor) return null;
      return actor.id === viewerId ? routes.profile : routes.user(actor.id);
    }
    case 'CHECKIN':
      if (!notification.checkIn) return null;
      // A comment notification opens the check-in at that comment.
      return routes.checkIn(notification.checkIn.id, {
        commentId: notification.type === 'CHECKIN_COMMENTED' ? notification.comment?.id : undefined,
      });
    case 'BADGE':
      return notification.badge ? routes.badge(notification.badge.id) : routes.badges;
    case 'CHALLENGE':
      return routes.challenges;
    case 'LEADERBOARD':
      return routes.leaderboard;
    default:
      return null;
  }
}
