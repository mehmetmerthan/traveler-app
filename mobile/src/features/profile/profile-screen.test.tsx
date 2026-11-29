import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { routes } from '@/lib/routes';

import { UserCheckInsDocument } from '@/features/checkin/checkin-operations';
import {
  checkInFixture,
  connectionFixture,
  graphqlError,
  photo as checkInPhoto,
} from '@/features/checkin/test-utils';

import { BadgeCollectionDocument } from '@/features/badges/badge-operations';
import { badgeCollectionMock, monthlyBadge, userBadge } from '@/features/badges/test-utils';
import { visitMapMock } from '@/features/map/test-utils';
import { UserStatisticsDocument } from '@/features/statistics/statistics-operations';
import { statisticsMock } from '@/features/statistics/test-utils';
import { requestCountMock } from '@/features/social/test-utils';

import { OwnProfileDocument } from './profile-operations';
import { ProfileScreen } from './profile-screen';
import { ownProfileData, photo, province, renderWithApi as renderApi } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
}));

beforeEach(() => {
  jest.clearAllMocks();
});

/** The Overview asks for the number of waiting follow requests: nothing waits unless a test says so. */
const renderWithApi: typeof renderApi = (ui, options) =>
  renderApi(ui, {
    ...options,
    mocks: [
      ...options.mocks,
      { ...requestCountMock(0), maxUsageCount: Number.POSITIVE_INFINITY },
      // Quiet defaults for the Overview sections a test does not care about.
      { ...badgeCollectionMock('user-1'), maxUsageCount: Number.POSITIVE_INFINITY },
      { ...statisticsMock('user-1'), maxUsageCount: Number.POSITIVE_INFINITY },
    ] as never,
  });

/** expo-image hands its source on as a list. */
function sourceOf(testID: string) {
  return [screen.getByTestId(testID).props.source].flat()[0];
}

const success = (overrides = {}) => ({
  request: { query: OwnProfileDocument },
  result: { data: ownProfileData(overrides) },
});

describe('own profile', () => {
  it('shows the skeleton while loading, then the header with every PRF-1 field', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success({
          hometown: province('06', 'Ankara'),
          avatar: photo('a1'),
          cover: photo('c1'),
          socialLinks: [
            { __typename: 'SocialLink', platform: 'INSTAGRAM', url: 'https://instagram.com/ada' },
          ],
        }),
      ],
    });
    expect(screen.getByTestId('profile-skeleton')).toBeTruthy();
    expect(screen.queryByTestId('profile-name')).toBeNull();

    await release();

    expect(await screen.findByTestId('profile-name')).toHaveTextContent('Ada Lovelace');
    expect(screen.queryByTestId('profile-skeleton')).toBeNull();
    expect(screen.getByTestId('profile-username')).toHaveTextContent('@ada');
    expect(screen.getByTestId('profile-bio')).toHaveTextContent('Collecting cities.');
    expect(screen.getByTestId('profile-hometown')).toHaveTextContent(/Hometown: Ankara/);
    expect(screen.getByLabelText('Followers: 12')).toBeTruthy();
    expect(screen.getByLabelText('Following: 7')).toBeTruthy();
    expect(screen.getByLabelText('Places visited: 41')).toBeTruthy();
    expect(screen.getByLabelText('Points: 1,280')).toBeTruthy();
    expect(screen.getByTestId('profile-link-INSTAGRAM')).toBeTruthy();
    // The photo URLs are used exactly as the server returned them.
    expect(sourceOf('profile-avatar-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/a1' }),
    );
    expect(sourceOf('profile-cover-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/c1' }),
    );
  });

  it('sends the access token with requests to the API only', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success({
          avatar: { ...photo('a1'), url: '/api/media/files/key-1' },
          cover: photo('c1'),
        }),
      ],
    });
    await release();
    await waitFor(() =>
      expect(sourceOf('profile-avatar-image')).toEqual({
        uri: 'https://api.example.com/api/media/files/key-1',
        headers: { Authorization: 'Bearer token-1' },
      }),
    );
    // Another host never receives the token.
    expect(sourceOf('profile-cover-image')).toEqual({
      uri: 'https://media.example.com/files/c1',
    });
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        { request: { query: OwnProfileDocument }, error: new TypeError('Network request failed') },
        success(),
      ],
    });
    await release();

    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await release();

    expect(await screen.findByTestId('profile-name')).toBeTruthy();
    expect(screen.queryByText('You are offline')).toBeNull();
  });

  it('shows the offline state when the device is offline and nothing is loaded', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        { request: { query: OwnProfileDocument }, error: new TypeError('Network request failed') },
      ],
      offline: true,
    });
    await release();
    expect(
      await screen.findByText('Connect to the internet to load this, then try again.'),
    ).toBeTruthy();
  });

  it('opens Edit profile and Settings', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await release();
    await fireEvent.press(await screen.findByTestId('profile-edit'));
    expect(router.push).toHaveBeenCalledWith(routes.editProfile);
    await fireEvent.press(screen.getByTestId('profile-settings'));
    expect(router.push).toHaveBeenCalledWith(routes.settings);
  });

  it('keeps the Challenges entry reachable while the profile is loading', async () => {
    await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await fireEvent.press(screen.getByTestId('challenges-entry'));
    expect(router.push).toHaveBeenCalledWith(routes.challenges);
  });
});

describe('own profile tabs', () => {
  it('shows designed empty states for an own profile without badges, visits or achievements', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success(),
        visitMapMock('user-1'),
        badgeCollectionMock('user-1', { badges: [userBadge('galata', 'locked')] }),
        statisticsMock('user-1', { totalCheckIns: 0 }),
      ],
    });
    await release();
    await screen.findByTestId('profile-name');
    await release();
    await screen.findByTestId('profile-map-empty');

    expect(await screen.findByTestId('profile-badges-empty')).toBeTruthy();
    expect(screen.getByTestId('profile-map-empty')).toBeTruthy();
    expect(screen.getByTestId('profile-achievements-empty')).toBeTruthy();
    expect(screen.getByTestId('profile-progress-text')).toHaveTextContent('0 of 50 badges earned');
    expect(await screen.findByLabelText('Check-ins: 0')).toBeTruthy();
  });

  it('composes the overview from badges, progress, hometown, statistics and special achievements', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success({ hometown: province('06', 'Ankara') }),
        visitMapMock('user-1'),
        badgeCollectionMock('user-1', {
          badges: [
            userBadge('topkapi', 'earned'),
            userBadge('galata', 'locked'),
            userBadge('istanbul', 'earned', { badge: { group: 'CITY', name: 'Istanbul' } }),
          ],
          earnedCount: 12,
          monthly: [monthlyBadge('2026-10')],
          hometown: { code: '06', name: 'Ankara' },
        }),
        statisticsMock('user-1'),
      ],
    });
    await release();
    await screen.findByTestId('profile-name');
    await release();

    // Hometown plate in the header and in its section, next to the text.
    expect(screen.getByTestId('profile-hometown-badge')).toBeTruthy();
    expect(screen.getByTestId('profile-hometown')).toBeTruthy();
    expect(screen.getByTestId('profile-hometown-art')).toBeTruthy();
    // Earned badges only, as tiles that open the badge.
    const preview = await screen.findByTestId('profile-badges-preview');
    expect(within(preview).getByTestId('profile-badge-topkapi')).toBeTruthy();
    expect(within(preview).queryByTestId('profile-badge-galata')).toBeNull();
    await fireEvent.press(within(preview).getByTestId('profile-badge-topkapi'));
    expect(router.push).toHaveBeenLastCalledWith(routes.badge('topkapi'));
    // Progress, statistics and the monthly winner badges as special achievements.
    expect(screen.getByTestId('profile-progress-text')).toHaveTextContent('12 of 50 badges earned');
    expect(await screen.findByLabelText('Places: 41')).toBeTruthy();
    const achievements = screen.getByTestId('profile-achievements-list');
    await fireEvent.press(
      within(achievements).getByTestId('profile-monthly-monthly-champion-2026-10'),
    );
    expect(router.push).toHaveBeenLastCalledWith(
      routes.badge('monthly-champion', { month: '2026-10' }),
    );
    expect(screen.queryByTestId('profile-achievements-empty')).toBeNull();
  });

  it('shows retryable errors in the badge and statistics sections while the header stays', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success(),
        visitMapMock('user-1'),
        {
          request: { query: BadgeCollectionDocument, variables: { userId: 'user-1' } },
          result: graphqlError('INTERNAL_ERROR'),
        },
        {
          request: { query: UserStatisticsDocument, variables: { userId: 'user-1' } },
          result: graphqlError('INTERNAL_ERROR'),
        },
      ],
    });
    await release();
    await screen.findByTestId('profile-name');
    await release();
    expect(await screen.findByTestId('profile-badges-error')).toBeTruthy();
    expect(await screen.findByTestId('profile-stats-error')).toBeTruthy();
    expect(screen.getByTestId('profile-entry-badges-action')).toBeTruthy();
    expect(screen.queryByTestId('profile-achievements')).toBeNull();
  });

  it('opens badges, the visit map and statistics from their sections', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await release();
    await screen.findByTestId('profile-name');

    await fireEvent.press(screen.getByTestId('profile-entry-badges-action'));
    expect(router.push).toHaveBeenCalledWith(routes.badges);
    await fireEvent.press(screen.getByTestId('profile-entry-map-action'));
    expect(router.push).toHaveBeenCalledWith(routes.visitMap('user-1'));
    await fireEvent.press(screen.getByTestId('profile-entry-stats-action'));
    expect(router.push).toHaveBeenCalledWith(routes.statistics('user-1'));
    await fireEvent.press(screen.getByTestId('profile-entry-followers'));
    expect(router.push).toHaveBeenCalledWith(routes.followers('user-1'));
  });
});

const journalMock = (
  nodes: ReturnType<typeof checkInFixture>[],
  next: string | null,
  variables: Record<string, unknown> = {},
) => ({
  request: { query: UserCheckInsDocument, variables: { userId: 'user-1', ...variables } },
  result: { data: { userCheckIns: connectionFixture(nodes, next) } },
});

async function openJournal(mocks: object[], profile = {}) {
  const view = await renderWithApi(<ProfileScreen />, {
    mocks: [success(profile), ...mocks] as never,
  });
  await view.release();
  await screen.findByTestId('profile-name');
  await fireEvent.press(screen.getByRole('tab', { name: 'Check-ins' }));
  return view;
}

describe('own profile: the check-ins journal (PRF-4)', () => {
  it('shows a skeleton, then the check-ins newest first', async () => {
    const { release } = await openJournal([
      journalMock([checkInFixture('c2', { caption: 'Newer' }), checkInFixture('c1')], null),
    ]);
    expect(screen.getByTestId('journal-skeleton')).toBeTruthy();
    expect(screen.queryByTestId('profile-overview')).toBeNull();

    await release();

    const cards = await screen.findAllByTestId(/^journal-check-in-c\d$/);
    expect(cards.map((card) => card.props.testID)).toEqual([
      'journal-check-in-c2',
      'journal-check-in-c1',
    ]);
    expect(screen.queryByTestId('journal-skeleton')).toBeNull();
    expect(screen.queryByTestId('journal-more')).toBeNull();
  });

  it('shows a designed empty state with a way forward when there are no check-ins', async () => {
    const { release } = await openJournal([journalMock([], null)], { checkInsCount: 0 });
    await release();

    expect(await screen.findByText('No check-ins yet')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Discover places' }));
    expect(router.push).toHaveBeenCalledWith(routes.explore);
  });

  it('loads the next page on demand and appends it, one request at a time', async () => {
    const { release } = await openJournal([
      journalMock([checkInFixture('c3'), checkInFixture('c2')], 'cursor-c2'),
      journalMock([checkInFixture('c1')], null, { after: 'cursor-c2' }),
    ]);
    await release();
    await screen.findByTestId('journal-check-in-c3');
    expect(screen.queryByTestId('journal-check-in-c1')).toBeNull();

    await fireEvent.press(screen.getByTestId('journal-more'));
    expect(await screen.findByTestId('journal-more-loading')).toBeTruthy();
    // Pressing again while the page is on its way does nothing (the button is gone).
    expect(screen.queryByTestId('journal-more')).toBeNull();
    await release();

    expect(await screen.findByTestId('journal-check-in-c1')).toBeTruthy();
    expect(screen.getByTestId('journal-check-in-c3')).toBeTruthy();
    expect(screen.queryByTestId('journal-more')).toBeNull();
  });

  it('keeps the loaded check-ins and offers a retry when a later page fails', async () => {
    const { release } = await openJournal([
      journalMock([checkInFixture('c2')], 'cursor-c2'),
      {
        request: {
          query: UserCheckInsDocument,
          variables: { userId: 'user-1', after: 'cursor-c2' },
        },
        result: graphqlError('INTERNAL_ERROR'),
      },
      journalMock([checkInFixture('c1')], null, { after: 'cursor-c2' }),
    ]);
    await release();
    await screen.findByTestId('journal-check-in-c2');

    await fireEvent.press(screen.getByTestId('journal-more'));
    await release();
    const notice = await screen.findByTestId('journal-more-error');
    expect(screen.getByTestId('journal-check-in-c2')).toBeTruthy();

    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('journal-check-in-c1')).toBeTruthy();
    expect(screen.queryByTestId('journal-more-error')).toBeNull();
  });

  it('shows an error with a retry when the first page fails', async () => {
    const { release } = await openJournal([
      {
        request: { query: UserCheckInsDocument, variables: { userId: 'user-1' } },
        result: graphqlError('INTERNAL_ERROR'),
      },
      journalMock([checkInFixture('c1')], null),
    ]);
    await release();
    const notice = await screen.findByTestId('journal-error');

    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('journal-check-in-c1')).toBeTruthy();
    expect(screen.queryByTestId('journal-error')).toBeNull();
  });

  it('opens a check-in, its place and its photos from the journal', async () => {
    const { release } = await openJournal([
      journalMock(
        [checkInFixture('c1', { photos: [checkInPhoto('p1'), checkInPhoto('p2')] })],
        null,
      ),
    ]);
    await release();
    await screen.findByTestId('journal-check-in-c1');

    await fireEvent.press(screen.getByTestId('journal-check-in-c1-open'));
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('c1'));
    await fireEvent.press(screen.getByTestId('journal-check-in-c1-place'));
    expect(router.push).toHaveBeenCalledWith(routes.place('place-1'));
    await fireEvent(screen.getByTestId('journal-check-in-c1-photos'), 'layout', {
      nativeEvent: { layout: { x: 0, y: 0, width: 300, height: 225 } },
    });
    await fireEvent.press(screen.getByTestId('journal-check-in-c1-photos-photo-1'));
    expect(router.push).toHaveBeenCalledWith(routes.checkInPhotos('c1', 1));
  });

  it('does not ask for the journal while the Overview tab is open', async () => {
    const { release, gate } = await renderWithApi(<ProfileScreen />, {
      mocks: [success(), visitMapMock('user-1')] as never,
    });
    await release();
    await screen.findByTestId('profile-name');
    // The Overview's map preview is the only other request.
    await release();
    await screen.findByTestId('profile-map-empty');
    expect(gate.held()).toBe(false);
    expect(screen.queryByTestId('journal-skeleton')).toBeNull();
  });
});

describe('own profile: follow entries', () => {
  async function openOverview(count: number) {
    const view = await renderWithApi(<ProfileScreen />, {
      mocks: [success(), requestCountMock(count), visitMapMock('user-1')] as never,
    });
    await view.release();
    await screen.findByTestId('profile-name');
    await view.release();
    return view;
  }

  it('shows how many follow requests wait on the requests entry', async () => {
    await openOverview(3);
    const badge = await screen.findByTestId('profile-requests-badge');
    expect(badge).toHaveTextContent('3');
    expect(
      within(screen.getByTestId('profile-entry-requests')).getByText('3 waiting'),
    ).toBeTruthy();
    await fireEvent.press(screen.getByTestId('profile-entry-requests'));
    expect(router.push).toHaveBeenLastCalledWith(routes.followRequests);
  });

  it('shows no badge when nothing waits', async () => {
    await openOverview(0);
    await screen.findByTestId('profile-entry-requests');
    expect(screen.queryByTestId('profile-requests-badge')).toBeNull();
  });

  it('opens the followers and following lists from the counts of the header', async () => {
    await openOverview(0);
    await fireEvent.press(screen.getByLabelText('Followers: 12'));
    expect(router.push).toHaveBeenLastCalledWith(routes.followers('user-1'));
    await fireEvent.press(screen.getByLabelText('Following: 7'));
    expect(router.push).toHaveBeenLastCalledWith(routes.following('user-1'));
  });
});
