import { graphql } from '@/graphql';

/** The counters a like or a comment changes; every answer of a social mutation carries them. */
export const CheckInSocialFieldsFragment = graphql(`
  fragment CheckInSocialFields on CheckIn {
    id
    likeCount
    commentCount
    viewerHasLiked
  }
`);

/**
 * Likes a check-in (BR-14.1). Idempotent: a second like changes nothing and returns the same
 * state, so a retry after a lost answer is safe.
 */
export const LikeCheckInDocument = graphql(`
  mutation LikeCheckIn($input: LikeCheckInInput!) {
    likeCheckIn(input: $input) {
      checkIn {
        ...CheckInSocialFields
      }
    }
  }
`);

/** Removes the viewer's like. Idempotent, like `likeCheckIn`. */
export const UnlikeCheckInDocument = graphql(`
  mutation UnlikeCheckIn($input: UnlikeCheckInInput!) {
    unlikeCheckIn(input: $input) {
      checkIn {
        ...CheckInSocialFields
      }
    }
  }
`);

/**
 * A person in a list (likers, comments, followers, following). `viewerRelationship` and `followsViewer`
 * are what the row's follow button needs; the server decides them (API_CONTRACT 7).
 */
export const UserRowFieldsFragment = graphql(`
  fragment UserRowFields on User {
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
    viewerRelationship
    followsViewer
  }
`);

/** The users who liked a check-in, most recent like first, one cursor page at a time. */
export const CheckInLikersDocument = graphql(`
  query CheckInLikers($checkInId: ID!, $after: String) {
    checkInLikers(checkInId: $checkInId, after: $after) {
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

/** One comment as the list shows it. `viewerCanDelete` comes from the server. */
export const CommentFieldsFragment = graphql(`
  fragment CommentFields on Comment {
    id
    checkInId
    body
    createdAt
    viewerCanDelete
    author {
      ...UserRowFields
    }
  }
`);

/** The comments of a check-in, oldest first, one cursor page at a time. */
export const CommentsDocument = graphql(`
  query Comments($checkInId: ID!, $after: String) {
    comments(checkInId: $checkInId, after: $after) {
      edges {
        cursor
        node {
          ...CommentFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);

/** The longest comment, from server configuration (BR-2). The app has no copy of it. */
export const CommentRulesDocument = graphql(`
  query CommentRules {
    commentRules {
      maxLength
    }
  }
`);

/** Writes a comment; the answer carries the new comment and the check-in's new counters. */
export const AddCommentDocument = graphql(`
  mutation AddComment($input: AddCommentInput!) {
    addComment(input: $input) {
      comment {
        ...CommentFields
      }
      checkIn {
        ...CheckInSocialFields
      }
    }
  }
`);

/** Deletes a comment (author or check-in owner); the answer carries the new counters. */
export const DeleteCommentDocument = graphql(`
  mutation DeleteComment($input: DeleteCommentInput!) {
    deleteComment(input: $input) {
      success
      checkIn {
        ...CheckInSocialFields
      }
    }
  }
`);
