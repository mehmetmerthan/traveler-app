import { fireEvent, screen } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { BadgeScreen } from './badge-screen';
import { BadgeDetailDocument } from './badge-operations';
import { badgeDetailMock } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
  useLocalSearchParams: jest.fn(() => ({})),
}));

const params = useLocalSearchParams as jest.Mock;

beforeEach(() => {
  jest.clearAllMocks();
  params.mockReturnValue({ badgeId: 'topkapi' });
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

async function open(mocks: object[]) {
  const view = await renderWithApi(<BadgeScreen />, { mocks: mocks as never });
  await view.release();
  return view;
}

describe('badge detail', () => {
  it('shows a skeleton, then an earned badge with its date, condition, reward and place', async () => {
    const view = await renderWithApi(<BadgeScreen />, {
      mocks: [
        badgeDetailMock('topkapi', {
          state: 'earned',
          place: true,
          badge: { name: 'Topkapi Palace', description: 'Walk the first court.' },
        }),
      ] as never,
    });
    expect(screen.getByTestId('screen-badge')).toBeTruthy();
    expect(screen.getByTestId('badge-skeleton')).toBeTruthy();
    await view.release();

    expect(await screen.findByTestId('badge-name')).toHaveTextContent('Topkapi Palace');
    expect(screen.getByTestId('badge-description')).toHaveTextContent('Walk the first court.');
    expect(screen.getByTestId('badge-condition')).toHaveTextContent(
      'Check in at a place inside the landmark zone.',
    );
    expect(screen.getByTestId('badge-earned-at')).toHaveTextContent('Earned on October 12, 2026');
    expect(screen.getByText('Earned')).toBeTruthy();
    expect(screen.getByTestId('badge-reward')).toBeTruthy();
    expect(screen.getByLabelText('Topkapi Palace, earned')).toBeTruthy();
    expect(screen.queryByTestId('badge-progress')).toBeNull();

    await fireEvent.press(screen.getByTestId('badge-place-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('place-7'));
  });

  it('shows an unearned badge with its progress as value of target', async () => {
    await open([badgeDetailMock('topkapi', { state: 4, badge: { name: 'Explorer' } })]);
    expect(await screen.findByTestId('badge-progress-text')).toHaveTextContent('4 of 10');
    expect(screen.getByTestId('badge-progress')).toBeTruthy();
    expect(screen.getByText('Not earned yet')).toBeTruthy();
    expect(screen.getByLabelText('Explorer, 40 percent complete')).toBeTruthy();
    expect(screen.queryByTestId('badge-earned-at')).toBeNull();
  });

  it('shows a locked landmark badge without a progress bar and opens its city', async () => {
    await open([badgeDetailMock('topkapi', { state: 'locked', city: true })]);
    expect(await screen.findByText('Not earned yet')).toBeTruthy();
    expect(screen.queryByTestId('badge-progress')).toBeNull();
    await fireEvent.press(screen.getByTestId('badge-city-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.city('34'));
  });

  it('asks for the state of the user in the route and the month of a monthly badge', async () => {
    params.mockReturnValue({ badgeId: 'monthly-champion', userId: 'user-2', month: '2026-10' });
    await open([
      badgeDetailMock(
        'monthly-champion',
        {
          state: 'earned',
          month: '2026-10',
          badge: { group: 'MONTHLY', artworkKey: 'monthly-champion', name: 'Champion 2026-10' },
        },
        { userId: 'user-2', month: '2026-10' },
      ),
    ]);
    expect(await screen.findByTestId('badge-name')).toHaveTextContent('Champion 2026-10');
    expect(screen.getByTestId('badge-group')).toHaveTextContent('Monthly winner');
    expect(screen.getByTestId('badge-status')).toBeTruthy();
  });

  it('shows the catalog data and a private note when the server hides the state', async () => {
    params.mockReturnValue({ badgeId: 'topkapi', userId: 'user-2' });
    await open([badgeDetailMock('topkapi', { hidden: true }, { userId: 'user-2' })]);
    expect(await screen.findByTestId('badge-hidden')).toBeTruthy();
    expect(screen.getByTestId('badge-name')).toBeTruthy();
    expect(screen.getByTestId('badge-condition')).toBeTruthy();
    expect(screen.queryByTestId('badge-status')).toBeNull();
    expect(screen.queryByTestId('badge-earned-at')).toBeNull();
  });

  it('marks a special badge', async () => {
    await open([badgeDetailMock('topkapi', { state: 'earned', badge: { tier: 'SPECIAL' } })]);
    expect(await screen.findByTestId('badge-tier')).toHaveTextContent(/Special/);
  });

  it('shows a not-available state for an unknown badge', async () => {
    await open([
      {
        request: { query: BadgeDetailDocument, variables: { id: 'topkapi' } },
        result: graphqlError('NOT_FOUND'),
      },
    ]);
    expect(await screen.findByTestId('badge-gone')).toBeTruthy();
    expect(screen.getByTestId('screen-badge')).toBeTruthy();
  });

  it('shows an error with a retry', async () => {
    const view = await open([
      {
        request: { query: BadgeDetailDocument, variables: { id: 'topkapi' } },
        result: graphqlError('INTERNAL_ERROR'),
      },
      badgeDetailMock('topkapi', { state: 'earned' }),
    ]);
    await fireEvent.press(await screen.findByRole('button', { name: /try again/i }));
    await view.release();
    expect(await screen.findByTestId('badge-name')).toBeTruthy();
  });
});

describe('badge screen: offline', () => {
  it('says the device is offline, with a retry, when nothing is loaded', async () => {
    const view = await renderWithApi(<BadgeScreen />, { mocks: [] as never, offline: true });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});
