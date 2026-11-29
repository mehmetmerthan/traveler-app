import { graphql } from '@/graphql';

/** What a place row, a place summary and the compose header need; one cache entry per place. */
export const PlaceCardFieldsFragment = graphql(`
  fragment PlaceCardFields on Place {
    id
    name
    address
    locality
    adminArea
    countryCode
    latitude
    longitude
    category {
      code
      name
      iconKey
    }
  }
`);

/**
 * Places around a position, nearest first as the server orders them. The radius is a server
 * rule; `query` narrows by name (the server answers VALIDATION_FAILED while it is too short).
 */
export const NearbyPlacesDocument = graphql(`
  query NearbyPlaces($position: PositionInput!, $query: String) {
    nearbyPlaces(position: $position, query: $query) {
      distanceMeters
      place {
        ...PlaceCardFields
      }
    }
  }
`);

/** One place by id: compose reads it (from the cache when the nearby list already loaded it). */
export const PlaceCardDocument = graphql(`
  query PlaceCard($id: ID!) {
    place(id: $id) {
      ...PlaceCardFields
    }
  }
`);
