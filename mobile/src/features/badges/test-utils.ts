import { BadgeCollectionDocument, BadgeDetailDocument } from './badge-operations';

type Group = 'LANDMARK' | 'CITY' | 'ACHIEVEMENT' | 'MONTHLY';

/** A catalog badge as `BadgeSummary` answers; override any field. */
export function badgeSummary(id: string, overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'BadgeSummary' as const,
    id,
    code: id.toUpperCase().replaceAll('-', '_'),
    name: `Badge ${id}`,
    group: 'LANDMARK' as Group,
    tier: 'STANDARD' as 'STANDARD' | 'SPECIAL',
    artworkKey: `lm-${id}`,
    rewardPoints: 50,
    description: `Description of ${id}.`,
    inCollection: true,
    ...overrides,
  };
}

/**
 * One row of the collection. `state` is `earned`, `locked` or a number of `current` for a badge
 * in progress (target 10).
 */
export function userBadge(
  id: string,
  state: 'earned' | 'locked' | number = 'locked',
  overrides: {
    badge?: Record<string, unknown>;
    month?: string | null;
    earnedAt?: string | null;
  } = {},
) {
  const earned = state === 'earned';
  const target = state === 'locked' ? 1 : 10;
  const current = earned ? target : typeof state === 'number' ? state : 0;
  return {
    __typename: 'UserBadge' as const,
    isEarned: earned,
    earnedAt: overrides.earnedAt ?? (earned ? '2026-10-12T12:00:00Z' : null),
    month: overrides.month ?? null,
    progress: { __typename: 'BadgeProgress' as const, current, target },
    badge: badgeSummary(id, overrides.badge),
  };
}

/** The `BadgeCollection` answer; defaults to an empty visible collection of 50. */
export function badgeCollectionData(
  options: {
    badges?: ReturnType<typeof userBadge>[];
    monthly?: ReturnType<typeof userBadge>[];
    earnedCount?: number;
    totalCount?: number;
    hidden?: boolean;
    hometown?: { code: string; name: string } | null;
  } = {},
) {
  const badges = options.badges ?? [];
  return {
    badgeCollection: {
      __typename: 'BadgeCollection' as const,
      earnedCount: options.earnedCount ?? badges.filter((row) => row.isEarned).length,
      totalCount: options.totalCount ?? 50,
      isContentHidden: options.hidden ?? false,
      hometown: options.hometown
        ? {
            __typename: 'Province' as const,
            ...options.hometown,
            artworkKey: `hometown-${options.hometown.code}`,
          }
        : null,
      badges: options.hidden ? [] : badges,
      monthlyBadges: options.hidden ? [] : (options.monthly ?? []),
    },
  };
}

export function badgeCollectionMock(
  userId: string,
  options: Parameters<typeof badgeCollectionData>[0] = {},
) {
  return {
    request: { query: BadgeCollectionDocument, variables: { userId } },
    result: { data: badgeCollectionData(options) },
  };
}

/** A monthly winner badge row for `month` ('YYYY-MM'). */
export function monthlyBadge(month: string, id = 'monthly-champion') {
  return userBadge(id, 'earned', {
    month,
    badge: {
      group: 'MONTHLY',
      artworkKey: 'monthly-champion',
      name: `Champion ${month}`,
      inCollection: false,
      tier: 'SPECIAL',
    },
  });
}

/** The `BadgeDetail` answer. */
export function badgeDetailData(
  id: string,
  options: {
    state?: 'earned' | 'locked' | number;
    hidden?: boolean;
    place?: boolean;
    city?: boolean;
    month?: string | null;
    badge?: Record<string, unknown>;
  } = {},
) {
  const row = userBadge(id, options.state ?? 'locked', {
    month: options.month,
    badge: options.badge,
  });
  return {
    badge: {
      __typename: 'BadgeDetail' as const,
      isEarned: options.hidden ? false : row.isEarned,
      earnedAt: options.hidden ? null : row.earnedAt,
      month: options.month ?? null,
      isContentHidden: options.hidden ?? false,
      progress: options.hidden ? null : row.progress,
      condition: {
        __typename: 'BadgeCondition' as const,
        rule: 'LANDMARK_ZONE' as const,
        target: null,
        fromHour: null,
        toHour: null,
        text: 'Check in at a place inside the landmark zone.',
      },
      badge: row.badge,
      relatedPlace: options.place
        ? {
            __typename: 'Place' as const,
            id: 'place-7',
            name: 'Topkapi Palace',
            locality: 'Fatih',
            adminArea: 'Istanbul',
            category: {
              __typename: 'PlaceCategory' as const,
              code: 'HISTORIC_SITE' as const,
              name: 'Historic site',
              iconKey: 'historic-site',
            },
          }
        : null,
      relatedCity: options.city
        ? { __typename: 'City' as const, code: '34', name: 'Istanbul' }
        : null,
    },
  };
}

export function badgeDetailMock(
  id: string,
  options: Parameters<typeof badgeDetailData>[1] = {},
  variables: { userId?: string; month?: string } = {},
) {
  return {
    request: { query: BadgeDetailDocument, variables: { id, ...variables } },
    result: { data: badgeDetailData(id, options) },
  };
}
