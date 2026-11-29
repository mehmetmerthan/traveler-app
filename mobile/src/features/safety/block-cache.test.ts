import type { InMemoryCache } from '@apollo/client';

import { UserCheckInsDocument } from '@/features/checkin/checkin-operations';
import { checkInFixture, connectionFixture } from '@/features/checkin/test-utils';
import { HomeFeedDocument } from '@/features/feed/feed-operations';
import { NotificationsDocument } from '@/features/notifications/notification-operations';
import {
  actorFixture,
  notificationFixture,
  notificationsPage,
} from '@/features/notifications/test-utils';
import { SearchUsersDocument } from '@/features/search/search-operations';
import {
  FollowersDocument,
  IncomingFollowRequestCountDocument,
  IncomingFollowRequestsDocument,
  UserProfileDocument,
} from '@/features/social/follow-operations';
import { CheckInLikersDocument, CommentsDocument } from '@/features/social/social-operations';
import {
  commentFixture,
  commentsPage,
  incomingRequestsMock,
  otherUserFixture,
  peoplePage,
  personFixture,
} from '@/features/social/test-utils';
import { createAppCache } from '@/lib/apollo';

import { dropFromBlockedList, forgetBlockedUser } from './block-cache';
import { BlockedUsersDocument } from './safety-operations';

const blocked = 'user-9';
const other = 'user-4';
const author = (id: string) => ({
  __typename: 'User' as const,
  id,
  username: `user_${id}`,
  firstName: 'Grace',
  lastName: `Hopper ${id}`,
  avatar: null,
});

/** A cache that holds the blocked user in every kind of list the app keeps. */
function fill(cache: InMemoryCache) {
  const feed = connectionFixture(
    [
      checkInFixture('c-blocked', { author: author(blocked) }),
      checkInFixture('c-other', { author: author(other) }),
    ],
    null,
  );
  cache.writeQuery({ query: HomeFeedDocument, data: { homeFeed: feed } as never });
  cache.writeQuery({
    query: UserCheckInsDocument,
    variables: { userId: blocked },
    data: {
      userCheckIns: connectionFixture(
        [checkInFixture('c-blocked', { author: author(blocked) })],
        null,
      ),
    } as never,
  });
  cache.writeQuery({
    query: CommentsDocument,
    variables: { checkInId: 'c-other' },
    data: {
      comments: commentsPage(
        [
          commentFixture('m-blocked', { author: personFixture(blocked) }),
          commentFixture('m-other', { author: personFixture(other) }),
        ],
        null,
      ),
    } as never,
  });
  cache.writeQuery({
    query: CheckInLikersDocument,
    variables: { checkInId: 'c-other' },
    data: {
      checkInLikers: peoplePage([personFixture(blocked), personFixture(other)], null),
    } as never,
  });
  cache.writeQuery({
    query: FollowersDocument,
    variables: { userId: other },
    data: {
      user: { __typename: 'User', id: other, viewerRelationship: 'NONE', isContentHidden: false },
      followers: peoplePage([personFixture(blocked), personFixture('user-5')], null),
    } as never,
  });
  cache.writeQuery({
    query: IncomingFollowRequestsDocument,
    data: incomingRequestsMock([personFixture(blocked), personFixture('user-5')]).result
      .data as never,
  });
  cache.writeQuery({
    query: IncomingFollowRequestCountDocument,
    data: { incomingFollowRequestCount: 2 },
  });
  cache.writeQuery({
    query: SearchUsersDocument,
    variables: { text: 'gra' },
    data: {
      searchUsers: peoplePage([personFixture(blocked), personFixture(other)], null),
    } as never,
  });
  cache.writeQuery({
    query: NotificationsDocument,
    data: {
      notifications: notificationsPage(
        [
          notificationFixture('n-blocked', 'NEW_FOLLOWER', { actor: actorFixture(blocked) }),
          notificationFixture('n-other', 'NEW_FOLLOWER', { actor: actorFixture(other) }),
          notificationFixture('n-badge', 'BADGE_EARNED'),
        ],
        null,
      ),
    } as never,
  });
  cache.writeQuery({
    query: UserProfileDocument,
    variables: { userId: blocked },
    data: { user: otherUserFixture(blocked) } as never,
  });
  cache.writeQuery({
    query: UserProfileDocument,
    variables: { userId: other },
    data: { user: otherUserFixture(other) } as never,
  });
}

const ids = (list: { edges: { node: { id: string } }[] } | undefined | null) =>
  list?.edges.map((edge) => edge.node.id);

describe('forgetBlockedUser', () => {
  it('removes the user and their content from every cached list and keeps everyone else', () => {
    const cache = createAppCache();
    fill(cache);
    forgetBlockedUser(cache, blocked);

    expect(ids(cache.readQuery({ query: HomeFeedDocument })?.homeFeed)).toEqual(['c-other']);
    expect(
      ids(
        cache.readQuery({ query: CommentsDocument, variables: { checkInId: 'c-other' } })?.comments,
      ),
    ).toEqual(['m-other']);
    expect(
      ids(
        cache.readQuery({ query: CheckInLikersDocument, variables: { checkInId: 'c-other' } })
          ?.checkInLikers,
      ),
    ).toEqual([other]);
    expect(
      ids(cache.readQuery({ query: FollowersDocument, variables: { userId: other } })?.followers),
    ).toEqual(['user-5']);
    expect(
      cache
        .readQuery({ query: IncomingFollowRequestsDocument })
        ?.incomingFollowRequests.edges.map((edge) => edge.node.user.id),
    ).toEqual(['user-5']);
    expect(
      ids(cache.readQuery({ query: SearchUsersDocument, variables: { text: 'gra' } })?.searchUsers),
    ).toEqual([other]);
    expect(
      cache.readQuery({ query: NotificationsDocument })?.notifications.edges.map((e) => e.node.id),
    ).toEqual(['n-other', 'n-badge']);
  });

  it('evicts their profile and journal, keeps other profiles, and asks the counters again', () => {
    const cache = createAppCache();
    fill(cache);
    forgetBlockedUser(cache, blocked);

    expect(
      cache.readQuery({ query: UserProfileDocument, variables: { userId: blocked } }),
    ).toBeNull();
    expect(
      cache.readQuery({ query: UserCheckInsDocument, variables: { userId: blocked } }),
    ).toBeNull();
    expect(
      cache.readQuery({ query: UserProfileDocument, variables: { userId: other } })?.user.id,
    ).toBe(other);
    expect(cache.readQuery({ query: IncomingFollowRequestCountDocument })).toBeNull();
    const stored = cache.extract();
    expect(stored['User:user-9']).toBeUndefined();
    expect(stored['CheckIn:c-blocked']).toBeUndefined();
    expect(stored['Comment:m-blocked']).toBeUndefined();
    expect(stored['CheckIn:c-other']).toBeDefined();
  });
});

describe('dropFromBlockedList', () => {
  it('takes one person off the blocked list', () => {
    const cache = createAppCache();
    const node = (id: string) => ({
      __typename: 'BlockedUser' as const,
      id,
      username: id,
      firstName: 'A',
      lastName: 'B',
      avatar: null,
      blockedAt: '2026-11-29T10:00:00Z',
    });
    cache.writeQuery({
      query: BlockedUsersDocument,
      data: {
        blockedUsers: {
          __typename: 'BlockedUserConnection',
          edges: ['b1', 'b2'].map((id) => ({
            __typename: 'BlockedUserEdge',
            cursor: id,
            node: node(id),
          })),
          pageInfo: { __typename: 'PageInfo', hasNextPage: false, endCursor: null },
        },
      } as never,
    });
    dropFromBlockedList(cache, 'b1');
    expect(ids(cache.readQuery({ query: BlockedUsersDocument })?.blockedUsers)).toEqual(['b2']);
  });
});
