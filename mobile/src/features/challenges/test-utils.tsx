import { ChallengesDocument } from './challenge-operations';

/** One challenge as `ChallengeCardFields` returns it; override any field. */
export function challengeFixture(id = 'ch-1', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'ChallengeSummary' as const,
    id,
    title: `Challenge ${id}`,
    description: `Check in three times for ${id}`,
    ruleType: 'TOTAL_CHECKINS' as string,
    unit: 'CHECKINS' as string,
    current: 1,
    target: 3,
    status: 'ACTIVE' as 'ACTIVE' | 'COMPLETED' | 'EXPIRED',
    startsAt: '2026-11-01T00:00:00Z',
    endsAt: '2026-12-01T00:00:00Z',
    completedAt: null as string | null,
    remainingSeconds: 90061,
    periodMonth: '2026-11' as string | null,
    rewardPoints: 120,
    rewardBadge: null as object | null,
    ...overrides,
  };
}

/** A completed challenge (most recent first in its section). */
export const completedFixture = (id: string, overrides: Record<string, unknown> = {}) =>
  challengeFixture(id, {
    status: 'COMPLETED',
    current: 3,
    remainingSeconds: 0,
    completedAt: '2026-11-20T09:00:00Z',
    ...overrides,
  });

/** An ended, uncompleted challenge. */
export const pastFixture = (id: string, overrides: Record<string, unknown> = {}) =>
  challengeFixture(id, {
    status: 'EXPIRED',
    current: 1,
    remainingSeconds: 0,
    endsAt: '2026-10-31T12:00:00Z',
    periodMonth: '2026-10',
    ...overrides,
  });

export const rewardBadgeFixture = (id = 'badge-r', name = 'Night Owl') => ({
  __typename: 'BadgeSummary' as const,
  id,
  code: 'ACH_NIGHT_OWL',
  name,
  group: 'ACHIEVEMENT' as const,
  tier: 'STANDARD' as const,
  artworkKey: 'ach-night-owl',
  rewardPoints: 0,
  description: 'Check in after dark.',
});

/** A page of challenges; `next` is the cursor of the following page or null. */
export function challengesPage(nodes: ReturnType<typeof challengeFixture>[], next: string | null) {
  return {
    __typename: 'ChallengeConnection' as const,
    edges: nodes.map((node) => ({
      __typename: 'ChallengeEdge' as const,
      cursor: `cursor-${node.id}`,
      node,
    })),
    pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
  };
}

/**
 * The answer to `challenges(section)`; pass `after` for a later page. `uses` is how many requests it
 * answers: the screen asks for the completed section once itself and once more when its tab opens.
 */
export function challengesMock(
  section: 'ACTIVE' | 'COMPLETED' | 'PAST',
  nodes: ReturnType<typeof challengeFixture>[],
  next: string | null = null,
  after?: string,
  uses = 1,
) {
  return {
    request: { query: ChallengesDocument, variables: after ? { section, after } : { section } },
    result: { data: { challenges: challengesPage(nodes, next) } },
    maxUsageCount: uses,
  };
}
