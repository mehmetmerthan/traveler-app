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
