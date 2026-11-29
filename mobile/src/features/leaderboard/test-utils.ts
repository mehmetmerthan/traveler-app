import { userBadge } from '@/features/badges/test-utils';
import { photo } from '@/features/profile/test-utils';

import { LeaderboardDocument } from './leaderboard-operations';
import type { LeaderboardView } from './leaderboard-view';

export type EntryFixture = ReturnType<typeof entryFixture>;

/** A person as `UserRowFields` returns them; override any field. */
export function leaderboardUser(id: string, overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'User' as const,
    id,
    username: `user_${id}`,
    firstName: `First${id}`,
    lastName: `Last${id}`,
    avatar: null as ReturnType<typeof photo> | null,
    viewerRelationship: 'NONE' as string,
    followsViewer: false,
    ...overrides,
  };
}

/** The monthly winner badge of a row (BR-10.9), as `UserBadgeFields` answers it. */
export function winnerBadge(id = 'monthly-1-2026-10', month = '2026-10') {
  return userBadge(id, 'earned', {
    month,
    badge: { group: 'MONTHLY', tier: 'SPECIAL', name: 'October Champion', artworkKey: 'monthly-1' },
  });
}

/** One ranked entry; `rank` and `points` are whatever the test says the server sent. */
export function entryFixture(
  rank: number,
  id: string,
  overrides: {
    points?: number;
    user?: Record<string, unknown>;
    specialBadge?: ReturnType<typeof winnerBadge> | null;
  } = {},
) {
  return {
    __typename: 'LeaderboardEntry' as const,
    rank,
    points: overrides.points ?? 1000 - rank * 10,
    user: leaderboardUser(id, overrides.user),
    specialBadge: overrides.specialBadge ?? null,
  };
}

export type ViewerFixture = {
  __typename: 'LeaderboardViewer';
  isRanked: boolean;
  rank: number | null;
  points: number;
  specialBadge: ReturnType<typeof winnerBadge> | null;
};

/** The viewer entry of an answer: ranked at `rank`, or unranked with `null`. */
export function viewerFixture(
  rank: number | null,
  points = 0,
  specialBadge: ViewerFixture['specialBadge'] = null,
): ViewerFixture {
  return {
    __typename: 'LeaderboardViewer',
    isRanked: rank !== null,
    rank,
    points,
    specialBadge,
  };
}

/**
 * The answer to `leaderboard(audience, period)`; pass `after` for a later page and `next` for the
 * cursor of the page that follows (null on the last one).
 */
export function leaderboardMock(
  view: LeaderboardView,
  entries: EntryFixture[],
  options: {
    next?: string | null;
    after?: string;
    viewer?: ViewerFixture;
    month?: string | null;
    uses?: number;
  } = {},
) {
  const next = options.next ?? null;
  return {
    request: {
      query: LeaderboardDocument,
      variables: options.after ? { ...view, after: options.after } : view,
    },
    result: {
      data: {
        leaderboard: {
          __typename: 'LeaderboardConnection' as const,
          audience: view.audience,
          period: view.period,
          month: options.month === undefined ? monthOf(view) : options.month,
          edges: entries.map((node) => ({
            __typename: 'LeaderboardEdge' as const,
            cursor: `cursor-${node.rank}`,
            node,
          })),
          pageInfo: {
            __typename: 'PageInfo' as const,
            hasNextPage: next !== null,
            endCursor: next,
          },
          viewer: options.viewer ?? viewerFixture(null),
        },
      },
    },
    maxUsageCount: options.uses ?? 1,
  };
}

function monthOf(view: LeaderboardView): string | null {
  return view.period === 'THIS_MONTH' ? '2026-11' : null;
}

export const views = {
  globalMonth: { audience: 'GLOBAL', period: 'THIS_MONTH' },
  globalAll: { audience: 'GLOBAL', period: 'ALL_TIME' },
  friendsMonth: { audience: 'FRIENDS', period: 'THIS_MONTH' },
  friendsAll: { audience: 'FRIENDS', period: 'ALL_TIME' },
} as const satisfies Record<string, LeaderboardView>;
