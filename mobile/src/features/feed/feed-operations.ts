import { graphql } from '@/graphql';

/**
 * The home feed (FEED-1): the check-ins of the people the viewer follows and the viewer's own,
 * newest first, one cursor page at a time. Every node is a complete `CheckInFields` entry, so the
 * detail opens from the cache.
 */
export const HomeFeedDocument = graphql(`
  query HomeFeed($after: String) {
    homeFeed(after: $after) {
      edges {
        cursor
        node {
          ...CheckInFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);
