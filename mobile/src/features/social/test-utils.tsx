import { checkInFixture } from '@/features/checkin/test-utils';

import {
  CommentRulesDocument,
  CommentsDocument,
  LikeCheckInDocument,
  UnlikeCheckInDocument,
} from './social-operations';

export {
  checkInFixture,
  connectionFixture,
  graphqlError,
  userFixture,
} from '@/features/checkin/test-utils';

/** A person as lists show them (`UserRowFields`); override any field. */
export function personFixture(id = 'user-9', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'User' as const,
    id,
    username: `user_${id}`,
    firstName: 'Grace',
    lastName: `Hopper ${id}`,
    avatar: null,
    ...overrides,
  };
}

/** A page of people (likers); `next` is the cursor of the following page, or null for the last. */
export function peoplePage(people: ReturnType<typeof personFixture>[], next: string | null) {
  return {
    __typename: 'UserConnection' as const,
    edges: people.map((node) => ({
      __typename: 'UserEdge' as const,
      cursor: `cursor-${node.id}`,
      node,
    })),
    pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
  };
}

/** A comment as the list shows it (`CommentFields`); override any field. */
export function commentFixture(id = 'm1', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'Comment' as const,
    id,
    checkInId: 'c1',
    body: `Comment ${id}`,
    createdAt: '2026-11-20T10:00:00Z',
    viewerCanDelete: false,
    author: personFixture('user-9'),
    ...overrides,
  };
}

/** A page of comments, oldest first; `next` is the cursor of the following page, or null. */
export function commentsPage(nodes: ReturnType<typeof commentFixture>[], next: string | null) {
  return {
    __typename: 'CommentConnection' as const,
    edges: nodes.map((node) => ({
      __typename: 'CommentEdge' as const,
      cursor: `cursor-${node.id}`,
      node,
    })),
    pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
  };
}

export const commentsMock = (
  nodes: ReturnType<typeof commentFixture>[],
  next: string | null = null,
  variables: Record<string, unknown> = { checkInId: 'c1' },
  response: Record<string, unknown> = {},
) => ({
  request: { query: CommentsDocument, variables },
  result: { data: { comments: commentsPage(nodes, next) } },
  ...response,
});

export const commentRulesMock = (maxLength = 200) => ({
  request: { query: CommentRulesDocument },
  result: { data: { commentRules: { __typename: 'CommentRules' as const, maxLength } } },
});

/** What the conversation under a check-in asks for on opening: an empty list and the rules. */
export const quietConversationMocks = () => [commentsMock([]), commentRulesMock()];

/** The social counters a like or comment mutation answers with. */
export function socialCounters(
  id: string,
  counters: { likeCount?: number; commentCount?: number; viewerHasLiked?: boolean },
) {
  return {
    __typename: 'CheckIn' as const,
    id,
    likeCount: 0,
    commentCount: 0,
    viewerHasLiked: false,
    ...counters,
  };
}

export const likeMock = (
  counters: { likeCount: number; viewerHasLiked?: boolean },
  response: Record<string, unknown> = {},
  id = 'c1',
) => ({
  request: { query: LikeCheckInDocument, variables: { input: { checkInId: id } } },
  result: {
    data: {
      likeCheckIn: {
        __typename: 'LikePayload',
        checkIn: socialCounters(id, { viewerHasLiked: true, ...counters }),
      },
    },
  },
  ...response,
});

export const unlikeMock = (
  counters: { likeCount: number; viewerHasLiked?: boolean },
  response: Record<string, unknown> = {},
  id = 'c1',
) => ({
  request: { query: UnlikeCheckInDocument, variables: { input: { checkInId: id } } },
  result: {
    data: {
      unlikeCheckIn: {
        __typename: 'LikePayload',
        checkIn: socialCounters(id, { viewerHasLiked: false, ...counters }),
      },
    },
  },
  ...response,
});

/** A check-in with social counters, as the cards and the detail read it. */
export const socialCheckIn = (id = 'c1', overrides: Record<string, unknown> = {}) =>
  checkInFixture(id, { likeCount: 3, commentCount: 2, viewerHasLiked: false, ...overrides });
