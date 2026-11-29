import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, fireEvent, screen, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { AccessibilityInfo } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { routes } from '@/lib/routes';
import { celebration } from '@/ui/theme/motion';

import { useComposeStore } from './compose-store';
import { CheckInResultScreen } from './result-screen';
import { celebrationLeadMs, countUpMs } from './result-settings';
import { renderCheckIn, resultFixture } from './test-utils';

const mockGoBack = jest.fn();
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ checkInId: 'checkin-1' }),
  useNavigation: () => ({ getParent: () => ({ goBack: mockGoBack }), goBack: jest.fn() }),
}));

// The 60-piece burst is heavy under fake timers: a stand-in with the same test id marks where it is drawn.
jest.mock('@/ui/components/confetti', () => {
  const { View: Stand } = jest.requireActual('react-native');
  const actual = jest.requireActual('@/ui/components/confetti');
  return { ...actual, Confetti: () => <Stand testID="celebration-confetti" /> };
});
jest.mock('@/lib/haptics', () => ({ successHaptic: jest.fn(() => Promise.resolve()) }));

function mockReduceMotion(enabled: boolean) {
  jest.spyOn(AccessibilityInfo, 'isReduceMotionEnabled').mockResolvedValue(enabled);
}

beforeEach(() => {
  jest.clearAllMocks();
  useComposeStore.getState().reset();
  mockReduceMotion(false);
});

afterEach(() => {
  jest.restoreAllMocks();
  jest.useRealTimers();
});

const badge = (id = 'badge-1', name = 'Galata Explorer') => ({
  __typename: 'BadgeSummary' as const,
  id,
  code: 'LANDMARK_GALATA',
  name,
  group: 'LANDMARK' as const,
  tier: 'STANDARD' as const,
  artworkKey: 'landmark-galata',
  rewardPoints: 50,
  description: `${name} is earned by checking in at the tower.`,
});

const challenge = (id: string, current: number, status: 'ACTIVE' | 'COMPLETED') => ({
  __typename: 'ChallengeSummary' as const,
  id,
  title: `Challenge ${id}`,
  current,
  target: 3,
  status,
  rewardPoints: 120,
  endsAt: '2026-12-31T00:00:00Z',
  description: `Check in three times for ${id}`,
  rewardBadge: null,
});

const breakdown = {
  __typename: 'PointsBreakdown' as const,
  total: 1250,
  lines: [
    { reason: 'CHECKIN_BASE', amount: 100 },
    { reason: 'CHECKIN_WITH_PHOTO', amount: 50 },
    { reason: 'FIRST_VISIT_PLACE', amount: 1100 },
  ],
} as never;

async function show(overrides: Parameters<typeof resultFixture>[0] = {}) {
  useComposeStore.setState({ result: resultFixture(overrides) });
  const view = await renderCheckIn(<CheckInResultScreen />, { mocks: [] });
  await act(async () => undefined); // let the reduce-motion setting resolve
  return view;
}

/** The celebrations start after the count-up has finished. */
async function startCelebrations() {
  await act(async () => {
    jest.advanceTimersByTime(celebrationLeadMs + 10);
  });
}

/** The dismiss action becomes tappable at the `settle` step of the choreography. */
async function next() {
  await act(async () => {
    jest.advanceTimersByTime(celebration.steps[4].delay + 50);
  });
  await fireEvent.press(screen.getByTestId('celebration-dismiss'));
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
    expect(screen.queryByTestId('result-points')).toBeNull();
    expect(screen.queryByTestId('result-badges')).toBeNull();
    expect(screen.queryByTestId('result-completed')).toBeNull();
    expect(screen.queryByTestId('result-progress')).toBeNull();
    expect(screen.queryByTestId('celebration')).toBeNull();
  });

  describe('points', () => {
    it('counts the total up to exactly what the server returned, with the lines as returned', async () => {
      jest.useFakeTimers();
      await show({ points: breakdown });
      expect(screen.getByText('Check-in')).toBeTruthy();
      expect(screen.getByText('Photo bonus')).toBeTruthy();
      expect(screen.getByText('First visit to this place')).toBeTruthy();
      expect(screen.getByText('+100')).toBeTruthy();
      expect(screen.getByText('+50')).toBeTruthy();
      expect(screen.getByText('+1,100')).toBeTruthy();
      // Starts at 0, passes through smaller values, ends on the server total.
      expect(screen.getByTestId('result-points-total')).toHaveTextContent('0');
      await act(async () => {
        jest.advanceTimersByTime(countUpMs / 2);
      });
      const midway = Number(
        String(screen.getByTestId('result-points-total').props.children).replace(/,/g, ''),
      );
      expect(midway).toBeGreaterThan(0);
      expect(midway).toBeLessThan(1250);
      await act(async () => {
        jest.advanceTimersByTime(countUpMs);
      });
      expect(screen.getByTestId('result-points-total')).toHaveTextContent('1,250');
    });

    it('speaks the final total the whole time', async () => {
      jest.useFakeTimers();
      await show({ points: breakdown });
      expect(screen.getByTestId('result-points-total').props.accessibilityLabel).toBe(
        '1,250 points',
      );
    });

    it('shows the total at once, with no count-up, under reduce motion', async () => {
      mockReduceMotion(true);
      await show({ points: breakdown });
      expect(screen.getByTestId('result-points-total')).toHaveTextContent('1,250');
    });

    it('shows a replay with the same breakdown at once', async () => {
      await show({ isReplay: true, points: breakdown });
      expect(screen.getByTestId('result-points-total')).toHaveTextContent('1,250');
      expect(screen.getByText('+1,100')).toBeTruthy();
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
  });

  describe('a check-in without points', () => {
    it.each([
      ['SAME_PLACE_COOLDOWN', /checked in here a little while ago/],
      ['IMPLAUSIBLE_TRAVEL', /could not match this check-in/],
      ['MOCKED_LOCATION', /simulated location/],
      ['SOMETHING_NEW', /does not earn points/],
    ])('explains it kindly: saved, no points (%s)', async (reason, text) => {
      await show({ scoringEligible: false, nonScoringReason: reason as never });
      expect(screen.getByTestId('result-not-eligible')).toBeTruthy();
      expect(screen.getByText('No points for this check-in')).toBeTruthy();
      expect(screen.getByText(text)).toBeTruthy();
      expect(screen.getByText(/saved/)).toBeTruthy();
      expect(screen.queryByTestId('result-eligible')).toBeNull();
      expect(screen.queryByTestId('result-points')).toBeNull();
    });

    it('never celebrates, even if achievements were listed', async () => {
      jest.useFakeTimers();
      await show({
        scoringEligible: false,
        nonScoringReason: 'MOCKED_LOCATION',
        newBadges: [badge()],
      });
      await startCelebrations();
      expect(screen.queryByTestId('celebration')).toBeNull();
    });
  });

  describe('celebration', () => {
    it('celebrates one badge with art, name, description and reward, with confetti', async () => {
      jest.useFakeTimers();
      await show({ points: breakdown, newBadges: [badge()] });
      // The result is on screen first; the badge section waits for its celebration.
      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.queryByTestId('result-badges')).toBeNull();

      await startCelebrations();
      expect(screen.getByTestId('celebration')).toBeTruthy();
      expect(screen.getByText('New badge')).toBeTruthy();
      expect(screen.getByText('Galata Explorer')).toBeTruthy();
      expect(
        screen.getByText('Galata Explorer is earned by checking in at the tower.'),
      ).toBeTruthy();
      expect(within(screen.getByTestId('celebration')).getByText('+50')).toBeTruthy();
      expect(screen.getByTestId('celebration-art')).toBeTruthy();
      expect(screen.getByTestId('celebration-confetti')).toBeTruthy();
      // One badge: no sequence controls.
      expect(screen.queryByTestId('celebration-step')).toBeNull();
      expect(screen.queryByTestId('celebration-skip-all')).toBeNull();

      await next();
      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.getByTestId('result-badges')).toBeTruthy();
      expect(
        screen.getByText('Galata Explorer is earned by checking in at the tower.'),
      ).toBeTruthy();
    });

    it('plays several achievements one at a time: badges, then challenges, then the progress', async () => {
      jest.useFakeTimers();
      await show({
        newBadges: [badge('b1', 'First Badge'), badge('b2', 'Second Badge')],
        completedChallenges: [challenge('done', 3, 'COMPLETED')],
        challengeProgress: [challenge('going', 1, 'ACTIVE')],
      });
      await startCelebrations();

      expect(screen.getByText('First Badge')).toBeTruthy();
      expect(screen.queryByText('Second Badge')).toBeNull();
      expect(screen.getByTestId('celebration-step')).toHaveTextContent('1 of 3');
      expect(screen.getByRole('button', { name: 'Next' })).toBeTruthy();
      await next();

      expect(screen.getByText('Second Badge')).toBeTruthy();
      expect(screen.queryByText('First Badge')).toBeNull();
      expect(screen.getByTestId('celebration-step')).toHaveTextContent('2 of 3');
      await next();

      // The last one is the completed challenge, with its title, text and reward.
      expect(screen.getByText('Challenge completed')).toBeTruthy();
      expect(screen.getByText('Challenge done')).toBeTruthy();
      expect(screen.getByText('Check in three times for done')).toBeTruthy();
      expect(screen.getByText('+120')).toBeTruthy();
      expect(screen.getByTestId('celebration-step')).toHaveTextContent('3 of 3');
      expect(screen.queryByTestId('celebration-skip-all')).toBeNull();
      // Nothing behind the overlay yet.
      expect(screen.queryByTestId('result-progress')).toBeNull();
      await next();

      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.getByTestId('result-badges')).toBeTruthy();
      expect(screen.getByTestId('result-completed')).toBeTruthy();
      expect(screen.getByTestId('result-progress')).toBeTruthy();
      expect(screen.getByText('Challenge going')).toBeTruthy();
      expect(screen.getByText('1 of 3')).toBeTruthy();
    });

    it('announces each celebration to screen readers, in order', async () => {
      jest.useFakeTimers();
      const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibility');
      await show({
        newBadges: [badge('b1', 'First Badge')],
        completedChallenges: [challenge('done', 3, 'COMPLETED')],
      });
      await startCelebrations();
      await next();
      await act(async () => undefined);
      const spoken = announce.mock.calls.map(([text]) => text);
      expect(spoken).toHaveLength(2);
      expect(spoken[0]).toContain('New badge');
      expect(spoken[0]).toContain('First Badge');
      expect(spoken[1]).toContain('Challenge completed');
      expect(spoken[1]).toContain('Challenge done');
    });

    it('lets the person skip all the remaining celebrations at once', async () => {
      jest.useFakeTimers();
      await show({
        newBadges: [badge('b1', 'First Badge'), badge('b2', 'Second Badge')],
        completedChallenges: [challenge('done', 3, 'COMPLETED')],
      });
      await startCelebrations();
      expect(screen.getByText('First Badge')).toBeTruthy();
      // Skipping needs no waiting for the animation.
      await fireEvent.press(screen.getByRole('button', { name: 'Skip all' }));
      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.getByTestId('result-badges')).toBeTruthy();
      expect(screen.getByText('First Badge')).toBeTruthy();
      expect(screen.getByText('Second Badge')).toBeTruthy();
      expect(screen.getByTestId('result-completed')).toBeTruthy();
    });

    it('skips the current one with a tap on the scrim once the title is in', async () => {
      jest.useFakeTimers();
      await show({
        newBadges: [badge('b1', 'First Badge'), badge('b2', 'Second Badge')],
      });
      await startCelebrations();
      // A stray tap in the first instant does nothing.
      await fireEvent.press(screen.getByTestId('celebration-scrim'));
      expect(screen.getByText('First Badge')).toBeTruthy();

      await act(async () => {
        jest.advanceTimersByTime(celebration.steps[3].delay + 10);
      });
      await fireEvent.press(screen.getByTestId('celebration-scrim'));
      expect(screen.getByText('Second Badge')).toBeTruthy();
      expect(screen.queryByText('First Badge')).toBeNull();
    });

    it('does not celebrate a replay as new, and shows the same content quietly', async () => {
      jest.useFakeTimers();
      await show({
        isReplay: true,
        points: breakdown,
        newBadges: [badge()],
        completedChallenges: [challenge('done', 3, 'COMPLETED')],
        challengeProgress: [challenge('going', 1, 'ACTIVE')],
      });
      await startCelebrations();
      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.queryByTestId('celebration-confetti')).toBeNull();
      expect(screen.getByTestId('result-points-total')).toHaveTextContent('1,250');
      expect(screen.getByTestId('result-badges')).toBeTruthy();
      expect(screen.getByText('Galata Explorer')).toBeTruthy();
      expect(screen.getByTestId('result-completed')).toBeTruthy();
      expect(screen.getByTestId('result-progress')).toBeTruthy();
    });

    it('does not play the same celebration again when the screen is shown again', async () => {
      jest.useFakeTimers();
      useComposeStore.setState({ result: resultFixture({ newBadges: [badge()] }) });
      const first = await renderCheckIn(<CheckInResultScreen />, { mocks: [] });
      await act(async () => undefined);
      await startCelebrations();
      expect(screen.getByTestId('celebration')).toBeTruthy();
      await next();
      await first.unmount();

      await renderCheckIn(<CheckInResultScreen />, { mocks: [] });
      await act(async () => undefined);
      await startCelebrations();
      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.getByTestId('result-badges')).toBeTruthy();
    });
  });

  describe('with reduce motion', () => {
    it('shows the same content in order with no confetti, count-up or waiting', async () => {
      jest.useFakeTimers();
      mockReduceMotion(true);
      await show({
        points: breakdown,
        newBadges: [badge()],
        completedChallenges: [challenge('done', 3, 'COMPLETED')],
        challengeProgress: [challenge('going', 1, 'ACTIVE')],
      });
      expect(screen.getByTestId('result-points-total')).toHaveTextContent('1,250');

      // No lead-in: the first celebration follows as soon as the setting is known.
      await act(async () => {
        jest.advanceTimersByTime(1);
      });
      await act(async () => undefined);
      expect(screen.getByText('New badge')).toBeTruthy();
      expect(screen.getByText('Galata Explorer')).toBeTruthy();
      expect(screen.queryByTestId('celebration-confetti')).toBeNull();
      expect(screen.queryByTestId('result-badges')).toBeNull();

      // Usable at once: nothing waits for an animation.
      await fireEvent.press(screen.getByTestId('celebration-dismiss'));
      expect(screen.getByText('Challenge completed')).toBeTruthy();
      expect(screen.queryByTestId('celebration-confetti')).toBeNull();
      await fireEvent.press(screen.getByTestId('celebration-dismiss'));

      expect(screen.queryByTestId('celebration')).toBeNull();
      expect(screen.getByTestId('result-badges')).toBeTruthy();
      expect(screen.getByTestId('result-completed')).toBeTruthy();
      expect(screen.getByTestId('result-progress')).toBeTruthy();
    });
  });

  describe('onward actions', () => {
    it('closes the whole flow with Done, and opens the check-in with View', async () => {
      await show();
      await fireEvent.press(screen.getByTestId('result-done'));
      expect(mockGoBack).toHaveBeenCalledTimes(1);

      await fireEvent.press(screen.getByTestId('result-view'));
      expect(mockGoBack).toHaveBeenCalledTimes(2);
      expect(router.push).toHaveBeenCalledWith(routes.checkIn('checkin-1'));
    });

    it('opens a new badge or the challenges after closing the flow', async () => {
      await show({
        isReplay: true,
        newBadges: [badge()],
        completedChallenges: [challenge('done', 3, 'COMPLETED')],
      });
      await fireEvent.press(screen.getByTestId('result-badge-badge-1'));
      expect(mockGoBack).toHaveBeenCalledTimes(1);
      expect(router.push).toHaveBeenLastCalledWith(routes.badge('badge-1'));

      await fireEvent.press(screen.getByTestId('result-challenges'));
      expect(mockGoBack).toHaveBeenCalledTimes(2);
      expect(router.push).toHaveBeenLastCalledWith(routes.challenges);
    });

    it('offers no challenges action when there are no challenges', async () => {
      await show({ isReplay: true, newBadges: [badge()] });
      expect(screen.queryByTestId('result-challenges')).toBeNull();
    });
  });

  it('says the result is gone when there is none, and still offers the check-in', async () => {
    await renderCheckIn(<CheckInResultScreen />, { mocks: [] });
    expect(screen.getByTestId('screen-result')).toBeTruthy();
    expect(screen.getByText('This result is no longer available')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'View check-in' }));
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('checkin-1'));
  });
});

describe('the device record of seen completions (D-079)', () => {
  const recordKey = 'gezgin.celebratedChallenges.user-1';
  const seed = () =>
    AsyncStorage.setItem(
      recordKey,
      JSON.stringify({ baseline: '2026-11-01T00:00:00.000Z', ids: [] }),
    );
  const remembered = async () => JSON.parse((await AsyncStorage.getItem(recordKey))!).ids;

  beforeEach(async () => {
    await AsyncStorage.clear();
    useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
    await seed();
  });
  afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

  it('remembers a celebrated completion, so Challenges never celebrates it again', async () => {
    jest.useFakeTimers();
    await show({ completedChallenges: [challenge('done', 3, 'COMPLETED')] });
    await startCelebrations();
    expect(screen.getByTestId('celebration')).toBeTruthy();
    expect(await remembered()).toEqual(['done']);
  });

  it('remembers the completions of a replay, which shows them quietly', async () => {
    await show({ isReplay: true, completedChallenges: [challenge('done', 3, 'COMPLETED')] });
    await act(async () => undefined);
    expect(await remembered()).toEqual(['done']);
  });
});
