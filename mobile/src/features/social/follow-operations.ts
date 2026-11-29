import { graphql } from '@/graphql';

/**
 * What a follow button and the follow counts need. Every follow operation answers with it, so a
 * profile, a list row and the own profile all refresh from the one normalized `User` entry.
 */
export const FollowStateFieldsFragment = graphql(`
  fragment FollowStateFields on User {
    id
    viewerRelationship
    followsViewer
    hasRequestedViewer
    isContentHidden
    followersCount
    followingCount
  }
`);

/** Just the relationship, readable from any entry that has it (a list row, a profile). */
export const RelationshipFieldFragment = graphql(`
  fragment RelationshipField on User {
    id
    viewerRelationship
  }
`);

/** The result of every follow operation (API_CONTRACT 11): the other user and the viewer, re-read. */
export const FollowPayloadFieldsFragment = graphql(`
  fragment FollowPayloadFields on FollowPayload {
    user {
      ...FollowStateFields
    }
    viewer {
      id
      followersCount
      followingCount
    }
  }
`);

/** Another traveler's profile: the shared profile fields plus the viewer-relative follow state. */
export const UserProfileDocument = graphql(`
  query UserProfile($userId: ID!) {
    user(id: $userId) {
      ...ProfileFields
      ...FollowStateFields
    }
  }
`);

export const FollowDocument = graphql(`
  mutation Follow($input: FollowInput!) {
    follow(input: $input) {
      ...FollowPayloadFields
    }
  }
`);

export const UnfollowDocument = graphql(`
  mutation Unfollow($input: UnfollowInput!) {
    unfollow(input: $input) {
      ...FollowPayloadFields
    }
  }
`);

export const RemoveFollowerDocument = graphql(`
  mutation RemoveFollower($input: RemoveFollowerInput!) {
    removeFollower(input: $input) {
      ...FollowPayloadFields
    }
  }
`);

export const CancelFollowRequestDocument = graphql(`
  mutation CancelFollowRequest($input: CancelFollowRequestInput!) {
    cancelFollowRequest(input: $input) {
      ...FollowPayloadFields
    }
  }
`);

export const AcceptFollowRequestDocument = graphql(`
  mutation AcceptFollowRequest($input: AcceptFollowRequestInput!) {
    acceptFollowRequest(input: $input) {
      ...FollowPayloadFields
    }
  }
`);

export const RejectFollowRequestDocument = graphql(`
  mutation RejectFollowRequest($input: RejectFollowRequestInput!) {
    rejectFollowRequest(input: $input) {
      ...FollowPayloadFields
    }
  }
`);

/** The people who follow a user, newest follow first. `user` says why a list is empty (hidden). */
export const FollowersDocument = graphql(`
  query Followers($userId: ID!, $after: String) {
    user(id: $userId) {
      id
      viewerRelationship
      isContentHidden
    }
    followers(userId: $userId, after: $after) {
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

/** The people a user follows; same shape as `Followers`. */
export const FollowingDocument = graphql(`
  query Following($userId: ID!, $after: String) {
    user(id: $userId) {
      id
      viewerRelationship
      isContentHidden
    }
    following(userId: $userId, after: $after) {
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

/** The follow requests waiting for the viewer, newest first. */
export const IncomingFollowRequestsDocument = graphql(`
  query IncomingFollowRequests($after: String) {
    incomingFollowRequests(after: $after) {
      edges {
        cursor
        node {
          createdAt
          user {
            ...UserRowFields
            ...FollowStateFields
          }
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);

/** The badge number of the requests entry; counts exactly what the list shows. */
export const IncomingFollowRequestCountDocument = graphql(`
  query IncomingFollowRequestCount {
    incomingFollowRequestCount
  }
`);
