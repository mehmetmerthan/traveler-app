import { graphql } from '@/graphql';

/** The catalog data of a badge with one user's state of it; one shape for the grid and the monthly winners. */
export const UserBadgeFieldsFragment = graphql(`
  fragment UserBadgeFields on UserBadge {
    isEarned
    earnedAt
    month
    progress {
      current
      target
    }
    badge {
      id
      code
      name
      group
      tier
      artworkKey
      rewardPoints
      description
      inCollection
    }
  }
`);

/**
 * The badges page of a user (PRD 18.4) in one request: the collection in catalog order, the
 * "x / 50" numbers, the hometown and the monthly winner badges. Hidden content arrives as empty
 * lists with `isContentHidden`; the counts and the hometown stay visible (D-074).
 */
export const BadgeCollectionDocument = graphql(`
  query BadgeCollection($userId: ID!) {
    badgeCollection(userId: $userId) {
      earnedCount
      totalCount
      isContentHidden
      hometown {
        code
        name
        artworkKey
      }
      badges {
        ...UserBadgeFields
      }
      monthlyBadges {
        ...UserBadgeFields
      }
    }
  }
`);

/** One badge with a user's state (BDG-8). `userId` omitted means the viewer; `month` selects a monthly winner badge. */
export const BadgeDetailDocument = graphql(`
  query BadgeDetail($id: ID!, $userId: ID, $month: String) {
    badge(id: $id, userId: $userId, month: $month) {
      isEarned
      earnedAt
      month
      isContentHidden
      progress {
        current
        target
      }
      condition {
        rule
        target
        fromHour
        toHour
        text
      }
      badge {
        id
        code
        name
        group
        tier
        artworkKey
        rewardPoints
        description
        inCollection
      }
      relatedPlace {
        id
        name
        locality
        adminArea
        category {
          code
          name
          iconKey
        }
      }
      relatedCity {
        code
        name
      }
    }
  }
`);
