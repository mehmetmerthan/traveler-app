import { graphql } from '@/graphql';

/**
 * One leaderboard view (PRD 21, BR-10), a cursor page at a time. Ranks, points and the order are
 * the server's; the answer also carries the viewer's own place (`viewer`), whichever page was
 * asked for (BR-10.6). A private account arrives with its basic identity only (BR-10.8).
 */
export const LeaderboardDocument = graphql(`
  query Leaderboard(
    $audience: LeaderboardAudience!
    $period: LeaderboardPeriod!
    $first: Int
    $after: String
  ) {
    leaderboard(audience: $audience, period: $period, first: $first, after: $after) {
      audience
      period
      month
      edges {
        cursor
        node {
          rank
          points
          user {
            ...UserRowFields
          }
          specialBadge {
            ...UserBadgeFields
          }
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
      viewer {
        isRanked
        rank
        points
        specialBadge {
          ...UserBadgeFields
        }
      }
    }
  }
`);
