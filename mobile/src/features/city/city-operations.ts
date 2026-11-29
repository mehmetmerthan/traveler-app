import { graphql } from '@/graphql';

/**
 * The head of a city page: the city, its place groups with their counts and its badge. The badge
 * is null until the badge catalog exists and for cities without one; the page never assumes it.
 */
export const CityDocument = graphql(`
  query City($code: String!) {
    city(code: $code) {
      code
      name
      provinceCode
      countryCode
      placesCount
      badge {
        id
        code
        name
        group
        tier
        artworkKey
        rewardPoints
      }
      placeGroups {
        group
        placesCount
      }
    }
  }
`);

/** The places of one group of a city, one cursor page at a time. */
export const CityPlacesDocument = graphql(`
  query CityPlaces($code: String!, $group: CityPlaceGroup!, $after: String) {
    city(code: $code) {
      code
      places(group: $group, after: $after) {
        edges {
          cursor
          node {
            ...PlaceCardFields
          }
        }
        pageInfo {
          hasNextPage
          endCursor
        }
      }
    }
  }
`);
