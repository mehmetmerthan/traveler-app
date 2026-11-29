import { graphql } from '@/graphql';

/**
 * What blocking and unblocking answer with (API_CONTRACT 11): the id, the resulting state and the
 * viewer's own counts, which can change because follows between the two were removed. The other
 * user is not part of the answer: after a block they are `NOT_FOUND` everywhere.
 */
export const BlockPayloadFieldsFragment = graphql(`
  fragment BlockPayloadFields on BlockPayload {
    userId
    isBlocked
    viewer {
      id
      followersCount
      followingCount
    }
  }
`);

export const BlockUserDocument = graphql(`
  mutation BlockUser($input: BlockUserInput!) {
    blockUser(input: $input) {
      ...BlockPayloadFields
    }
  }
`);

export const UnblockUserDocument = graphql(`
  mutation UnblockUser($input: UnblockUserInput!) {
    unblockUser(input: $input) {
      ...BlockPayloadFields
    }
  }
`);

/** The users the viewer blocked, most recently blocked first, with basic identity only. */
export const BlockedUsersDocument = graphql(`
  query BlockedUsers($after: String) {
    blockedUsers(after: $after) {
      edges {
        cursor
        node {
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
          blockedAt
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);

/** Reports a user, check-in, comment or photo (BR-20.1). Idempotent while the report is open. */
export const ReportContentDocument = graphql(`
  mutation ReportContent($input: ReportContentInput!) {
    reportContent(input: $input) {
      reportId
      status
      alreadyReported
    }
  }
`);
