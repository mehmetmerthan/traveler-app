import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { Text } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { FollowRequestsScreen } from './follow-requests-screen';
import { PeopleListScreen } from './people-list-screen';
import {
  followOperationMock,
  followPayload,
  graphqlError,
  incomingRequestsMock,
  peopleMock,
  personFixture,
  requestCountMock,
} from './test-utils';
import { useIncomingRequestCount } from './use-follow-requests';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const person = (id: string, overrides: Record<string, unknown> = {}) =>
  personFixture(id, overrides);
const rows = () => screen.queryAllByTestId(/^person-user-\d+$/).map((row) => row.props.testID);
const buttonText = (id: string) => within(screen.getByTestId(`person-${id}-follow`)).getByText(/./);

describe('followers and following lists', () => {
  it('shows a skeleton, then rows with a follow button for each person but the viewer', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        peopleMock('followers', 'user-9', [
          person('user-2'),
          person('user-3', { viewerRelationship: 'FOLLOWING' }),
          person('user-4', { viewerRelationship: 'REQUESTED' }),
          person('user-5', { followsViewer: true }),
          person('user-1', { viewerRelationship: 'SELF' }),
        ]),
      ] as never,
    });
    expect(screen.getByTestId('screen-followers')).toBeTruthy();
    expect(screen.getByTestId('people-skeleton')).toBeTruthy();
    await release();
    await screen.findByTestId('person-user-2');
    expect(screen.queryByTestId('people-skeleton')).toBeNull();
    expect(buttonText('user-2')).toHaveTextContent('Follow');
    expect(buttonText('user-3')).toHaveTextContent('Following');
    expect(buttonText('user-4')).toHaveTextContent('Request sent');
    expect(buttonText('user-5')).toHaveTextContent('Follow back');
    // The viewer's own row has no follow button.
    expect(screen.queryByTestId('person-user-1-follow')).toBeNull();
    expect(screen.getByTestId('person-user-1')).toBeTruthy();
  });

  it('opens a profile: the own tab for the viewer, the user screen for anyone else', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="following" userId="user-9" />, {
      mocks: [
        peopleMock('following', 'user-9', [
          person('user-2'),
          person('user-1', { viewerRelationship: 'SELF' }),
        ]),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByTestId('person-user-2-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-2'));
    await fireEvent.press(screen.getByTestId('person-user-1-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.profile);
  });

  it('follows from a row and shows the state the server answered', async () => {
    const view = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        peopleMock('followers', 'user-9', [person('user-2')]),
        followOperationMock(
          'follow',
          'user-2',
          followPayload('user-2', { viewerRelationship: 'REQUESTED' }),
        ),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('person-user-2-follow'));
    await waitFor(() =>
      expect(screen.getByTestId('person-user-2-follow').props.accessibilityState).toMatchObject({
        busy: true,
      }),
    );
    await view.release();
    await waitFor(() => expect(buttonText('user-2')).toHaveTextContent('Request sent'));
  });

  it('pages by cursor: "Show more" appends the next page, in order, once', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        peopleMock('followers', 'user-9', [person('user-2'), person('user-3')], 'cursor-user-3'),
        peopleMock('followers', 'user-9', [person('user-4')], null, { after: 'cursor-user-3' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('person-user-2');
    await fireEvent.press(screen.getByTestId('people-more'));
    await release();
    await waitFor(() =>
      expect(rows()).toEqual(['person-user-2', 'person-user-3', 'person-user-4']),
    );
    expect(screen.queryByTestId('people-more')).toBeNull();
  });

  it('loads the next page when the list nears its end', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="following" userId="user-9" />, {
      mocks: [
        peopleMock('following', 'user-9', [person('user-2')], 'cursor-user-2'),
        peopleMock('following', 'user-9', [person('user-3')], null, { after: 'cursor-user-2' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('person-user-2');
    await act(async () => screen.getByTestId('people-list').props.onEndReached());
    await release();
    await waitFor(() => expect(rows()).toEqual(['person-user-2', 'person-user-3']));
  });

  it('keeps the loaded people and offers a retry when the next page fails', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        peopleMock('followers', 'user-9', [person('user-2')], 'cursor-user-2'),
        {
          ...peopleMock('followers', 'user-9', [], null, { after: 'cursor-user-2' }),
          result: graphqlError('INTERNAL_ERROR'),
        },
        peopleMock('followers', 'user-9', [person('user-3')], null, { after: 'cursor-user-2' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('person-user-2');
    await fireEvent.press(screen.getByTestId('people-more'));
    await release();
    const notice = await screen.findByTestId('people-more-error');
    expect(rows()).toEqual(['person-user-2']);
    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await release();
    await waitFor(() => expect(rows()).toEqual(['person-user-2', 'person-user-3']));
  });

  it('shows the private-list notice when the server says the content is hidden', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [peopleMock('followers', 'user-9', [], null, { hidden: true })] as never,
    });
    await release();
    expect(await screen.findByTestId('people-hidden')).toBeTruthy();
    expect(screen.getByText('This list is private')).toBeTruthy();
    expect(screen.queryByTestId('people-empty')).toBeNull();
  });

  it('has a designed empty state for followers', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [peopleMock('followers', 'user-9', [])] as never,
    });
    await release();
    expect(await screen.findByText('No followers yet')).toBeTruthy();
  });

  it('has a designed empty state for following', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="following" userId="user-9" />, {
      mocks: [peopleMock('following', 'user-9', [])] as never,
    });
    await release();
    expect(await screen.findByText('Not following anyone yet')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        {
          ...peopleMock('followers', 'user-9', []),
          result: graphqlError('INTERNAL_ERROR'),
        },
        peopleMock('followers', 'user-9', [person('user-2')]),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('person-user-2')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [],
      offline: true,
    });
    await release().catch(() => undefined);
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });

  it('says the profile is not available for an unknown or blocked user', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        { ...peopleMock('followers', 'user-9', []), result: graphqlError('NOT_FOUND') },
      ] as never,
    });
    await release();
    expect(await screen.findByTestId('people-gone')).toBeTruthy();
  });

  it('pulls to refresh back to the first page', async () => {
    const { release } = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [
        peopleMock('followers', 'user-9', [person('user-2')]),
        peopleMock('followers', 'user-9', [person('user-5'), person('user-2')]),
      ] as never,
    });
    await release();
    await screen.findByTestId('person-user-2');
    const refresh = screen.getByTestId('people-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await release();
    await waitFor(() => expect(rows()).toEqual(['person-user-5', 'person-user-2']));
  });
});

describe('removing a follower', () => {
  const ownFollowers = (people: ReturnType<typeof person>[]) =>
    peopleMock('followers', 'user-1', people, null, { relationship: 'SELF' });

  it('offers Remove on the viewer’s own followers list', async () => {
    const own = await renderWithApi(<PeopleListScreen kind="followers" userId="user-1" />, {
      mocks: [ownFollowers([person('user-2')])] as never,
    });
    await own.release();
    expect(await screen.findByTestId('person-user-2-remove')).toBeTruthy();
  });

  it('does not offer Remove on another user’s followers', async () => {
    const other = await renderWithApi(<PeopleListScreen kind="followers" userId="user-9" />, {
      mocks: [peopleMock('followers', 'user-9', [person('user-2')])] as never,
    });
    await other.release();
    await screen.findByTestId('person-user-2');
    expect(screen.queryByTestId('person-user-2-remove')).toBeNull();
  });

  it('does not offer Remove on the viewer’s own following list', async () => {
    const following = await renderWithApi(<PeopleListScreen kind="following" userId="user-1" />, {
      mocks: [
        peopleMock('following', 'user-1', [person('user-2')], null, { relationship: 'SELF' }),
      ] as never,
    });
    await following.release();
    await screen.findByTestId('person-user-2');
    expect(screen.queryByTestId('person-user-2-remove')).toBeNull();
  });

  it('asks first, then removes the person from the list using the server’s answer', async () => {
    const view = await renderWithApi(<PeopleListScreen kind="followers" userId="user-1" />, {
      mocks: [
        ownFollowers([person('user-2'), person('user-3')]),
        followOperationMock(
          'removeFollower',
          'user-2',
          followPayload('user-2', {}, { followersCount: 1 }),
        ),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('person-user-2-remove'));
    expect(await screen.findByText('Remove Grace Hopper user-2?')).toBeTruthy();
    expect(view.gate.held()).toBe(false);
    await fireEvent.press(screen.getByRole('button', { name: 'Remove' }));
    await view.release();
    await waitFor(() => expect(rows()).toEqual(['person-user-3']));
    expect(
      await screen.findByText('Grace Hopper user-2 was removed from your followers'),
    ).toBeTruthy();
    // The viewer's follower count came with the payload.
    const cached = view.client.cache.extract() as Record<string, { followersCount?: number }>;
    expect(cached['User:user-1']?.followersCount).toBe(1);
  });

  it('keeps the person when the removal fails and says why', async () => {
    const view = await renderWithApi(<PeopleListScreen kind="followers" userId="user-1" />, {
      mocks: [
        ownFollowers([person('user-2')]),
        followOperationMock('removeFollower', 'user-2', graphqlError('INTERNAL_ERROR')),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('person-user-2-remove'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Remove' }));
    await view.release();
    expect(
      await screen.findByText('Something went wrong on our side. Please try again in a moment.'),
    ).toBeTruthy();
    expect(rows()).toEqual(['person-user-2']);
  });
});

describe('unfollowing from the following list', () => {
  it('takes the person out of the list once the server confirms', async () => {
    const view = await renderWithApi(<PeopleListScreen kind="following" userId="user-1" />, {
      mocks: [
        peopleMock(
          'following',
          'user-1',
          [
            person('user-2', { viewerRelationship: 'FOLLOWING' }),
            person('user-3', { viewerRelationship: 'FOLLOWING' }),
          ],
          null,
          { relationship: 'SELF' },
        ),
        followOperationMock(
          'unfollow',
          'user-2',
          followPayload('user-2', { viewerRelationship: 'NONE' }, { followingCount: 1 }),
        ),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('person-user-2-follow'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Unfollow' }));
    await view.release();
    await waitFor(() => expect(rows()).toEqual(['person-user-3']));
  });
});

/** The request list with the number the profile entry shows, on one client. */
function RequestsWithBadge() {
  const { count } = useIncomingRequestCount();
  return (
    <>
      <Text testID="badge-count">{String(count)}</Text>
      <FollowRequestsScreen />
    </>
  );
}

describe('follow requests', () => {
  const asker = (id: string) => person(id, { viewerRelationship: 'NONE' });
  const requestRows = () =>
    screen.queryAllByTestId(/^request-user-\d+$/).map((row) => row.props.testID);

  it('shows a skeleton, then the requests with accept and reject', async () => {
    const { release } = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [incomingRequestsMock([asker('user-2'), asker('user-3')])] as never,
    });
    expect(screen.getByTestId('screen-followRequests')).toBeTruthy();
    expect(screen.getByTestId('requests-skeleton')).toBeTruthy();
    await release();
    await screen.findByTestId('request-user-2');
    expect(requestRows()).toEqual(['request-user-2', 'request-user-3']);
    expect(screen.getByTestId('request-user-2-actions-accept')).toBeTruthy();
    expect(screen.getByTestId('request-user-2-actions-reject')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('request-user-2-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-2'));
  });

  it('accepting removes the request, thanks the viewer and asks for the badge number again', async () => {
    const view = await renderWithApi(<RequestsWithBadge />, {
      mocks: [
        requestCountMock(2),
        incomingRequestsMock([asker('user-2'), asker('user-3')]),
        followOperationMock(
          'acceptFollowRequest',
          'user-2',
          followPayload('user-2', { followsViewer: true }, { followersCount: 13 }),
        ),
        requestCountMock(1),
      ] as never,
    });
    await view.release();
    await screen.findByTestId('request-user-2');
    await waitFor(() => expect(screen.getByTestId('badge-count')).toHaveTextContent('2'));
    await fireEvent.press(screen.getByTestId('request-user-2-actions-accept'));
    await waitFor(() =>
      expect(
        screen.getByTestId('request-user-2-actions-accept').props.accessibilityState,
      ).toMatchObject({ busy: true }),
    );
    await view.release();
    await waitFor(() => expect(requestRows()).toEqual(['request-user-3']));
    expect(await screen.findByText('Grace Hopper user-2 now follows you')).toBeTruthy();
    // The cached count is dropped, so the badge asks the server again and shows its answer.
    await view.release();
    await waitFor(() => expect(screen.getByTestId('badge-count')).toHaveTextContent('1'));
  });

  it('rejecting removes the request', async () => {
    const view = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [
        incomingRequestsMock([asker('user-2'), asker('user-3')]),
        followOperationMock('rejectFollowRequest', 'user-3', followPayload('user-3')),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('request-user-3-actions-reject'));
    await view.release();
    await waitFor(() => expect(requestRows()).toEqual(['request-user-2']));
  });

  it('keeps the request and shows the failure when accepting fails', async () => {
    const view = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [
        incomingRequestsMock([asker('user-2')]),
        followOperationMock('acceptFollowRequest', 'user-2', graphqlError('INTERNAL_ERROR')),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('request-user-2-actions-accept'));
    await view.release();
    expect(
      await screen.findByText('Something went wrong on our side. Please try again in a moment.'),
    ).toBeTruthy();
    expect(requestRows()).toEqual(['request-user-2']);
  });

  it('refreshes the list when the request was already withdrawn (NOT_FOUND)', async () => {
    const view = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [
        incomingRequestsMock([asker('user-2'), asker('user-3')]),
        followOperationMock('acceptFollowRequest', 'user-2', graphqlError('NOT_FOUND')),
        incomingRequestsMock([asker('user-3')]),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('request-user-2-actions-accept'));
    await view.release();
    await view.release();
    await waitFor(() => expect(requestRows()).toEqual(['request-user-3']));
  });

  it('pages by cursor and keeps the order', async () => {
    const { release } = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [
        incomingRequestsMock([asker('user-2'), asker('user-3')], 'cursor-user-3'),
        incomingRequestsMock([asker('user-4')], null, 'cursor-user-3'),
      ] as never,
    });
    await release();
    await screen.findByTestId('request-user-2');
    await fireEvent.press(screen.getByTestId('requests-more'));
    await release();
    await waitFor(() =>
      expect(requestRows()).toEqual(['request-user-2', 'request-user-3', 'request-user-4']),
    );
  });

  it('has a designed empty state', async () => {
    const empty = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [incomingRequestsMock([])] as never,
    });
    await empty.release();
    expect(await screen.findByText('No follow requests')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const failing = await renderWithApi(<FollowRequestsScreen />, {
      mocks: [
        { ...incomingRequestsMock([]), result: graphqlError('INTERNAL_ERROR') },
        incomingRequestsMock([asker('user-2')]),
      ] as never,
    });
    await failing.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await failing.release();
    expect(await screen.findByTestId('request-user-2')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const offline = await renderWithApi(<FollowRequestsScreen />, { mocks: [], offline: true });
    await offline.release().catch(() => undefined);
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });
});
