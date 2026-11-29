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

/**
 * Everything the place detail shows (PLC-1): the card fields plus the photo, the badge hints and
 * the viewer's visit summary. All viewer-relative values come from the server.
 */
export const PlaceDetailDocument = graphql(`
  query PlaceDetail($id: ID!) {
    place(id: $id) {
      ...PlaceCardFields
      provinceCode
      photo {
        url
        attribution
      }
      grantsBadge
      obtainableBadges {
        id
        code
        name
        group
        tier
        artworkKey
        rewardPoints
      }
      viewerVisitCount
      viewerFirstVisitAt
      viewerLastVisitAt
    }
  }
`);

/** What a compact check-in item needs; P3-06's full card extends this selection. */
export const PlaceCheckInFieldsFragment = graphql(`
  fragment PlaceCheckInFields on CheckIn {
    id
    caption
    createdAt
    author {
      id
      username
      firstName
      lastName
      avatar {
        id
        url
        thumbnailUrl
        width
        height
      }
    }
    photos {
      id
      url
      thumbnailUrl
      width
      height
    }
  }
`);

/** The check-ins at a place that the viewer may see, newest first, one page at a time. */
export const PlaceCheckInsDocument = graphql(`
  query PlaceCheckIns($placeId: ID!, $after: String) {
    placeCheckIns(placeId: $placeId, after: $after) {
      edges {
        cursor
        node {
          ...PlaceCheckInFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);
