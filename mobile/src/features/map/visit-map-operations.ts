import { graphql } from '@/graphql';

/**
 * Everything the visit map of a user needs in one request (PRD section 16): every visited place
 * with its position (the map clusters them on the device), the visited cities and countries, and
 * whether the user's content is hidden from the viewer (a hidden map is an empty list, not an
 * error). A blocked, suspended or unknown user answers `NOT_FOUND`.
 */
export const VisitMapDocument = graphql(`
  query VisitMap($userId: ID!) {
    user(id: $userId) {
      id
      isContentHidden
    }
    visitedPlaces(userId: $userId) {
      placeId
      name
      category
      latitude
      longitude
      visitCount
      firstVisitAt
      lastVisitAt
    }
    visitedRegions(userId: $userId) {
      cities {
        key
        name
        provinceCode
        countryCode
        placesCount
        lastVisitAt
      }
      countries {
        countryCode
        name
        placesCount
        lastVisitAt
      }
    }
  }
`);

/** The visits of a user at one place (the visit list of a marker), newest first, a page at a time. */
export const UserPlaceCheckInsDocument = graphql(`
  query UserPlaceCheckIns($userId: ID!, $placeId: ID!, $after: String) {
    userCheckIns(userId: $userId, placeId: $placeId, after: $after) {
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
