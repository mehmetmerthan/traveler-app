import { graphql } from '@/graphql';

/**
 * Everything a challenge card shows (CHL-1 to CHL-9): rule, progress in its unit, the window, the
 * server-computed `remainingSeconds` and the reward. One selection for the three sections.
 */
export const ChallengeCardFieldsFragment = graphql(`
  fragment ChallengeCardFields on ChallengeSummary {
    id
    title
    description
    ruleType
    unit
    current
    target
    status
    startsAt
    endsAt
    completedAt
    remainingSeconds
    periodMonth
    rewardPoints
    rewardBadge {
      ...BadgeSummaryFields
    }
  }
`);

/**
 * One section of the viewer's own challenges (BR-9.6), a cursor page at a time. The server owns
 * the order of each section; nothing about the rules is decided in the app.
 */
export const ChallengesDocument = graphql(`
  query Challenges($section: ChallengeSection!, $first: Int, $after: String) {
    challenges(section: $section, first: $first, after: $after) {
      edges {
        cursor
        node {
          ...ChallengeCardFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);
