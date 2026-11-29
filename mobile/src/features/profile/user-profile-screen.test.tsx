import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { UserCheckInsDocument } from '@/features/checkin/checkin-operations';
import { checkInFixture, connectionFixture, graphqlError } from '@/features/checkin/test-utils';
import { badgeCollectionMock, monthlyBadge, userBadge } from '@/features/badges/test-utils';
import { visitMapMock } from '@/features/map/test-utils';
import { statisticsMock } from '@/features/statistics/test-utils';
import { followOperationMock, followPayload, userProfileMock } from '@/features/social/test-utils';
import { routes } from '@/lib/routes';

import { province, renderWithApi } from './test-utils';
import { UserProfileScreen } from './user-profile-screen';

const mockRedirect = jest.fn();
jest.mock('expo-router', () => ({
  router: {
    push: jest.fn(),
    back: jest.fn(),
    replace: jest.fn(),
    canGoBack: jest.fn(() => true),
  },
  Redirect: ({ href }: { href: unknown }) => {
    mockRedirect(href);
    return null;
  },
  // The header's right side is rendered in place so the more menu can be pressed.
  Stack: {
    Screen: ({ options }: { options?: { headerRight?: () => React.ReactNode } }) =>
      options?.headerRight ? options.headerRight() : null,
  },
  useFocusEffect: jest.fn(),
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

/** Opens another traveler's profile with the overview's map answered (an empty map). */
async function open(mocks: object[], { id = 'user-2', map = true } = {}) {
  const view = await renderWithApi(<UserProfileScreen userId={id} />, {
    mocks: [
      ...mocks,
      visitMapMock(id),
      // Quiet defaults for the Overview sections a test does not care about.
      { ...badgeCollectionMock(id), maxUsageCount: Number.POSITIVE_INFINITY },
      { ...statisticsMock(id), maxUsageCount: Number.POSITIVE_INFINITY },
    ] as never,
  });
  await view.release();
  await screen.findByTestId('profile-name');
  // The overview then asks for the map of the person.
  if (map) await view.release();
  return view;
}

const followButton = () => screen.getByTestId('user-follow');
const label = (testID: string) => within(screen.getByTestId(testID)).getAllByText(/./)[0];

describe('other user profile: header and states', () => {
  it('shows a skeleton, then the header of the shared profile without edit controls', async () => {
    const { release } = await renderWithApi(<UserProfileScreen userId="user-2" />, {
      mocks: [userProfileMock('user-2'), visitMapMock('user-2')] as never,
    });
    expect(screen.getByTestId('screen-user')).toBeTruthy();
    expect(screen.getByTestId('profile-skeleton')).toBeTruthy();
    await release();
    expect(await screen.findByTestId('profile-name')).toHaveTextContent('Grace Hopper');
    expect(screen.queryByTestId('profile-skeleton')).toBeNull();
    expect(screen.getByTestId('profile-username')).toHaveTextContent('@grace');
    expect(screen.getByTestId('profile-bio')).toHaveTextContent('Compilers and coastlines.');
    expect(screen.getByLabelText('Followers: 5')).toBeTruthy();
    expect(screen.getByLabelText('Following: 3')).toBeTruthy();
    expect(screen.queryByTestId('profile-edit')).toBeNull();
    expect(screen.queryByTestId('profile-entry-requests')).toBeNull();
  });

  it('shows the overview with the map and without owner-only sections', async () => {
    await open([
      userProfileMock('user-2', { earnedBadgesCount: 2 }),
      badgeCollectionMock('user-2', { badges: [userBadge('galata', 'locked')] }),
      statisticsMock('user-2'),
    ]);
    expect(screen.getByTestId('profile-overview')).toBeTruthy();
    expect(await screen.findByTestId('profile-map-empty')).toBeTruthy();
    expect(await screen.findByTestId('profile-badges-empty')).toHaveTextContent('No badges yet.');
    // No hometown set and no monthly badge: those sections are left out; owner-only parts too.
    expect(screen.queryByTestId('profile-entry-hometown')).toBeNull();
    expect(screen.queryByTestId('profile-achievements')).toBeNull();
    expect(screen.queryByTestId('profile-entry-requests')).toBeNull();
    // The map opens the visit map of this user.
    await fireEvent.press(screen.getByTestId('profile-entry-map-action'));
    expect(router.push).toHaveBeenCalledWith(routes.visitMap('user-2'));
  });

  it('shows the badges, progress, statistics and achievements of a public profile and opens them', async () => {
    await open([
      userProfileMock('user-2', { hometown: province('35', 'Izmir') }),
      badgeCollectionMock('user-2', {
        badges: [userBadge('topkapi', 'earned'), userBadge('galata', 'locked')],
        earnedCount: 7,
        monthly: [monthlyBadge('2026-10')],
      }),
      statisticsMock('user-2'),
    ]);
    const preview = await screen.findByTestId('profile-badges-preview');
    expect(screen.getByTestId('profile-progress-text')).toHaveTextContent('7 of 50 badges earned');
    expect(await screen.findByLabelText('Check-ins: 58')).toBeTruthy();
    expect(screen.getByTestId('profile-hometown-badge')).toBeTruthy();
    expect(screen.getByTestId('profile-entry-hometown')).toBeTruthy();
    expect(screen.getByTestId('profile-achievements-list')).toBeTruthy();
    // No owner-only edit action on the hometown.
    expect(screen.queryByTestId('profile-entry-hometown-action')).toBeNull();

    await fireEvent.press(within(preview).getByTestId('profile-badge-topkapi'));
    expect(router.push).toHaveBeenLastCalledWith(routes.badge('topkapi', { userId: 'user-2' }));
    await fireEvent.press(screen.getByTestId('profile-monthly-monthly-champion-2026-10'));
    expect(router.push).toHaveBeenLastCalledWith(
      routes.badge('monthly-champion', { userId: 'user-2', month: '2026-10' }),
    );
    await fireEvent.press(screen.getByTestId('profile-entry-badges-action'));
    expect(router.push).toHaveBeenLastCalledWith(routes.userBadges('user-2'));
    await fireEvent.press(screen.getByTestId('profile-entry-stats-action'));
    expect(router.push).toHaveBeenLastCalledWith(routes.statistics('user-2'));
  });

  it('shows quiet private lines when the server hides the badges and the statistics', async () => {
    await open([
      userProfileMock('user-2'),
      badgeCollectionMock('user-2', { hidden: true, earnedCount: 5 }),
      statisticsMock('user-2', null),
    ]);
    expect(await screen.findByTestId('profile-badges-private')).toBeTruthy();
    expect(await screen.findByTestId('profile-stats-private')).toBeTruthy();
    expect(screen.queryByTestId('profile-badges-preview')).toBeNull();
    expect(screen.queryByTestId('profile-progress-text')).not.toBeNull();
    expect(screen.queryByTestId('profile-achievements')).toBeNull();
  });

  it('opens the followers and following lists from the counts', async () => {
    await open([userProfileMock('user-2')]);
    await fireEvent.press(screen.getByLabelText('Followers: 5'));
    expect(router.push).toHaveBeenLastCalledWith(routes.followers('user-2'));
    await fireEvent.press(screen.getByLabelText('Following: 3'));
    expect(router.push).toHaveBeenLastCalledWith(routes.following('user-2'));
  });

  it('shows the person’s check-ins on the Check-ins tab', async () => {
    const view = await open([
      userProfileMock('user-2'),
      {
        request: { query: UserCheckInsDocument, variables: { userId: 'user-2' } },
        result: {
          data: {
            userCheckIns: connectionFixture(
              [
                checkInFixture('c7', {
                  viewerCanEdit: false,
                  viewerCanDelete: false,
                  author: otherAuthor,
                }),
              ],
              null,
            ),
          },
        },
      },
    ]);
    await fireEvent.press(screen.getByRole('tab', { name: 'Check-ins' }));
    await view.release();
    expect(await screen.findByTestId('journal-check-in-c7')).toBeTruthy();
  });

  it('opens the report and block routes from the more menu', async () => {
    await open([userProfileMock('user-2')]);
    await fireEvent.press(screen.getByTestId('user-more'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Report' }));
    expect(router.push).toHaveBeenLastCalledWith(routes.report('USER', 'user-2'));
    await fireEvent.press(screen.getByTestId('user-more'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Block' }));
    expect(router.push).toHaveBeenLastCalledWith(routes.block('user-2'));
  });

  it('sends the viewer’s own id to the own profile tab without asking the server', async () => {
    await renderWithApi(<UserProfileScreen userId="user-1" />, { mocks: [] });
    expect(mockRedirect).toHaveBeenCalledWith(routes.profile);
    expect(screen.queryByTestId('profile-skeleton')).toBeNull();
  });

  it('also redirects when the server says the profile is the viewer’s own', async () => {
    const { release } = await renderWithApi(<UserProfileScreen userId="user-9" />, {
      mocks: [userProfileMock('user-9', { viewerRelationship: 'SELF' })] as never,
    });
    await release();
    await waitFor(() => expect(mockRedirect).toHaveBeenCalledWith(routes.profile));
  });

  it('shows a designed "not available" state for an unknown, blocked or suspended user', async () => {
    const { release } = await renderWithApi(<UserProfileScreen userId="user-2" />, {
      mocks: [
        {
          request: userProfileMock('user-2').request,
          result: graphqlError('NOT_FOUND'),
        },
      ] as never,
    });
    await release();
    expect(await screen.findByTestId('user-gone')).toBeTruthy();
    expect(screen.getByTestId('screen-user')).toBeTruthy();
    expect(screen.getByText('This profile is not available')).toBeTruthy();
    expect(screen.queryByTestId('user-more')).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Go back' }));
    expect(router.back).toHaveBeenCalled();
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<UserProfileScreen userId="user-2" />, {
      mocks: [
        { request: userProfileMock('user-2').request, result: graphqlError('INTERNAL_ERROR') },
        userProfileMock('user-2'),
        visitMapMock('user-2'),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('profile-name')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const { release } = await renderWithApi(<UserProfileScreen userId="user-2" />, {
      mocks: [],
      offline: true,
    });
    await release().catch(() => undefined);
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });
});

const otherAuthor = {
  __typename: 'User' as const,
  id: 'user-2',
  username: 'grace',
  firstName: 'Grace',
  lastName: 'Hopper',
  avatar: null,
};

describe('follow button states', () => {
  it('NONE offers Follow; pressing shows a pending state, then the server’s new state and counts', async () => {
    const view = await open([
      userProfileMock('user-2'),
      followOperationMock(
        'follow',
        'user-2',
        followPayload(
          'user-2',
          { viewerRelationship: 'FOLLOWING', followersCount: 6 },
          { followingCount: 8 },
        ),
      ),
    ]);
    expect(label('user-follow')).toHaveTextContent('Follow');
    expect(screen.queryByTestId('user-follows-you')).toBeNull();
    await fireEvent.press(followButton());
    // The request is held: the button is busy and a second press does nothing.
    await waitFor(() =>
      expect(followButton().props.accessibilityState).toMatchObject({ busy: true }),
    );
    await view.release();
    await waitFor(() => expect(label('user-follow')).toHaveTextContent('Following'));
    expect(screen.getByLabelText('Followers: 6')).toBeTruthy();
  });

  it('NONE with followsViewer offers Follow back and the Follows you tag', async () => {
    await open([userProfileMock('user-2', { followsViewer: true })]);
    expect(label('user-follow')).toHaveTextContent('Follow back');
    expect(screen.getByTestId('user-follows-you')).toBeTruthy();
  });

  it('FOLLOWING shows Following and unfollows after a confirmation', async () => {
    const view = await open([
      userProfileMock('user-2', { viewerRelationship: 'FOLLOWING' }),
      followOperationMock(
        'unfollow',
        'user-2',
        followPayload('user-2', { viewerRelationship: 'NONE', followersCount: 4 }),
      ),
    ]);
    expect(label('user-follow')).toHaveTextContent('Following');
    await fireEvent.press(followButton());
    expect(await screen.findByText('Unfollow Grace Hopper?')).toBeTruthy();
    // Nothing is sent until the confirmation.
    expect(view.gate.held()).toBe(false);
    await fireEvent.press(screen.getByRole('button', { name: 'Unfollow' }));
    await view.release();
    await waitFor(() => expect(label('user-follow')).toHaveTextContent('Follow'));
    expect(screen.getByLabelText('Followers: 4')).toBeTruthy();
  });

  it('keeping the follow closes the confirmation and sends nothing', async () => {
    const view = await open([userProfileMock('user-2', { viewerRelationship: 'FOLLOWING' })]);
    await fireEvent.press(followButton());
    await fireEvent.press(await screen.findByRole('button', { name: 'Not now' }));
    expect(screen.queryByText('Unfollow Grace Hopper?')).toBeNull();
    expect(view.gate.held()).toBe(false);
    expect(label('user-follow')).toHaveTextContent('Following');
  });

  it('REQUESTED shows Request sent and cancels the request after a confirmation', async () => {
    const view = await open(
      [
        userProfileMock('user-2', { viewerRelationship: 'REQUESTED', isContentHidden: true }),
        followOperationMock(
          'cancelFollowRequest',
          'user-2',
          followPayload('user-2', { viewerRelationship: 'NONE', isContentHidden: true }),
        ),
      ],
      { map: false },
    );
    expect(label('user-follow')).toHaveTextContent('Request sent');
    await fireEvent.press(followButton());
    expect(await screen.findByText('Cancel your request?')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Cancel request' }));
    await view.release();
    await waitFor(() => expect(label('user-follow')).toHaveTextContent('Follow'));
  });

  it('a follow to a private account becomes Request sent from the server’s answer', async () => {
    const view = await open(
      [
        userProfileMock('user-2', { isPrivate: true, isContentHidden: true }),
        followOperationMock(
          'follow',
          'user-2',
          followPayload('user-2', { viewerRelationship: 'REQUESTED', isContentHidden: true }),
        ),
      ],
      { map: false },
    );
    await fireEvent.press(followButton());
    await view.release();
    await waitFor(() => expect(label('user-follow')).toHaveTextContent('Request sent'));
    expect(screen.getByTestId('user-private')).toBeTruthy();
  });

  it('reports a failed follow with a message and keeps the button usable', async () => {
    const view = await open([
      userProfileMock('user-2'),
      followOperationMock('follow', 'user-2', graphqlError('INTERNAL_ERROR')),
      followOperationMock(
        'follow',
        'user-2',
        followPayload('user-2', { viewerRelationship: 'FOLLOWING' }),
      ),
    ]);
    await fireEvent.press(followButton());
    await view.release();
    expect(
      await screen.findByText('Something went wrong on our side. Please try again in a moment.'),
    ).toBeTruthy();
    expect(label('user-follow')).toHaveTextContent('Follow');
    await fireEvent.press(followButton());
    await view.release();
    await waitFor(() => expect(label('user-follow')).toHaveTextContent('Following'));
  });
});

describe('incoming request on the profile', () => {
  const requested = { hasRequestedViewer: true, isContentHidden: false };

  it('offers accept and reject, and accepting updates the relationship from the payload', async () => {
    const view = await open([
      userProfileMock('user-2', requested),
      followOperationMock(
        'acceptFollowRequest',
        'user-2',
        followPayload(
          'user-2',
          { followsViewer: true, hasRequestedViewer: false },
          { followersCount: 13 },
        ),
      ),
    ]);
    expect(screen.getByText('Grace Hopper wants to follow you')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('user-request-accept'));
    await view.release();
    await waitFor(() => expect(screen.queryByTestId('user-incoming-request')).toBeNull());
    expect(label('user-follow')).toHaveTextContent('Follow back');
    expect(screen.getByTestId('user-follows-you')).toBeTruthy();
  });

  it('rejecting removes the request box', async () => {
    const view = await open([
      userProfileMock('user-2', requested),
      followOperationMock(
        'rejectFollowRequest',
        'user-2',
        followPayload('user-2', { hasRequestedViewer: false }),
      ),
    ]);
    await fireEvent.press(screen.getByTestId('user-request-reject'));
    await view.release();
    await waitFor(() => expect(screen.queryByTestId('user-incoming-request')).toBeNull());
    expect(label('user-follow')).toHaveTextContent('Follow');
  });
});

describe('private account', () => {
  const hidden = { isPrivate: true, isContentHidden: true, bio: 'Hello' };

  it('shows the basic profile and the notice instead of content', async () => {
    await open([userProfileMock('user-2', hidden)], { map: false });
    expect(screen.getByTestId('profile-name')).toHaveTextContent('Grace Hopper');
    expect(screen.getByTestId('profile-bio')).toHaveTextContent('Hello');
    expect(screen.getByLabelText('Followers: 5')).toBeTruthy();
    expect(screen.getByTestId('user-private')).toBeTruthy();
    expect(screen.getByText('This account is private')).toBeTruthy();
    expect(
      screen.getByText('Follow Grace Hopper to see their check-ins, map and badges.'),
    ).toBeTruthy();
    expect(screen.queryByRole('tab', { name: 'Check-ins' })).toBeNull();
    expect(screen.queryByTestId('profile-overview')).toBeNull();
    // The counts are not links while the lists are hidden.
    expect(screen.getByLabelText('Followers: 5').props.accessibilityRole).not.toBe('button');
  });

  it('says the request is waiting when one was sent', async () => {
    await open([userProfileMock('user-2', { ...hidden, viewerRelationship: 'REQUESTED' })], {
      map: false,
    });
    expect(screen.getByText('Your request is waiting for Grace Hopper to answer.')).toBeTruthy();
  });

  it('shows the content once the server’s answer says it is no longer hidden', async () => {
    const view = await open(
      [
        userProfileMock('user-2', hidden),
        followOperationMock(
          'follow',
          'user-2',
          followPayload('user-2', { viewerRelationship: 'FOLLOWING', isContentHidden: false }),
        ),
        visitMapMock('user-2'),
      ],
      { map: false },
    );
    await fireEvent.press(followButton());
    await view.release();
    expect(await screen.findByTestId('profile-overview')).toBeTruthy();
    expect(screen.queryByTestId('user-private')).toBeNull();
  });
});

describe('profile data is never inferred', () => {
  it('a public account with hidden content still shows the notice (the flag decides, not isPrivate)', async () => {
    await open([userProfileMock('user-2', { isPrivate: false, isContentHidden: true })], {
      map: false,
    });
    expect(screen.getByTestId('user-private')).toBeTruthy();
  });

  it('a private account whose content is visible shows content (the flag decides)', async () => {
    await open([
      userProfileMock('user-2', {
        isPrivate: true,
        isContentHidden: false,
        viewerRelationship: 'NONE',
      }),
    ]);
    expect(screen.getByTestId('profile-overview')).toBeTruthy();
    expect(screen.queryByTestId('user-private')).toBeNull();
  });
});
