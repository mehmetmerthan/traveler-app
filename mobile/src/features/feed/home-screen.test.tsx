import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router, useFocusEffect } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { OwnProfileDocument } from '@/features/profile/profile-operations';
import { ownProfileData, renderWithApi } from '@/features/profile/test-utils';
import { likeMock, socialCheckIn } from '@/features/social/test-utils';
import { connectionFixture, graphqlError } from '@/features/checkin/test-utils';
import { routes } from '@/lib/routes';

import { HomeFeedDocument } from './feed-operations';
import { HomeScreen } from './home-screen';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const other = {
  __typename: 'User' as const,
  id: 'user-9',
  username: 'grace',
  firstName: 'Grace',
  lastName: 'Hopper',
  avatar: null,
};

/** A feed check-in; by default another traveler's, which the viewer can neither edit nor delete. */
const item = (id: string, overrides: Record<string, unknown> = {}) =>
  socialCheckIn(id, { author: other, viewerCanEdit: false, viewerCanDelete: false, ...overrides });

const feedMock = (
  ids: string[],
  next: string | null,
  variables: Record<string, unknown> = {},
  response: Record<string, unknown> = {},
) => ({
  request: { query: HomeFeedDocument, variables },
  result: { data: { homeFeed: connectionFixture(ids.map((id) => item(id)) as never, next) } },
  ...response,
});

const profileMock = (followingCount: number) => ({
  request: { query: OwnProfileDocument },
  result: { data: ownProfileData({ followingCount }) },
  maxUsageCount: Number.POSITIVE_INFINITY,
});

const cards = () =>
  screen.queryAllByTestId(/^feed-check-in-c\d+$/).map((card) => card.props.testID);

async function open(mocks: object[], following = 5) {
  const view = await renderWithApi(<HomeScreen />, {
    mocks: [profileMock(following), ...mocks] as never,
  });
  return view;
}

describe('home feed: content', () => {
  it('shows a skeleton, then the cards of the feed with the header and the Challenges entry', async () => {
    const { release } = await open([feedMock(['c2', 'c1'], null)]);
    expect(screen.getByTestId('screen-home')).toBeTruthy();
    expect(screen.getByTestId('feed-skeleton')).toBeTruthy();
    expect(screen.getByTestId('challenges-entry')).toBeTruthy();
    expect(screen.getByTestId('notification-bell')).toBeTruthy();

    await release();
    await screen.findByTestId('feed-check-in-c2');
    expect(cards()).toEqual(['feed-check-in-c2', 'feed-check-in-c1']);
    expect(screen.queryByTestId('feed-skeleton')).toBeNull();
    expect(screen.getByTestId('feed-check-in-c2-author')).toHaveTextContent('Grace Hopper');
    expect(screen.getByTestId('feed-check-in-c2-caption')).toHaveTextContent('Caption of c2');
  });

  it('shows the server counters and the like control in the footer of each card', async () => {
    const { release } = await open([feedMock(['c1'], null)]);
    await release();
    await screen.findByTestId('feed-check-in-c1');
    expect(screen.getByTestId('feed-check-in-c1-like-count')).toHaveTextContent('3');
    expect(screen.getByTestId('feed-check-in-c1-comment-count')).toHaveTextContent('2');
    expect(screen.getByTestId('feed-check-in-c1-like').props.accessibilityLabel).toBe('Like');
  });

  it('opens the author, the place and the check-in from the card', async () => {
    const { release } = await open([feedMock(['c1'], null)]);
    await release();
    await fireEvent.press(await screen.findByTestId('feed-check-in-c1-author-link'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-9'));
    await fireEvent.press(screen.getByTestId('feed-check-in-c1-place'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('place-1'));
    await fireEvent.press(screen.getByTestId('feed-check-in-c1-caption-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.checkIn('c1'));
    await fireEvent.press(screen.getByTestId('feed-check-in-c1-comments'));
    expect(router.push).toHaveBeenLastCalledWith(routes.checkIn('c1'));
  });

  it('opens the own profile tab for the viewer’s own check-in', async () => {
    const own = { ...other, id: 'user-1' };
    const view = await open([
      {
        request: { query: HomeFeedDocument, variables: {} },
        result: {
          data: { homeFeed: connectionFixture([item('c1', { author: own })] as never, null) },
        },
      },
    ]);
    await view.release();
    await fireEvent.press(await screen.findByTestId('feed-check-in-c1-author-link'));
    expect(router.push).toHaveBeenLastCalledWith(routes.profile);
  });

  it('likes from the card at once, and the server settles it', async () => {
    const view = await open([feedMock(['c1'], null), likeMock({ likeCount: 4 })]);
    await view.release();
    await screen.findByTestId('feed-check-in-c1');
    await fireEvent.press(screen.getByTestId('feed-check-in-c1-like'));
    await waitFor(() =>
      expect(screen.getByTestId('feed-check-in-c1-like-count')).toHaveTextContent('4'),
    );
    expect(screen.getByTestId('feed-check-in-c1-like').props.accessibilityLabel).toBe('Unlike');
    await view.release();
    await waitFor(() =>
      expect(screen.getByTestId('feed-check-in-c1-like').props.accessibilityLabel).toBe('Unlike'),
    );
  });
});

describe('home feed: empty, error and offline', () => {
  it('invites a viewer who follows nobody to find people, with a way to places as well', async () => {
    const { release } = await open([feedMock([], null)], 0);
    await release();
    expect(await screen.findByTestId('feed-discover')).toBeTruthy();
    expect(screen.getByText('Find people to follow')).toBeTruthy();

    await fireEvent.press(screen.getByRole('button', { name: 'Find people' }));
    expect(router.push).toHaveBeenLastCalledWith(routes.search());
    await fireEvent.press(screen.getByTestId('feed-discover-places'));
    expect(router.push).toHaveBeenLastCalledWith(routes.explore);
  });

  it('shows compact guidance above the cards for a viewer who follows nobody but has check-ins (FEED-8)', async () => {
    const { release } = await open([feedMock(['c1'], null)], 0);
    await release();
    expect(await screen.findByTestId('feed-discover-card')).toBeTruthy();
    expect(screen.getByText('Find people to follow')).toBeTruthy();
    // The empty state is not drawn next to cards, and the card sits above the first one.
    expect(screen.queryByTestId('feed-discover')).toBeNull();
    expect(cards()).toEqual(['feed-check-in-c1']);
    await fireEvent.press(screen.getByTestId('feed-discover-card-action'));
    expect(router.push).toHaveBeenLastCalledWith(routes.search());
  });

  it('shows no guidance card to a viewer who follows somebody', async () => {
    const { release } = await open([feedMock(['c1'], null)], 3);
    await release();
    await screen.findByTestId('feed-check-in-c1');
    expect(screen.queryByTestId('feed-discover-card')).toBeNull();
  });

  it('tells a viewer whose followees have not checked in that the feed is quiet', async () => {
    const { release } = await open([feedMock([], null)], 4);
    await release();
    expect(await screen.findByTestId('feed-quiet')).toBeTruthy();
    expect(screen.queryByTestId('feed-discover')).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Check in' }));
    expect(router.push).toHaveBeenLastCalledWith(routes.newCheckIn);
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await open([
      feedMock([], null, {}, { result: graphqlError('INTERNAL_ERROR') }),
      feedMock(['c1'], null),
    ]);
    await release();
    expect(await screen.findByTestId('feed-error')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('feed-check-in-c1')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const down = new TypeError('Network request failed');
    const { release } = await renderWithApi(<HomeScreen />, {
      mocks: [
        { request: { query: HomeFeedDocument, variables: {} }, error: down },
        { request: { query: OwnProfileDocument }, error: down },
      ] as never,
      offline: true,
    });
    await release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByTestId('feed-error')).toBeTruthy();
  });
});

describe('home feed: pagination and refresh', () => {
  it('loads the next page when the list nears its end and appends it in order', async () => {
    const { release } = await open([
      feedMock(['c3', 'c2'], 'cursor-c2'),
      feedMock(['c1'], null, { after: 'cursor-c2' }),
    ]);
    await release();
    await screen.findByTestId('feed-check-in-c3');
    await act(async () => screen.getByTestId('feed-list').props.onEndReached());
    await release();
    await waitFor(() =>
      expect(cards()).toEqual(['feed-check-in-c3', 'feed-check-in-c2', 'feed-check-in-c1']),
    );
    expect(screen.queryByTestId('feed-more')).toBeNull();
  });

  it('offers "Show more" and a retry when a later page fails, keeping what is loaded', async () => {
    const view = await open([
      feedMock(['c2'], 'cursor-c2'),
      feedMock([], null, { after: 'cursor-c2' }, { result: graphqlError('INTERNAL_ERROR') }),
      feedMock(['c1'], null, { after: 'cursor-c2' }),
    ]);
    await view.release();
    await screen.findByTestId('feed-check-in-c2');
    await fireEvent.press(screen.getByTestId('feed-more'));
    await view.release();
    const notice = await screen.findByTestId('feed-more-error');
    expect(cards()).toEqual(['feed-check-in-c2']);

    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await view.release();
    await waitFor(() => expect(cards()).toEqual(['feed-check-in-c2', 'feed-check-in-c1']));
  });

  it('refreshes by pull: new check-ins join at the top, older loaded pages stay, nothing repeats', async () => {
    const view = await open([
      feedMock(['c4', 'c3'], 'cursor-c3'),
      feedMock(['c2', 'c1'], null, { after: 'cursor-c3' }),
      // Two check-ins arrived since; the first page now ends at c3 again.
      feedMock(['c6', 'c5', 'c4', 'c3'], 'cursor-c3'),
    ]);
    await view.release();
    await screen.findByTestId('feed-check-in-c4');
    await act(async () => screen.getByTestId('feed-list').props.onEndReached());
    await view.release();
    await waitFor(() => expect(cards()).toHaveLength(4));

    const refresh = screen.getByTestId('feed-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await view.release();
    await waitFor(() => expect(cards()).toHaveLength(6));
    expect(cards()).toEqual(
      ['c6', 'c5', 'c4', 'c3', 'c2', 'c1'].map((id) => `feed-check-in-${id}`),
    );
    // The list kept its place in the paging: the last page is still the last page.
    expect(screen.queryByTestId('feed-more')).toBeNull();
  });

  it('drops a check-in the refreshed first page no longer holds', async () => {
    const view = await open([
      feedMock(['c3', 'c2', 'c1'], null),
      feedMock(['c4', 'c2', 'c1'], null),
    ]);
    await view.release();
    await screen.findByTestId('feed-check-in-c3');
    const refresh = screen.getByTestId('feed-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await view.release();
    await waitFor(() =>
      expect(cards()).toEqual(['feed-check-in-c4', 'feed-check-in-c2', 'feed-check-in-c1']),
    );
  });

  it('starts over from the first page when more check-ins arrived than one page holds', async () => {
    const view = await open([
      feedMock(['c2', 'c1'], 'cursor-c1'),
      feedMock(['c9', 'c8'], 'cursor-c8'),
    ]);
    await view.release();
    await screen.findByTestId('feed-check-in-c2');
    const refresh = screen.getByTestId('feed-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await view.release();
    await waitFor(() => expect(cards()).toEqual(['feed-check-in-c9', 'feed-check-in-c8']));
  });

  it('refreshes when the tab is seen again, and not on the first focus', async () => {
    const view = await open([feedMock(['c1'], null), feedMock(['c2', 'c1'], null)]);
    await view.release();
    await screen.findByTestId('feed-check-in-c1');

    const mocked = jest.mocked(useFocusEffect);
    const effect = mocked.mock.calls[mocked.mock.calls.length - 1][0];
    const blur = effect() as () => void; // first focus: nothing to refresh
    expect(cards()).toEqual(['feed-check-in-c1']);
    blur();
    await act(async () => {
      effect();
    });
    await view.release();
    await waitFor(() => expect(cards()).toEqual(['feed-check-in-c2', 'feed-check-in-c1']));
  });
});
