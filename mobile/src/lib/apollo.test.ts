import { parse } from 'graphql';

import { createApolloClient, createAppCache } from './apollo';
import { i18n, initI18n } from './i18n';

initI18n('en');

const ping = parse('query LanguageProbe { ping }');

/** The headers of the one request a client sent, with the language at the time it was sent. */
async function sentHeaders(): Promise<Headers> {
  const fetchMock = jest.fn(() =>
    Promise.resolve(
      new Response(JSON.stringify({ data: { ping: 'pong' } }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      }),
    ),
  );
  const client = createApolloClient({ uri: 'http://localhost/graphql' });
  const original = globalThis.fetch;
  globalThis.fetch = fetchMock as unknown as typeof fetch;
  try {
    await client.query({ query: ping, fetchPolicy: 'network-only' });
  } finally {
    globalThis.fetch = original;
  }
  const calls = fetchMock.mock.calls as unknown as [string, RequestInit][];
  return new Headers(calls[0][1].headers);
}

describe('Apollo client language header', () => {
  afterEach(async () => {
    await i18n.changeLanguage('en');
  });

  it('sends the current app language with each request', async () => {
    expect((await sentHeaders()).get('accept-language')).toBe('en');
    await i18n.changeLanguage('tr');
    expect((await sentHeaders()).get('accept-language')).toBe('tr');
  });
});

describe('app cache', () => {
  const placeFields = parse(`fragment F on Place { id name }`);
  const placeQuery = parse(`query P($id: ID!) { place(id: $id) { id name } }`);

  it('answers place(id) from a place that is already cached', () => {
    const cache = createAppCache();
    cache.writeFragment({
      fragment: placeFields,
      data: { __typename: 'Place', id: 'p1', name: 'Galata Tower' },
    });
    expect(cache.readQuery({ query: placeQuery, variables: { id: 'p1' } })).toEqual({
      place: { __typename: 'Place', id: 'p1', name: 'Galata Tower' },
    });
  });

  it('does not invent a place it has never seen', () => {
    expect(createAppCache().readQuery({ query: placeQuery, variables: { id: 'p2' } })).toBeNull();
  });
});

describe('app cache: check-in lists', () => {
  const checkInFields = parse(`fragment C on CheckIn { id caption }`);
  const checkInQuery = parse(`query C($id: ID!) { checkIn(id: $id) { id caption } }`);
  const journal = parse(`
    query J($userId: ID!, $after: String) {
      userCheckIns(userId: $userId, after: $after) {
        edges { cursor node { id caption } }
        pageInfo { hasNextPage endCursor }
      }
    }`);
  const node = (id: string) => ({ __typename: 'CheckIn', id, caption: id });
  const page = (ids: string[], next: string | null) => ({
    userCheckIns: {
      __typename: 'CheckInConnection',
      edges: ids.map((id) => ({ __typename: 'CheckInEdge', cursor: id, node: node(id) })),
      pageInfo: { __typename: 'PageInfo', hasNextPage: next !== null, endCursor: next },
    },
  });
  const ids = (cache: ReturnType<typeof createAppCache>, userId: string) =>
    (
      cache.readQuery({ query: journal, variables: { userId } }) as ReturnType<typeof page> | null
    )?.userCheckIns.edges.map((edge) => edge.node.id);

  it('answers checkIn(id) from a check-in that a list already loaded', () => {
    const cache = createAppCache();
    cache.writeFragment({ fragment: checkInFields, data: node('c1') });
    expect(cache.readQuery({ query: checkInQuery, variables: { id: 'c1' } })).toEqual({
      checkIn: node('c1'),
    });
    expect(cache.readQuery({ query: checkInQuery, variables: { id: 'c2' } })).toBeNull();
  });

  it('keeps one journal per user, appends pages with a cursor and replaces on a first page', () => {
    const cache = createAppCache();
    cache.writeQuery({
      query: journal,
      variables: { userId: 'u1' },
      data: page(['c3', 'c2'], 'c2'),
    });
    cache.writeQuery({ query: journal, variables: { userId: 'u2' }, data: page(['x1'], null) });
    cache.writeQuery({
      query: journal,
      variables: { userId: 'u1', after: 'c2' },
      data: page(['c1'], null),
    });
    expect(ids(cache, 'u1')).toEqual(['c3', 'c2', 'c1']);
    expect(ids(cache, 'u2')).toEqual(['x1']);

    // A refetch of the first page starts the list over.
    cache.writeQuery({ query: journal, variables: { userId: 'u1' }, data: page(['c4'], null) });
    expect(ids(cache, 'u1')).toEqual(['c4']);
  });
});

describe('app cache: home feed', () => {
  const feed = parse(`
    query F($after: String) {
      homeFeed(after: $after) {
        edges { cursor node { id caption } }
        pageInfo { hasNextPage endCursor }
      }
    }`);
  const page = (ids: string[], next: string | null) => ({
    homeFeed: {
      __typename: 'CheckInConnection',
      edges: ids.map((id) => ({
        __typename: 'CheckInEdge',
        cursor: id,
        node: { __typename: 'CheckIn', id, caption: id },
      })),
      pageInfo: { __typename: 'PageInfo', hasNextPage: next !== null, endCursor: next },
    },
  });
  type Page = ReturnType<typeof page>;
  const read = (cache: ReturnType<typeof createAppCache>) => {
    const data = cache.readQuery({ query: feed }) as Page | null;
    return {
      ids: data?.homeFeed.edges.map((edge) => edge.node.id),
      next: data?.homeFeed.pageInfo.endCursor,
    };
  };

  it('keeps one feed whatever the cursor, and appends pages in order without repeats', () => {
    const cache = createAppCache();
    cache.writeQuery({ query: feed, data: page(['c4', 'c3'], 'c3') });
    cache.writeQuery({ query: feed, variables: { after: 'c3' }, data: page(['c2', 'c1'], null) });
    expect(read(cache)).toEqual({ ids: ['c4', 'c3', 'c2', 'c1'], next: null });
    // The same page again (a retry that overlaps) adds nothing.
    cache.writeQuery({ query: feed, variables: { after: 'c3' }, data: page(['c2', 'c1'], null) });
    expect(read(cache).ids).toEqual(['c4', 'c3', 'c2', 'c1']);
  });

  it('merges a refreshed first page: new items on top, the loaded rest stays, paging state kept', () => {
    const cache = createAppCache();
    cache.writeQuery({ query: feed, data: page(['c4', 'c3'], 'c3') });
    cache.writeQuery({ query: feed, variables: { after: 'c3' }, data: page(['c2', 'c1'], null) });
    cache.writeQuery({ query: feed, data: page(['c6', 'c5', 'c4', 'c3'], 'c3') });
    expect(read(cache)).toEqual({ ids: ['c6', 'c5', 'c4', 'c3', 'c2', 'c1'], next: null });
  });

  it('drops an item that the refreshed first page no longer holds', () => {
    const cache = createAppCache();
    cache.writeQuery({ query: feed, data: page(['c3', 'c2', 'c1'], null) });
    cache.writeQuery({ query: feed, data: page(['c4', 'c2', 'c1'], null) });
    expect(read(cache).ids).toEqual(['c4', 'c2', 'c1']);
  });

  it('starts over when the refreshed first page does not reach the loaded list', () => {
    const cache = createAppCache();
    cache.writeQuery({ query: feed, data: page(['c2', 'c1'], 'c1') });
    cache.writeQuery({ query: feed, data: page(['c9', 'c8'], 'c8') });
    expect(read(cache)).toEqual({ ids: ['c9', 'c8'], next: 'c8' });
  });
});

describe('app cache: likers and comments', () => {
  const likers = parse(`
    query L($checkInId: ID!, $after: String) {
      checkInLikers(checkInId: $checkInId, after: $after) {
        edges { cursor node { id } }
        pageInfo { hasNextPage endCursor }
      }
    }`);
  const page = (ids: string[], next: string | null) => ({
    checkInLikers: {
      __typename: 'UserConnection',
      edges: ids.map((id) => ({
        __typename: 'UserEdge',
        cursor: id,
        node: { __typename: 'User', id },
      })),
      pageInfo: { __typename: 'PageInfo', hasNextPage: next !== null, endCursor: next },
    },
  });
  const idsOf = (cache: ReturnType<typeof createAppCache>, checkInId: string) =>
    (
      cache.readQuery({ query: likers, variables: { checkInId } }) as ReturnType<typeof page> | null
    )?.checkInLikers.edges.map((edge) => edge.node.id);

  it('keeps one list per check-in and appends pages with a cursor', () => {
    const cache = createAppCache();
    cache.writeQuery({ query: likers, variables: { checkInId: 'a' }, data: page(['u2'], 'u2') });
    cache.writeQuery({ query: likers, variables: { checkInId: 'b' }, data: page(['u9'], null) });
    cache.writeQuery({
      query: likers,
      variables: { checkInId: 'a', after: 'u2' },
      data: page(['u3'], null),
    });
    expect(idsOf(cache, 'a')).toEqual(['u2', 'u3']);
    expect(idsOf(cache, 'b')).toEqual(['u9']);
  });
});

describe('app cache: followers, following and follow requests', () => {
  const people = parse(`
    query P($userId: ID!, $after: String) {
      followers(userId: $userId, after: $after) {
        edges { cursor node { id } }
        pageInfo { hasNextPage endCursor }
      }
    }`);
  const requests = parse(`
    query R($after: String) {
      incomingFollowRequests(after: $after) {
        edges { cursor node { createdAt user { id } } }
        pageInfo { hasNextPage endCursor }
      }
    }`);
  const user = (id: string) => ({ __typename: 'User', id });
  const pageInfo = (next: string | null) => ({
    __typename: 'PageInfo',
    hasNextPage: next !== null,
    endCursor: next,
  });
  const followers = (ids: string[], next: string | null) => ({
    followers: {
      __typename: 'UserConnection',
      edges: ids.map((id) => ({ __typename: 'UserEdge', cursor: id, node: user(id) })),
      pageInfo: pageInfo(next),
    },
  });
  const read = (cache: ReturnType<typeof createAppCache>, userId: string) =>
    (
      cache.readQuery({ query: people, variables: { userId } }) as ReturnType<
        typeof followers
      > | null
    )?.followers.edges.map((edge) => edge.node.id);

  it('keeps one followers list per user and appends pages with a cursor', () => {
    const cache = createAppCache();
    cache.writeQuery({ query: people, variables: { userId: 'a' }, data: followers(['u2'], 'u2') });
    cache.writeQuery({ query: people, variables: { userId: 'b' }, data: followers(['u9'], null) });
    cache.writeQuery({
      query: people,
      variables: { userId: 'a', after: 'u2' },
      data: followers(['u3', 'u2'], null),
    });
    expect(read(cache, 'a')).toEqual(['u2', 'u3']);
    expect(read(cache, 'b')).toEqual(['u9']);
  });

  it('appends pages of incoming follow requests without repeating a person', () => {
    const cache = createAppCache();
    const edge = (id: string) => ({
      __typename: 'FollowRequestEdge',
      cursor: id,
      node: { __typename: 'FollowRequest', createdAt: '2026-11-28T10:00:00Z', user: user(id) },
    });
    const page = (ids: string[], next: string | null) => ({
      incomingFollowRequests: {
        __typename: 'FollowRequestConnection',
        edges: ids.map(edge),
        pageInfo: pageInfo(next),
      },
    });
    cache.writeQuery({ query: requests, variables: {}, data: page(['u2', 'u3'], 'u3') });
    cache.writeQuery({
      query: requests,
      variables: { after: 'u3' },
      data: page(['u3', 'u4'], null),
    });
    const result = cache.readQuery({ query: requests, variables: {} }) as ReturnType<typeof page>;
    expect(result.incomingFollowRequests.edges.map((e) => e.node.user.id)).toEqual([
      'u2',
      'u3',
      'u4',
    ]);
  });
});
