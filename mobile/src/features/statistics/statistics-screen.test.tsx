import { fireEvent, screen, within } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { StatisticsScreen } from './statistics-screen';
import { UserStatisticsDocument } from './statistics-operations';
import { statisticsMock } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
  useLocalSearchParams: jest.fn(() => ({})),
}));

const params = useLocalSearchParams as jest.Mock;

beforeEach(() => {
  jest.clearAllMocks();
  params.mockReturnValue({ userId: 'user-1' });
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

async function open(mocks: object[]) {
  const view = await renderWithApi(<StatisticsScreen />, { mocks: mocks as never });
  await view.release();
  return view;
}

describe('statistics screen', () => {
  it('shows a skeleton, then every figure of the statistics with localized numbers', async () => {
    const view = await renderWithApi(<StatisticsScreen />, {
      mocks: [statisticsMock('user-1')] as never,
    });
    expect(screen.getByTestId('screen-statistics')).toBeTruthy();
    expect(screen.getByTestId('statistics-skeleton')).toBeTruthy();
    await view.release();

    expect(await screen.findByLabelText('Check-ins: 58')).toBeTruthy();
    expect(screen.getByLabelText('Places: 41')).toBeTruthy();
    expect(screen.getByLabelText('Cities: 9')).toBeTruthy();
    expect(screen.getByLabelText('Countries: 3')).toBeTruthy();
    expect(screen.getByLabelText('Badges earned: 12')).toBeTruthy();
    expect(screen.getByLabelText('Challenges completed: 4')).toBeTruthy();
    expect(screen.getByLabelText('Total points: 12,800')).toBeTruthy();
    expect(screen.getByLabelText('This month: 640')).toBeTruthy();
    expect(within(screen.getByTestId('statistics-streak')).getByText('6 days')).toBeTruthy();
    expect(
      within(screen.getByTestId('statistics-top-place')).getByText('Galata Tower, 5 visits'),
    ).toBeTruthy();
    expect(
      within(screen.getByTestId('statistics-top-city')).getByText('Istanbul, 21 visits'),
    ).toBeTruthy();
    expect(screen.getByLabelText('Museum: 12 places')).toBeTruthy();
    expect(screen.getByLabelText('Cafe: 6 places')).toBeTruthy();
    expect(screen.getByTestId('statistics-provinces-count')).toHaveTextContent(
      '3 of 81 provinces visited',
    );
    // One cell per province, the visited ones from the server list.
    expect(screen.getByTestId('province-81')).toBeTruthy();
    expect(screen.getByTestId('province-grid')).toBeTruthy();
    expect(screen.queryByTestId('statistics-private')).toBeNull();
  });

  it('opens the most visited place and city', async () => {
    await open([statisticsMock('user-1')]);
    await fireEvent.press(await screen.findByTestId('statistics-top-place'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('place-1'));
    await fireEvent.press(screen.getByTestId('statistics-top-city'));
    expect(router.push).toHaveBeenLastCalledWith(routes.city('34'));
  });

  it('says when there is nothing to name yet', async () => {
    await open([
      statisticsMock('user-1', {
        totalCheckIns: 0,
        mostVisitedPlace: null,
        mostVisitedCity: null,
        categoryDistribution: [],
        longestStreakDays: 0,
        provinces: { __typename: 'ProvinceProgress', visited: 0, total: 81, visitedCodes: [] },
      }),
    ]);
    expect(await screen.findByLabelText('Check-ins: 0')).toBeTruthy();
    expect(screen.getAllByText('No visits yet')).toHaveLength(2);
    expect(screen.getByText('Visited places will be grouped by category here.')).toBeTruthy();
  });

  it('shows the private state when the server answers null for another user', async () => {
    params.mockReturnValue({ userId: 'user-2' });
    await open([statisticsMock('user-2', null)]);
    expect(await screen.findByTestId('statistics-private')).toBeTruthy();
    expect(screen.queryByTestId('statistics-totals')).toBeNull();
  });

  it('shows the not-available state for an unknown or blocked user', async () => {
    params.mockReturnValue({ userId: 'user-9' });
    await open([
      {
        request: { query: UserStatisticsDocument, variables: { userId: 'user-9' } },
        result: graphqlError('NOT_FOUND'),
      },
    ]);
    expect(await screen.findByTestId('statistics-gone')).toBeTruthy();
  });

  it('shows an error with a retry that loads the figures', async () => {
    const view = await open([
      {
        request: { query: UserStatisticsDocument, variables: { userId: 'user-1' } },
        result: graphqlError('INTERNAL_ERROR'),
      },
      statisticsMock('user-1'),
    ]);
    await fireEvent.press(await screen.findByRole('button', { name: /try again/i }));
    await view.release();
    expect(await screen.findByLabelText('Check-ins: 58')).toBeTruthy();
  });
});

describe('statistics screen: offline', () => {
  it('says the device is offline, with a retry, when nothing is loaded', async () => {
    const view = await renderWithApi(<StatisticsScreen />, { mocks: [] as never, offline: true });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});
