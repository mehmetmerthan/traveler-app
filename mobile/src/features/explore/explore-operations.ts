import { graphql } from '@/graphql';

/**
 * One place of an explore list: the place card fields plus the two numbers the server adds. The
 * distance is null without a position; the check-in count is an anonymous aggregate (BR-13.5).
 */
export const ExplorePlaceFieldsFragment = graphql(`
  fragment ExplorePlaceFields on ExplorePlace {
    distanceMeters
    recentCheckInCount
    place {
      ...PlaceCardFields
    }
  }
`);

/**
 * The sections of the Explore tab. Without a position the server leaves NEARBY out (it is absent,
 * not empty), so the app never has to decide that itself.
 */
export const ExploreSectionsDocument = graphql(`
  query ExploreSections($position: PositionInput) {
    exploreSections(position: $position) {
      kind
      hasMore
      places {
        ...ExplorePlaceFields
      }
    }
  }
`);

/** The full list of one section ("see all"), one cursor page at a time. */
export const ExploreSectionDocument = graphql(`
  query ExploreSection($kind: ExploreSectionKind!, $position: PositionInput, $after: String) {
    exploreSection(kind: $kind, position: $position, after: $after) {
      edges {
        cursor
        node {
          ...ExplorePlaceFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);
