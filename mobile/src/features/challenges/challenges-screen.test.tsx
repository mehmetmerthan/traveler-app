import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { i18n } from '@/lib/i18n';
import { CelebrationProvider } from '@/ui';

import { ChallengesScreen } from './challenges-screen';
import { ChallengesDocument } from './challenge-operations';
import {
  challengeFixture,
  challengesMock,
  completedFixture,
  pastFixture,
  rewardBadgeFixture,
} from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
}));
jest.mock('@/ui/components/confetti', () => {
  const { View: Stand } = jest.requireActual('react-native');
  const actual = jest.requireActual('@/ui/components/confetti');
  return { ...actual, Confetti: () => <Stand testID="celebration-confetti" /> };
});
jest.mock('@/lib/haptics', () => ({ successHaptic: jest.fn(() => Promise.resolve()) }));

beforeEach(async () => {
  jest.clearAllMocks();
  await i18n.changeLanguage('en');
  await AsyncStorage.clear();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
  jest.useRealTimers();
});

/** The screen with the celebration host; `completed` answers the always-on completed query. */
async function open(
  mocks: object[],
  { completed = true, ...options }: { completed?: boolean; offline?: boolean } = {},
) {
  const all = completed ? [...mocks, challengesMock('COMPLETED', [])] : mocks;
  const view = await renderWithApi(
    <CelebrationProvider>
      <ChallengesScreen />
    </CelebrationProvider>,
    { mocks: all as never, ...options },
  );
  return view;
}

const fill = (id: string) => screen.getByTestId(`challenge-${id}-progress-fill`).props.style.width;

async function openTab(name: 'Active' | 'Completed' | 'Past') {
  await fireEvent.press(screen.getByRole('tab', { name }));
}

describe('active section', () => {
  it('shows a skeleton, then cards with progress, remaining time and rewards', async () => {
    const view = await open([
      challengesMock('ACTIVE', [
        challengeFixture('a1', {
          title: 'Night owl',
          description: 'Check in 3 times between 21:00 and 06:00',
          current: 1,
          rewardBadge: rewardBadgeFixture(),
        }),
      ]),
    ]);
    expect(screen.getByTestId('screen-challenges')).toBeTruthy();
    expect(screen.getByTestId('challenges-skeleton')).toBeTruthy();
    await view.release();

    expect(await screen.findByText('Night owl')).toBeTruthy();
    expect(screen.queryByTestId('challenges-skeleton')).toBeNull();
    expect(screen.getByText('Check in 3 times between 21:00 and 06:00')).toBeTruthy();
    expect(screen.getByTestId('challenge-a1-progress-label')).toHaveTextContent('1 / 3 check-ins');
    expect(screen.getByTestId('challenge-a1-remaining')).toHaveTextContent('1 day 1 hour left');
    expect(screen.getByText('Nov 2026')).toBeTruthy();
    expect(screen.getByTestId('challenge-a1-reward-points')).toHaveTextContent(/\+120 points$/);
    expect(screen.getByTestId('challenge-a1-reward-badge')).toBeTruthy();
    expect(screen.getByText('Night owl', { exact: true })).toBeTruthy();
    expect(screen.getByText('Reward badge')).toBeTruthy();
    expect(screen.queryByTestId('challenge-a1-completed')).toBeNull();
  });

  it('draws progress at 0, partial and complete, and never beyond the target', async () => {
    const view = await open([
      challengesMock('ACTIVE', [
        challengeFixture('zero', { current: 0, target: 4 }),
        challengeFixture('part', { current: 1, target: 4 }),
        challengeFixture('full', { current: 4, target: 4 }),
        challengeFixture('over', { current: 7, target: 4 }),
      ]),
    ]);
    await view.release();
    await screen.findByTestId('challenge-zero');

    expect(fill('zero')).toBe('0%');
    expect(screen.getByTestId('challenge-zero-progress-label')).toHaveTextContent(
      '0 / 4 check-ins',
    );
    expect(fill('part')).toBe('25%');
    expect(screen.getByTestId('challenge-part-progress-label')).toHaveTextContent(
      '1 / 4 check-ins',
    );
    expect(fill('full')).toBe('100%');
    expect(fill('over')).toBe('100%');
    expect(screen.getByTestId('challenge-over-progress-label')).toHaveTextContent(
      '4 / 4 check-ins',
    );
    expect(screen.getByTestId('challenge-part-progress').props.accessibilityValue).toMatchObject({
      min: 0,
      max: 4,
      now: 1,
    });
  });

  it('labels each unit and falls back to numbers for a unit it does not know', async () => {
    const view = await open([
      challengesMock('ACTIVE', [
        challengeFixture('days', {
          unit: 'DAYS',
          current: 1,
          target: 1,
          ruleType: 'CONSECUTIVE_DAYS',
        }),
        challengeFixture('cities', {
          unit: 'CITIES',
          current: 2,
          target: 5,
          ruleType: 'NEW_CITIES',
        }),
        challengeFixture('odd', { unit: 'SOMETHING_NEW', ruleType: 'SOMETHING_NEW' }),
      ]),
    ]);
    await view.release();
    await screen.findByTestId('challenge-days');
    expect(screen.getByTestId('challenge-days-progress-label')).toHaveTextContent('1 / 1 day');
    expect(screen.getByTestId('challenge-cities-progress-label')).toHaveTextContent('2 / 5 cities');
    expect(screen.getByTestId('challenge-odd-progress-label')).toHaveTextContent('1 / 3');
  });

  it('shows a designed empty state', async () => {
    const view = await open([challengesMock('ACTIVE', [])]);
    await view.release();
    expect(await screen.findByTestId('challenges-empty-active')).toBeTruthy();
    expect(screen.getByText('No active challenges')).toBeTruthy();
    expect(screen.getByText(/new set of challenges starts every month/)).toBeTruthy();
  });
});

describe('remaining time', () => {
  it('counts down from the server seconds and never reads the device clock or the end date', async () => {
    jest.useFakeTimers();
    const view = await open([
      // The end date is long gone on this device's clock; only `remainingSeconds` may matter.
      challengesMock('ACTIVE', [
        challengeFixture('t1', { remainingSeconds: 125, endsAt: '2020-01-01T00:00:00Z' }),
      ]),
    ]);
    await view.release();
    expect(await screen.findByTestId('challenge-t1-remaining')).toHaveTextContent(
      '2 minutes 5 seconds left',
    );
    await act(async () => {
      jest.advanceTimersByTime(5000);
    });
    expect(screen.getByTestId('challenge-t1-remaining')).toHaveTextContent(
      '2 minutes 0 seconds left',
    );
    await act(async () => {
      jest.advanceTimersByTime(60_000);
    });
    expect(screen.getByTestId('challenge-t1-remaining')).toHaveTextContent(
      '1 minute 0 seconds left',
    );
    await act(async () => {
      jest.advanceTimersByTime(60_000);
    });
    expect(screen.getByTestId('challenge-t1-remaining')).toHaveTextContent('Ending now');
  });

  it('shows the days and hours of a long wait from the seconds alone', async () => {
    const view = await open([
      challengesMock('ACTIVE', [
        challengeFixture('long', { remainingSeconds: 3 * 86400 + 5 * 3600 + 59 }),
        challengeFixture('hour', { remainingSeconds: 2 * 3600 + 30 * 60 }),
      ]),
    ]);
    await view.release();
    expect(await screen.findByTestId('challenge-long-remaining')).toHaveTextContent(
      '3 days 5 hours left',
    );
    expect(screen.getByTestId('challenge-hour-remaining')).toHaveTextContent(
      '2 hours 30 minutes left',
    );
  });

  it('speaks Turkish', async () => {
    await i18n.changeLanguage('tr');
    const view = await open([
      challengesMock('ACTIVE', [challengeFixture('tr1', { remainingSeconds: 90061 })]),
    ]);
    await view.release();
    expect(await screen.findByTestId('challenge-tr1-remaining')).toHaveTextContent(
      '1 gün 1 saat kaldı',
    );
    expect(screen.getByTestId('challenge-tr1-progress-label')).toHaveTextContent('1 / 3 check-in');
  });
});

describe('completed section', () => {
  it('shows completed cards that read as done without color: tag, glyph, date, full bar', async () => {
    const view = await open(
      [
        challengesMock('ACTIVE', []),
        challengesMock('COMPLETED', [
          completedFixture('c1', { title: 'Five cities', rewardBadge: rewardBadgeFixture() }),
        ]),
      ],
      { completed: false },
    );
    await view.release();
    // The completed section is already loaded by the screen itself, so its tab opens at once.
    await openTab('Completed');

    expect(await screen.findByText('Five cities')).toBeTruthy();
    expect(screen.getByTestId('challenge-c1-completed')).toHaveTextContent(/Completed$/);
    expect(screen.getByTestId('challenge-c1-date')).toHaveTextContent('Completed on Nov 20, 2026');
    expect(fill('c1')).toBe('100%');
    expect(screen.getByTestId('challenge-c1-progress-label')).toHaveTextContent('3 / 3 check-ins');
    expect(screen.queryByTestId('challenge-c1-remaining')).toBeNull();
  });

  it('shows a designed empty state', async () => {
    const view = await open([challengesMock('ACTIVE', []), challengesMock('COMPLETED', [], null)], {
      completed: false,
    });
    await view.release();
    await openTab('Completed');
    expect(await screen.findByTestId('challenges-empty-completed')).toBeTruthy();
    expect(screen.getByText('Nothing completed yet')).toBeTruthy();
  });
});

describe('past section', () => {
  it('shows the end date and no remaining time', async () => {
    const view = await open([
      challengesMock('ACTIVE', []),
      challengesMock('PAST', [pastFixture('p1', { title: 'October walker', current: 1 })]),
    ]);
    await view.release();
    await openTab('Past');
    await view.release();

    expect(await screen.findByText('October walker')).toBeTruthy();
    expect(screen.getByTestId('challenge-p1-ended')).toHaveTextContent(
      'Ended on Oct 31, 2026 without being completed',
    );
    expect(screen.queryByTestId('challenge-p1-remaining')).toBeNull();
    expect(screen.queryByTestId('challenge-p1-completed')).toBeNull();
    expect(fill('p1')).toBe('33%');
  });

  it('shows a designed empty state', async () => {
    const view = await open([challengesMock('ACTIVE', []), challengesMock('PAST', [])]);
    await view.release();
    await openTab('Past');
    await view.release();
    expect(await screen.findByTestId('challenges-empty-past')).toBeTruthy();
    expect(screen.getByText('No past challenges')).toBeTruthy();
  });
});

describe('pagination', () => {
  it.each([
    ['ACTIVE', 'Active', (id: string) => challengeFixture(id)],
    ['COMPLETED', 'Completed', (id: string) => completedFixture(id)],
    ['PAST', 'Past', (id: string) => pastFixture(id)],
  ] as const)('loads the next page of the %s section on request', async (section, tab, make) => {
    const mocks =
      section === 'ACTIVE'
        ? [
            challengesMock('ACTIVE', [make('one'), make('two')], 'cursor-two'),
            challengesMock('ACTIVE', [make('three')], null, 'cursor-two'),
          ]
        : [
            challengesMock('ACTIVE', []),
            challengesMock(section, [make('one'), make('two')], 'cursor-two'),
            challengesMock(section, [make('three')], null, 'cursor-two'),
          ];
    const view = await open(mocks, { completed: section !== 'COMPLETED' });
    await view.release();
    if (section !== 'ACTIVE') {
      await openTab(tab);
      if (section !== 'COMPLETED') await view.release();
    }
    await screen.findByTestId('challenge-two');
    expect(screen.queryByTestId('challenge-three')).toBeNull();

    await fireEvent.press(screen.getByTestId('challenges-more'));
    await view.release();
    expect(await screen.findByTestId('challenge-three')).toBeTruthy();
    expect(screen.getByTestId('challenge-one')).toBeTruthy();
    expect(screen.queryByTestId('challenges-more')).toBeNull();
  });

  it('keeps the loaded cards and offers a retry when the next page fails', async () => {
    const view = await open([
      challengesMock('ACTIVE', [challengeFixture('one')], 'cursor-one'),
      {
        request: {
          query: ChallengesDocument,
          variables: { section: 'ACTIVE', after: 'cursor-one' },
        },
        result: graphqlError('INTERNAL_ERROR'),
      },
    ]);
    await view.release();
    await screen.findByTestId('challenge-one');
    await fireEvent.press(screen.getByTestId('challenges-more'));
    await view.release();
    expect(await screen.findByTestId('challenges-more-error')).toBeTruthy();
    expect(screen.getByTestId('challenge-one')).toBeTruthy();
  });
});

describe('failure states', () => {
  it('shows an error with a retry that loads the section', async () => {
    const view = await open([
      {
        request: { query: ChallengesDocument, variables: { section: 'ACTIVE' } },
        result: graphqlError('INTERNAL_ERROR'),
      },
      challengesMock('ACTIVE', [challengeFixture('back', { title: 'Back again' })]),
    ]);
    await view.release();
    expect(await screen.findByTestId('challenges-error')).toBeTruthy();
    expect(screen.queryByTestId('challenges-empty-active')).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Back again')).toBeTruthy();
  });

  it('shows the offline presentation when the device has no connection', async () => {
    const view = await open(
      [
        {
          request: { query: ChallengesDocument, variables: { section: 'ACTIVE' } },
          error: new Error('Failed to fetch'),
        },
      ],
      { offline: true },
    );
    await view.release();
    expect(await screen.findByTestId('challenges-error')).toBeTruthy();
    expect(screen.getByText(i18n.t('ui.offline.title'))).toBeTruthy();
  });
});

describe('tabs', () => {
  it('opens on Active and switches between the three sections', async () => {
    const view = await open([
      challengesMock('ACTIVE', [challengeFixture('a1')]),
      challengesMock('PAST', [pastFixture('p1')]),
    ]);
    await view.release();
    expect(await screen.findByTestId('challenge-a1')).toBeTruthy();
    expect(screen.getByTestId('challenges-list-active')).toBeTruthy();
    await openTab('Past');
    await view.release();
    expect(await screen.findByTestId('challenge-p1')).toBeTruthy();
    expect(screen.queryByTestId('challenge-a1')).toBeNull();
    await waitFor(() => expect(screen.getByTestId('challenges-list-past')).toBeTruthy());
  });
});
