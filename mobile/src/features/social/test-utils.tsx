import { checkInFixture } from '@/features/checkin/test-utils';

import {
  AcceptFollowRequestDocument,
  CancelFollowRequestDocument,
  FollowDocument,
  FollowersDocument,
  FollowingDocument,
  IncomingFollowRequestCountDocument,
  IncomingFollowRequestsDocument,
  RejectFollowRequestDocument,
  RemoveFollowerDocument,
  UnfollowDocument,
  UserProfileDocument,
} from './follow-operations';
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
    viewerRelationship: 'NONE' as 'NONE' | 'SELF' | 'FOLLOWING' | 'REQUESTED',
    followsViewer: false,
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

/** The id of the signed-in viewer in the follow tests. */
export const viewerId = 'user-1';

/** Another traveler as their profile loads (`ProfileFields` and `FollowStateFields`); override any field. */
export function otherUserFixture(id = 'user-2', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'User' as const,
    id,
    username: 'grace',
    firstName: 'Grace',
    lastName: 'Hopper',
    bio: 'Compilers and coastlines.',
    avatar: null,
    cover: null,
    isPrivate: false,
    hometown: null,
    followersCount: 5,
    followingCount: 3,
    uniquePlacesCount: 4,
    checkInsCount: 6,
    earnedBadgesCount: 0,
    totalPoints: 100,
    socialLinks: [],
    viewerRelationship: 'NONE' as 'NONE' | 'SELF' | 'FOLLOWING' | 'REQUESTED',
    isContentHidden: false,
    followsViewer: false,
    hasRequestedViewer: false,
    ...overrides,
  };
}

export const userProfileMock = (
  id = 'user-2',
  overrides: Record<string, unknown> = {},
  response: Record<string, unknown> = {},
) => ({
  request: { query: UserProfileDocument, variables: { userId: id } },
  result: { data: { user: otherUserFixture(id, overrides) } },
  ...response,
});

/** What every follow operation answers with: the other user's follow state and the viewer's counts. */
export function followPayload(
  id: string,
  user: Record<string, unknown> = {},
  viewer: Record<string, unknown> = {},
) {
  return {
    __typename: 'FollowPayload' as const,
    user: {
      __typename: 'User' as const,
      id,
      viewerRelationship: 'NONE',
      followsViewer: false,
      hasRequestedViewer: false,
      isContentHidden: false,
      followersCount: 5,
      followingCount: 3,
      ...user,
    },
    viewer: {
      __typename: 'User' as const,
      id: viewerId,
      followersCount: 12,
      followingCount: 7,
      ...viewer,
    },
  };
}

const followDocuments = {
  follow: FollowDocument,
  unfollow: UnfollowDocument,
  removeFollower: RemoveFollowerDocument,
  cancelFollowRequest: CancelFollowRequestDocument,
  acceptFollowRequest: AcceptFollowRequestDocument,
  rejectFollowRequest: RejectFollowRequestDocument,
};

/** The mock of one follow operation; `payload` is `followPayload(...)` or an error result. */
export const followOperationMock = (
  operation: keyof typeof followDocuments,
  id: string,
  payload: ReturnType<typeof followPayload> | { errors: unknown[] },
) => ({
  request: { query: followDocuments[operation], variables: { input: { userId: id } } },
  result: 'errors' in payload ? payload : { data: { [operation]: payload } },
});

export function peopleMock(
  kind: 'followers' | 'following',
  ownerId: string,
  people: ReturnType<typeof personFixture>[],
  next: string | null = null,
  options: {
    hidden?: boolean;
    relationship?: 'SELF' | 'NONE' | 'FOLLOWING';
    after?: string;
    response?: Record<string, unknown>;
  } = {},
) {
  return {
    request: {
      query: kind === 'followers' ? FollowersDocument : FollowingDocument,
      variables: { userId: ownerId, ...(options.after ? { after: options.after } : {}) },
    },
    result: {
      data: {
        user: {
          __typename: 'User' as const,
          id: ownerId,
          viewerRelationship: options.relationship ?? 'NONE',
          isContentHidden: options.hidden ?? false,
        },
        [kind]: peoplePage(people, next),
      },
    },
    ...options.response,
  };
}

export const incomingRequestsMock = (
  people: ReturnType<typeof personFixture>[],
  next: string | null = null,
  after?: string,
) => ({
  request: {
    query: IncomingFollowRequestsDocument,
    variables: after ? { after } : {},
  },
  result: {
    data: {
      incomingFollowRequests: {
        __typename: 'FollowRequestConnection' as const,
        edges: people.map((user) => ({
          __typename: 'FollowRequestEdge' as const,
          cursor: `cursor-${user.id}`,
          node: {
            __typename: 'FollowRequest' as const,
            createdAt: '2026-11-28T10:00:00Z',
            user: {
              ...user,
              hasRequestedViewer: true,
              isContentHidden: false,
              followersCount: 1,
              followingCount: 1,
            },
          },
        })),
        pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
      },
    },
  },
});

export const requestCountMock = (count: number, response: Record<string, unknown> = {}) => ({
  request: { query: IncomingFollowRequestCountDocument },
  result: { data: { incomingFollowRequestCount: count } },
  ...response,
});
