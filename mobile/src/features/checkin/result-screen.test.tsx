import { fireEvent, screen } from '@testing-library/react-native';
import { router } from 'expo-router';

import { routes } from '@/lib/routes';

import { useComposeStore } from './compose-store';
import { CheckInResultScreen } from './result-screen';
import { renderCheckIn, resultFixture } from './test-utils';

const mockGoBack = jest.fn();
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ checkInId: 'checkin-1' }),
  useNavigation: () => ({ getParent: () => ({ goBack: mockGoBack }), goBack: jest.fn() }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  useComposeStore.getState().reset();
});

const badge = {
  __typename: 'BadgeSummary' as const,
  id: 'badge-1',
  code: 'LANDMARK_GALATA',
  name: 'Galata Explorer',
  group: 'LANDMARK' as const,
  tier: 'STANDARD' as const,
  artworkKey: 'landmark-galata',
  rewardPoints: 50,
};

const challenge = (id: string, current: number, status: 'ACTIVE' | 'COMPLETED') => ({
  __typename: 'ChallengeSummary' as const,
  id,
  title: `Challenge ${id}`,
  current,
  target: 3,
  status,
  rewardPoints: 120,
  endsAt: '2026-12-31T00:00:00Z',
  rewardBadge: null,
});

async function show(overrides: Parameters<typeof resultFixture>[0] = {}) {
  useComposeStore.setState({ result: resultFixture(overrides) });
  return renderCheckIn(<CheckInResultScreen />, { mocks: [] });
}

describe('result screen', () => {
  it('shows the saved check-in and that it counts, hiding every empty section', async () => {
    await show({ checkIn: { ...resultFixture().checkIn, caption: 'Golden hour' } });
    expect(screen.getByTestId('screen-result')).toBeTruthy();
    expect(screen.getByText('Check-in shared')).toBeTruthy();
    expect(screen.getByText('You checked in at Galata Tower.')).toBeTruthy();
    expect(screen.getByText('Golden hour')).toBeTruthy();
    expect(screen.getByTestId('result-eligible')).toBeTruthy();
    expect(screen.queryByTestId('result-not-eligible')).toBeNull();
    // Nothing awarded yet: no points, badges or challenges sections.
    expect(screen.queryByTestId('result-points')).toBeNull();
    expect(screen.queryByTestId('result-badges')).toBeNull();
    expect(screen.queryByTestId('result-completed')).toBeNull();
    expect(screen.queryByTestId('result-progress')).toBeNull();
  });

  it('shows exactly the points lines and total the server returned', async () => {
    await show({
      points: {
        __typename: 'PointsBreakdown',
        total: 1250,
        lines: [
          { reason: 'CHECKIN_BASE', amount: 100 },
          { reason: 'CHECKIN_WITH_PHOTO', amount: 50 },
          { reason: 'FIRST_VISIT_PLACE', amount: 1100 },
        ],
      },
    });
    expect(screen.getByText('Check-in')).toBeTruthy();
    expect(screen.getByText('Photo bonus')).toBeTruthy();
    expect(screen.getByText('First visit to this place')).toBeTruthy();
    expect(screen.getByText('+100')).toBeTruthy();
    expect(screen.getByText('+50')).toBeTruthy();
    expect(screen.getByText('+1,100')).toBeTruthy();
    expect(screen.getByTestId('result-points-total')).toHaveTextContent('1,250');
    expect(screen.getByTestId('result-points-total').props.accessibilityLabel).toBe('1,250 points');
  });

  it('falls back to a neutral line for a reason this version does not know', async () => {
    await show({
      points: {
        __typename: 'PointsBreakdown',
        total: 5,
        lines: [{ reason: 'SOMETHING_NEW' as never, amount: 5 }],
      },
    });
    expect(screen.getByText('Bonus points')).toBeTruthy();
  });

  it.each([
    ['SAME_PLACE_COOLDOWN', /checked in here a short while ago/],
    ['IMPLAUSIBLE_TRAVEL', /too large for the time that passed/],
    ['MOCKED_LOCATION', /simulated location/],
    ['SOMETHING_NEW', /does not earn points/],
  ])('explains why a check-in does not score (%s)', async (reason, text) => {
    await show({ scoringEligible: false, nonScoringReason: reason as never });
    expect(screen.getByTestId('result-not-eligible')).toBeTruthy();
    expect(screen.getByText('No points for this check-in')).toBeTruthy();
    expect(screen.getByText(text)).toBeTruthy();
    expect(screen.queryByTestId('result-eligible')).toBeNull();
    expect(screen.queryByTestId('result-points')).toBeNull();
  });

  it('lists new badges, completed challenges and challenge progress', async () => {
    await show({
      newBadges: [badge],
      completedChallenges: [challenge('done', 3, 'COMPLETED')],
      challengeProgress: [challenge('going', 1, 'ACTIVE')],
    });
    expect(screen.getByText('Galata Explorer')).toBeTruthy();
    expect(screen.getByText('+50')).toBeTruthy();
    expect(screen.getByText('Challenge done')).toBeTruthy();
    expect(screen.getByText('Challenge going')).toBeTruthy();
    expect(screen.getByText('1 of 3')).toBeTruthy();
  });

  it('shows a replay exactly like the original', async () => {
    await show({ isReplay: true });
    expect(screen.getByText('Check-in shared')).toBeTruthy();
    expect(screen.getByTestId('result-eligible')).toBeTruthy();
  });

  it('closes the whole flow with Done, and opens the check-in with View', async () => {
    await show();
    await fireEvent.press(screen.getByTestId('result-done'));
    expect(mockGoBack).toHaveBeenCalledTimes(1);

    await fireEvent.press(screen.getByTestId('result-view'));
    expect(mockGoBack).toHaveBeenCalledTimes(2);
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('checkin-1'));
  });

  it('says the result is gone when there is none, and still offers the check-in', async () => {
    await renderCheckIn(<CheckInResultScreen />, { mocks: [] });
    expect(screen.getByTestId('screen-result')).toBeTruthy();
    expect(screen.getByText('This result is no longer available')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'View check-in' }));
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('checkin-1'));
  });
});
