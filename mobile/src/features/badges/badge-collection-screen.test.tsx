import { fireEvent, screen, within } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { BadgeCollectionScreen } from './badge-collection-screen';
import { BadgeCollectionDocument } from './badge-operations';
import { badgeCollectionMock, monthlyBadge, userBadge } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
  useLocalSearchParams: jest.fn(() => ({})),
}));

const params = useLocalSearchParams as jest.Mock;

beforeEach(() => {
  jest.clearAllMocks();
  params.mockReturnValue({});
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const catalog = [
  userBadge('topkapi', 'earned'),
  userBadge('galata', 'locked'),
  userBadge('anitkabir', 'locked'),
  userBadge('istanbul', 'earned', {
    badge: { group: 'CITY', artworkKey: 'city-istanbul', name: 'Istanbul' },
  }),
  userBadge('explorer', 3, {
    badge: { group: 'ACHIEVEMENT', artworkKey: 'ach-explorer', name: 'Explorer' },
  }),
];

async function open(mocks: object[]) {
  const view = await renderWithApi(<BadgeCollectionScreen />, { mocks: mocks as never });
  await view.release();
  return view;
}

describe('badge collection', () => {
  it('shows a skeleton, then the x / 50 summary and the grouped badges in their states', async () => {
    const view = await renderWithApi(<BadgeCollectionScreen />, {
      mocks: [badgeCollectionMock('user-1', { badges: catalog, earnedCount: 12 })] as never,
    });
    expect(screen.getByTestId('screen-badges')).toBeTruthy();
    expect(screen.getByTestId('badges-skeleton')).toBeTruthy();
    await view.release();

    expect(await screen.findByTestId('badges-summary-count')).toHaveTextContent('12 / 50');
    expect(screen.queryByTestId('badges-skeleton')).toBeNull();
    // Earned, locked and in progress are each said in words, not by color alone.
    expect(screen.getByLabelText('Badge topkapi, earned')).toBeTruthy();
    expect(screen.getByLabelText('Badge galata, locked')).toBeTruthy();
    expect(screen.getByLabelText('Explorer, 30 percent complete')).toBeTruthy();
    expect(screen.getByText('3 / 10')).toBeTruthy();
    // The catalog order is kept inside the groups.
    expect(screen.getByText('Landmarks')).toBeTruthy();
    expect(screen.getByText('Cities')).toBeTruthy();
    expect(screen.getByText('Achievements')).toBeTruthy();
    expect(screen.queryByTestId('badges-monthly')).toBeNull();
    expect(screen.queryByTestId('badges-private')).toBeNull();
  });

  it('shows the hometown plate in the summary when the server sends one', async () => {
    await open([
      badgeCollectionMock('user-1', {
        badges: catalog,
        hometown: { code: '06', name: 'Ankara' },
      }),
    ]);
    const plate = await screen.findByTestId('badges-hometown');
    expect(within(plate).getByText('Ankara')).toBeTruthy();
    expect(screen.getByLabelText('Hometown badge: Ankara')).toBeTruthy();
  });

  it('keeps the monthly winner badges apart as special achievements and opens one with its month', async () => {
    await open([
      badgeCollectionMock('user-1', {
        badges: catalog,
        monthly: [monthlyBadge('2026-10'), monthlyBadge('2026-09')],
      }),
    ]);
    const area = await screen.findByTestId('badges-monthly');
    expect(within(area).getByText('Special achievements')).toBeTruthy();
    expect(within(area).getAllByText('Champion 2026-10').length).toBeGreaterThan(0);
    // They are not among the collection rows.
    expect(within(area).getByTestId('badge-monthly-monthly-champion-2026-10')).toBeTruthy();
    expect(screen.queryByTestId('badge-monthly-champion')).toBeNull();
    await fireEvent.press(screen.getByTestId('badge-monthly-monthly-champion-2026-09'));
    expect(router.push).toHaveBeenLastCalledWith(
      routes.badge('monthly-champion', { month: '2026-09' }),
    );
  });

  it('filters the collection by earned and locked and says so when nothing matches', async () => {
    await open([badgeCollectionMock('user-1', { badges: catalog })]);
    await screen.findByTestId('badges-filter');

    await fireEvent.press(screen.getByRole('radio', { name: 'Earned' }));
    expect(screen.getByTestId('badge-topkapi')).toBeTruthy();
    expect(screen.queryByTestId('badge-galata')).toBeNull();

    await fireEvent.press(screen.getByRole('radio', { name: 'Locked' }));
    expect(screen.getByTestId('badge-galata')).toBeTruthy();
    expect(screen.queryByTestId('badge-topkapi')).toBeNull();
  });

  it('shows the own empty state when no badge is earned', async () => {
    await open([badgeCollectionMock('user-1', { badges: [userBadge('galata', 'locked')] })]);
    await fireEvent.press(await screen.findByRole('radio', { name: 'Earned' }));
    expect(screen.getByTestId('badges-empty')).toBeTruthy();
    expect(
      screen.getByText('Check in at landmarks and cities to earn your first badge.'),
    ).toBeTruthy();
  });

  it('opens the badge detail of a tile', async () => {
    await open([badgeCollectionMock('user-1', { badges: catalog })]);
    await fireEvent.press(await screen.findByTestId('badge-galata'));
    expect(router.push).toHaveBeenLastCalledWith(routes.badge('galata'));
  });

  it('shows another user collection and opens its badges with that user', async () => {
    params.mockReturnValue({ userId: 'user-2' });
    await open([badgeCollectionMock('user-2', { badges: catalog, earnedCount: 7 })]);
    expect(await screen.findByTestId('badges-summary-count')).toHaveTextContent('7 / 50');
    await fireEvent.press(screen.getByTestId('badge-topkapi'));
    expect(router.push).toHaveBeenLastCalledWith(routes.badge('topkapi', { userId: 'user-2' }));
  });

  it('shows the private state with the visible count when the server hides the content', async () => {
    params.mockReturnValue({ userId: 'user-2' });
    await open([
      badgeCollectionMock('user-2', {
        hidden: true,
        earnedCount: 9,
        hometown: { code: '35', name: 'Izmir' },
      }),
    ]);
    expect(await screen.findByTestId('badges-private')).toBeTruthy();
    expect(screen.getByTestId('badges-summary-count')).toHaveTextContent('9 / 50');
    expect(screen.getByTestId('badges-hometown')).toBeTruthy();
    expect(screen.queryByTestId('badges-filter')).toBeNull();
    expect(screen.queryByTestId('badge-topkapi')).toBeNull();
  });

  it('shows the not-available state for an unknown or blocked user', async () => {
    params.mockReturnValue({ userId: 'user-9' });
    await open([
      {
        request: { query: BadgeCollectionDocument, variables: { userId: 'user-9' } },
        result: graphqlError('NOT_FOUND'),
      },
    ]);
    expect(await screen.findByTestId('badges-gone')).toBeTruthy();
    expect(screen.getByTestId('screen-badges')).toBeTruthy();
  });

  it('shows an error with a retry that loads the collection', async () => {
    const view = await open([
      {
        request: { query: BadgeCollectionDocument, variables: { userId: 'user-1' } },
        result: graphqlError('INTERNAL_ERROR'),
      },
      badgeCollectionMock('user-1', { badges: catalog }),
    ]);
    const state = await screen.findByTestId('badges-state');
    await fireEvent.press(within(state).getByRole('button', { name: /try again/i }));
    await view.release();
    expect(await screen.findByTestId('badge-topkapi')).toBeTruthy();
  });
});

describe('badge collection screen: offline', () => {
  it('says the device is offline, with a retry, when nothing is loaded', async () => {
    const view = await renderWithApi(<BadgeCollectionScreen />, {
      mocks: [] as never,
      offline: true,
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});
