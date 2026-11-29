import AsyncStorage from '@react-native-async-storage/async-storage';
import { fireEvent, screen, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { OwnProfileDocument } from '@/features/profile/profile-operations';
import { ownProfileData, renderWithApi } from '@/features/profile/test-utils';
import { i18n } from '@/lib/i18n';
import { routes } from '@/lib/routes';

import { LeaderboardScreen } from './leaderboard-screen';
import { LeaderboardDocument } from './leaderboard-operations';
import { leaderboardViewKey } from './leaderboard-view';
import {
  entryFixture,
  leaderboardMock,
  viewerFixture,
  views,
  winnerBadge,
  type EntryFixture,
} from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  useFocusEffect: jest.fn(),
}));

beforeEach(async () => {
  jest.clearAllMocks();
  await i18n.changeLanguage('en');
  await AsyncStorage.clear();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
});

async function open(mocks: object[], options: { offline?: boolean } = {}) {
  return renderWithApi(<LeaderboardScreen />, { mocks: mocks as never, ...options });
}

/** Ranks 1..n, each user `u<rank>`. */
const ranked = (count: number, from = 1): EntryFixture[] =>
  Array.from({ length: count }, (_, index) => entryFixture(from + index, `u${from + index}`));

const storedView = async () =>
  JSON.parse((await AsyncStorage.getItem(leaderboardViewKey('user-1'))) ?? 'null');

describe('the four views', () => {
  it('starts on everyone and this month, then asks for each combination the viewer picks', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, [entryFixture(1, 'gm')], {
        viewer: viewerFixture(1, 500),
      }),
      leaderboardMock(views.friendsMonth, [entryFixture(1, 'fm')], {
        viewer: viewerFixture(2, 40),
      }),
      leaderboardMock(views.friendsAll, [entryFixture(1, 'fa')], { viewer: viewerFixture(2, 40) }),
      leaderboardMock(views.globalAll, [entryFixture(1, 'ga')], { viewer: viewerFixture(2, 40) }),
    ]);
    expect(screen.getByTestId('screen-leaderboard')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-skeleton')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('@user_gm')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-caption')).toHaveTextContent(
      'Points earned in Nov 2026',
    );

    await fireEvent.press(screen.getByRole('radio', { name: 'Friends' }));
    await view.release();
    expect(await screen.findByText('@user_fm')).toBeTruthy();
    expect(await storedView()).toEqual(views.friendsMonth);

    await fireEvent.press(screen.getByRole('radio', { name: 'All time' }));
    await view.release();
    expect(await screen.findByText('@user_fa')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-caption')).toHaveTextContent(
      'Points earned since the start',
    );
    expect(await storedView()).toEqual(views.friendsAll);

    await fireEvent.press(screen.getByRole('radio', { name: 'Everyone' }));
    await view.release();
    expect(await screen.findByText('@user_ga')).toBeTruthy();
    expect(await storedView()).toEqual(views.globalAll);
  });

  it('opens on the view chosen last time on this device', async () => {
    await AsyncStorage.setItem(leaderboardViewKey('user-1'), JSON.stringify(views.friendsAll));
    const view = await open([leaderboardMock(views.friendsAll, [entryFixture(1, 'fa')])]);
    await view.release();
    expect(await screen.findByText('@user_fa')).toBeTruthy();
    expect(screen.getByRole('radio', { name: 'Friends', checked: true })).toBeTruthy();
    expect(screen.getByRole('radio', { name: 'All time', checked: true })).toBeTruthy();
  });

  it('falls back to the default view when the stored choice is damaged', async () => {
    await AsyncStorage.setItem(leaderboardViewKey('user-1'), '{"audience":"MOON"}');
    const view = await open([leaderboardMock(views.globalMonth, [entryFixture(1, 'gm')])]);
    await view.release();
    expect(await screen.findByText('@user_gm')).toBeTruthy();
  });
});

describe('podium and rows', () => {
  it('shows the top three on the podium and the rest as rows, with the ranks the server sent', async () => {
    const view = await open([
      leaderboardMock(
        views.globalMonth,
        [...ranked(5)].map((entry) => (entry.rank === 4 ? { ...entry, points: 640 } : entry)),
      ),
    ]);
    await view.release();
    await screen.findByTestId('leaderboard-podium');
    for (const rank of [1, 2, 3])
      expect(screen.getByTestId(`leaderboard-podium-${rank}`)).toBeTruthy();
    expect(screen.queryByTestId('leaderboard-row-1')).toBeNull();
    const row4 = screen.getByTestId('leaderboard-row-4');
    expect(within(row4).getByLabelText('Rank 4')).toBeTruthy();
    expect(within(row4).getByText('Firstu4 Lastu4')).toBeTruthy();
    expect(within(row4).getByText('@user_u4')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-row-4-points')).toHaveTextContent('640');
    expect(screen.getByTestId('leaderboard-row-5')).toBeTruthy();
    // The podium medals carry the visible rank for people who cannot tell gold from silver.
    expect(
      within(screen.getByTestId('leaderboard-podium-1')).getByLabelText('Rank 1'),
    ).toBeTruthy();
    expect(
      within(screen.getByTestId('leaderboard-podium-3')).getByLabelText('Rank 3'),
    ).toBeTruthy();
  });

  it('never computes a rank: a page that starts at rank 7 has no podium and shows 7, 8 and 9', async () => {
    const view = await open([leaderboardMock(views.globalMonth, ranked(3, 7))]);
    await view.release();
    await screen.findByTestId('leaderboard-row-7');
    expect(screen.queryByTestId('leaderboard-podium')).toBeNull();
    expect(screen.getByTestId('leaderboard-row-8')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-row-9')).toBeTruthy();
  });

  it('draws the special achievement badge of a row and opens its detail for that month', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, [
        ...ranked(3),
        entryFixture(4, 'u4', { specialBadge: winnerBadge('monthly-2-2026-10', '2026-10') }),
        entryFixture(5, 'u5'),
      ]),
    ]);
    await view.release();
    const badge = await screen.findByTestId('leaderboard-row-4-badge');
    expect(badge).toHaveProp(
      'accessibilityLabel',
      'October Champion, monthly winner badge Oct 2026. Opens the badge.',
    );
    expect(screen.queryByTestId('leaderboard-row-5-badge')).toBeNull();
    await fireEvent.press(badge);
    expect(router.push).toHaveBeenCalledWith(
      routes.badge('monthly-2-2026-10', { userId: 'u4', month: '2026-10' }),
    );
  });

  it('draws the special badge on the podium too', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, [
        entryFixture(1, 'u1', { specialBadge: winnerBadge() }),
        entryFixture(2, 'u2'),
        entryFixture(3, 'u3'),
      ]),
    ]);
    await view.release();
    expect(await screen.findByTestId('leaderboard-podium-1-badge')).toBeTruthy();
    expect(screen.queryByTestId('leaderboard-podium-2-badge')).toBeNull();
  });

  it('opens a profile from a row and from the podium', async () => {
    const view = await open([leaderboardMock(views.globalMonth, ranked(4))]);
    await view.release();
    await fireEvent.press(await screen.findByTestId('leaderboard-row-4-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('u4'));
    await fireEvent.press(screen.getByTestId('leaderboard-podium-2-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('u2'));
  });

  it('opens the own profile tab for the own row', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, [
        ...ranked(3),
        entryFixture(4, 'user-1', { user: { viewerRelationship: 'SELF' } }),
      ]),
    ]);
    await view.release();
    await fireEvent.press(await screen.findByTestId('leaderboard-row-4-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.profile);
  });

  it('shows a private account with the identity the server sent, nothing more', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, [
        ...ranked(3),
        entryFixture(4, 'priv', { user: { isPrivate: true } }),
      ]),
    ]);
    await view.release();
    const row = await screen.findByTestId('leaderboard-row-4');
    expect(within(row).getByText('@user_priv')).toBeTruthy();
    expect(within(row).getByText('First' + 'priv Last' + 'priv')).toBeTruthy();
  });
});

describe("the viewer's own row", () => {
  it('is shown in place, with no pinned row, when it is on the loaded page', async () => {
    const view = await open([
      leaderboardMock(
        views.globalMonth,
        [...ranked(3), entryFixture(4, 'user-1', { user: { viewerRelationship: 'SELF' } })],
        { viewer: viewerFixture(4, 960) },
      ),
    ]);
    await view.release();
    await screen.findByTestId('leaderboard-row-4');
    expect(screen.queryByTestId('leaderboard-viewer')).toBeNull();
  });

  it('is pinned under the list with the server rank and points when it is not on the loaded page', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, ranked(4), {
        next: 'cursor-4',
        viewer: viewerFixture(57, 1234, winnerBadge()),
      }),
    ]);
    await view.release();
    const pinned = await screen.findByTestId('leaderboard-viewer');
    expect(within(pinned).getByLabelText('Rank 57')).toBeTruthy();
    expect(within(pinned).getByText('You')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-viewer-points')).toHaveTextContent('1,234');
    expect(screen.getByTestId('leaderboard-viewer-badge')).toBeTruthy();
    expect(pinned).toHaveProp('accessibilityLabel', 'Your rank is 57 with 1,234 points');
  });

  it('says "not ranked yet" and how to get ranked when the viewer has no points', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, ranked(4), { viewer: viewerFixture(null) }),
    ]);
    await view.release();
    const pinned = await screen.findByTestId('leaderboard-viewer');
    expect(within(pinned).getByText('Not ranked yet')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-viewer-hint')).toHaveTextContent(
      'Earn your first points this month to join the ranking.',
    );
    expect(screen.queryByTestId('leaderboard-viewer-points')).toBeNull();
  });

  it('words the unranked hint for the all-time view', async () => {
    await AsyncStorage.setItem(leaderboardViewKey('user-1'), JSON.stringify(views.globalAll));
    const view = await open([
      leaderboardMock(views.globalAll, ranked(4), { viewer: viewerFixture(null) }),
    ]);
    await view.release();
    expect(await screen.findByTestId('leaderboard-viewer-hint')).toHaveTextContent(
      'Check in somewhere to earn your first points and join the ranking.',
    );
  });
});

describe('pagination', () => {
  it('loads the next page on "Show more", appends it, and ends when there is no more', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, ranked(4), { next: 'cursor-4' }),
      leaderboardMock(views.globalMonth, ranked(2, 5), {
        after: 'cursor-4',
        viewer: viewerFixture(9, 10),
      }),
    ]);
    await view.release();
    await screen.findByTestId('leaderboard-row-4');
    expect(screen.queryByTestId('leaderboard-row-5')).toBeNull();

    await fireEvent.press(screen.getByTestId('leaderboard-more'));
    await view.release();
    expect(await screen.findByTestId('leaderboard-row-6')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-row-4')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-row-5')).toBeTruthy();
    expect(screen.queryByTestId('leaderboard-more')).toBeNull();
    // The viewer entry comes with every page; the newest answer is the one shown.
    expect(screen.getByTestId('leaderboard-viewer')).toBeTruthy();
  });

  it('keeps the loaded rows and offers a retry when the next page fails', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, ranked(4), { next: 'cursor-4' }),
      {
        request: {
          query: LeaderboardDocument,
          variables: { ...views.globalMonth, after: 'cursor-4' },
        },
        result: graphqlError('INTERNAL_ERROR'),
      },
    ]);
    await view.release();
    await screen.findByTestId('leaderboard-row-4');
    await fireEvent.press(screen.getByTestId('leaderboard-more'));
    await view.release();
    expect(await screen.findByTestId('leaderboard-more-error')).toBeTruthy();
    expect(screen.getByTestId('leaderboard-row-4')).toBeTruthy();
  });
});

describe('empty states', () => {
  it('invites the viewer who follows nobody to find people on the Friends board', async () => {
    await AsyncStorage.setItem(leaderboardViewKey('user-1'), JSON.stringify(views.friendsMonth));
    const view = await open([
      leaderboardMock(views.friendsMonth, [], { viewer: viewerFixture(null) }),
      {
        request: { query: OwnProfileDocument },
        result: { data: ownProfileData({ followingCount: 0 }) },
      },
    ]);
    await view.release();
    await screen.findByTestId('leaderboard-empty-friends-quiet');
    // The follow count is read from the own profile only once the board is known to be empty.
    await view.release();
    expect(await screen.findByTestId('leaderboard-empty-no-friends')).toBeTruthy();
    expect(screen.getByText('Follow people to compare')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Find people' }));
    expect(router.push).toHaveBeenCalledWith(routes.search());
    // The viewer's own "not ranked yet" line stays under it.
    expect(screen.getByTestId('leaderboard-viewer')).toBeTruthy();
  });

  it('says friends have no points yet when the viewer follows people', async () => {
    await AsyncStorage.setItem(leaderboardViewKey('user-1'), JSON.stringify(views.friendsMonth));
    const view = await open([
      leaderboardMock(views.friendsMonth, [], { viewer: viewerFixture(null) }),
      {
        request: { query: OwnProfileDocument },
        result: { data: ownProfileData({ followingCount: 7 }) },
      },
    ]);
    await view.release();
    await screen.findByTestId('leaderboard-empty-friends-quiet');
    await view.release();
    expect(screen.queryByTestId('leaderboard-empty-no-friends')).toBeNull();
    expect(
      screen.getByText(
        'Nobody you follow has earned points this month. A check-in puts you on the board.',
      ),
    ).toBeTruthy();
  });

  it('shows the fresh-month state when nobody has points this month, with a way to check in', async () => {
    const view = await open([
      leaderboardMock(views.globalMonth, [], { viewer: viewerFixture(null) }),
    ]);
    await view.release();
    expect(await screen.findByTestId('leaderboard-empty-month')).toBeTruthy();
    expect(screen.queryByTestId('leaderboard-podium')).toBeNull();
    expect(screen.getByTestId('leaderboard-viewer-hint')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Check in' }));
    expect(router.push).toHaveBeenCalledWith(routes.newCheckIn);
  });

  it('shows a generic empty state for an empty all-time board', async () => {
    await AsyncStorage.setItem(leaderboardViewKey('user-1'), JSON.stringify(views.globalAll));
    const view = await open([
      leaderboardMock(views.globalAll, [], { viewer: viewerFixture(null) }),
    ]);
    await view.release();
    expect(await screen.findByTestId('leaderboard-empty')).toBeTruthy();
    expect(screen.getByText('Nobody is ranked yet')).toBeTruthy();
  });
});

describe('failure states', () => {
  it('shows an error with a retry that loads the board', async () => {
    const view = await open([
      {
        request: { query: LeaderboardDocument, variables: views.globalMonth },
        result: graphqlError('INTERNAL_ERROR'),
      },
      leaderboardMock(views.globalMonth, [entryFixture(1, 'back')]),
    ]);
    await view.release();
    expect(await screen.findByTestId('leaderboard-error')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: i18n.t('ui.retry') }));
    await view.release();
    expect(await screen.findByText('@user_back')).toBeTruthy();
    expect(screen.queryByTestId('leaderboard-error')).toBeNull();
  });

  it('shows the offline presentation when the device has no connection', async () => {
    const view = await open(
      [
        {
          request: { query: LeaderboardDocument, variables: views.globalMonth },
          error: new Error('Failed to fetch'),
        },
      ],
      { offline: true },
    );
    await view.release();
    expect(await screen.findByTestId('leaderboard-error')).toBeTruthy();
    expect(screen.getByText(i18n.t('ui.offline.title'))).toBeTruthy();
  });
});
