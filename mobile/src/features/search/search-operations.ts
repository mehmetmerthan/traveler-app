import { graphql } from '@/graphql';

/**
 * Users matching a name or username, best match first, one cursor page at a time. The server
 * answers VALIDATION_FAILED while the text is too short; the screen treats that as "keep typing".
 */
export const SearchUsersDocument = graphql(`
  query SearchUsers($text: String!, $after: String) {
    searchUsers(text: $text, after: $after) {
      edges {
        cursor
        node {
          ...UserRowFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);

/** What a city row needs. A city is identified by its code (`VisitedCity.key`). */
export const CityRowFieldsFragment = graphql(`
  fragment CityRowFields on City {
    code
    name
    countryCode
    placesCount
  }
`);

/** Cities matching a name, prefix matches first, one cursor page at a time. */
export const SearchCitiesDocument = graphql(`
  query SearchCities($text: String!, $after: String) {
    searchCities(text: $text, after: $after) {
      edges {
        cursor
        node {
          ...CityRowFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);

/** Places matching a name or address: one bounded list, not paged (the server's own limit). */
export const SearchPlacesDocument = graphql(`
  query SearchPlaces($text: String!) {
    searchPlaces(text: $text) {
      distanceMeters
      place {
        ...PlaceCardFields
      }
    }
  }
`);
