import { graphql } from '@/graphql';

/** Rule values of the compose screen. They are server configuration; the app has no copy. */
export const CheckInRulesDocument = graphql(`
  query CheckInRules {
    checkInRules {
      maxPhotos
      captionMaxLength
      maxUploadBytes
    }
  }
`);

export const BadgeSummaryFieldsFragment = graphql(`
  fragment BadgeSummaryFields on BadgeSummary {
    id
    code
    name
    group
    tier
    artworkKey
    rewardPoints
    description
  }
`);

export const ChallengeSummaryFieldsFragment = graphql(`
  fragment ChallengeSummaryFields on ChallengeSummary {
    id
    title
    current
    target
    status
    rewardPoints
    endsAt
    description
    rewardBadge {
      ...BadgeSummaryFields
    }
  }
`);

/**
 * Records a visit. Idempotent per `clientRequestId`: repeating the call returns the original
 * result with `isReplay` true (BR-3.2). `user` refreshes the cached profile counts and points.
 */
export const CreateCheckInDocument = graphql(`
  mutation CreateCheckIn($input: CreateCheckInInput!) {
    createCheckIn(input: $input) {
      isReplay
      scoringEligible
      nonScoringReason
      points {
        total
        lines {
          reason
          amount
        }
      }
      checkIn {
        id
        caption
        createdAt
        place {
          ...PlaceCardFields
        }
        photos {
          id
          url
          thumbnailUrl
          width
          height
        }
      }
      newBadges {
        ...BadgeSummaryFields
      }
      completedChallenges {
        ...ChallengeSummaryFields
      }
      challengeProgress {
        ...ChallengeSummaryFields
      }
      user {
        ...ProfileFields
      }
    }
  }
`);

/**
 * Everything a check-in card shows (CHK-14 to CHK-17, FEED-2): author, place, caption, photos,
 * the edited marker, the viewer-relative permissions and the social counters (`likeCount`,
 * `commentCount`, `viewerHasLiked`: kept by the server, never derived from a list). One selection for every list and the
 * detail, so one cache entry per check-in is always complete. `viewerCanEdit` and
 * `viewerCanDelete` come from the server; the app never decides ownership itself.
 */
export const CheckInFieldsFragment = graphql(`
  fragment CheckInFields on CheckIn {
    id
    caption
    createdAt
    editedAt
    viewerCanEdit
    viewerCanDelete
    likeCount
    commentCount
    viewerHasLiked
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
    place {
      ...PlaceCardFields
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

/** One check-in. `NOT_FOUND` means it was deleted or is hidden from the viewer. */
export const CheckInDocument = graphql(`
  query CheckIn($id: ID!) {
    checkIn(id: $id) {
      ...CheckInFields
    }
  }
`);

/**
 * The journal of a user, newest first, one page at a time (PRF-4). Hidden content arrives as an
 * empty connection; the profile's `isContentHidden` says why.
 */
export const UserCheckInsDocument = graphql(`
  query UserCheckIns($userId: ID!, $after: String) {
    userCheckIns(userId: $userId, after: $after) {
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

/**
 * Changes the caption and the photos of the viewer's own check-in. `mediaIds` is the complete new
 * ordered list (kept photos by their current id, new photos by their upload id); points never
 * change by editing (BR-4.8).
 */
export const UpdateCheckInDocument = graphql(`
  mutation UpdateCheckIn($input: UpdateCheckInInput!) {
    updateCheckIn(input: $input) {
      checkIn {
        ...CheckInFields
      }
    }
  }
`);

/** Deletes the viewer's own check-in; `user` carries the counters and points after the deletion. */
export const DeleteCheckInDocument = graphql(`
  mutation DeleteCheckIn($input: DeleteCheckInInput!) {
    deleteCheckIn(input: $input) {
      success
      user {
        ...ProfileFields
      }
    }
  }
`);
