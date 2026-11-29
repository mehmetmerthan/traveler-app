import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, screen } from '@testing-library/react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { renderWithApi } from '@/features/profile/test-utils';
import { i18n } from '@/lib/i18n';
import { CelebrationProvider } from '@/ui';

import { celebratedChallenges } from './celebrated-challenges';
import { ChallengesScreen } from './challenges-screen';
import { challengesMock, completedFixture, challengeFixture } from './test-utils';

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

const recordKey = 'gezgin.celebratedChallenges.user-1';
const baseline = '2026-11-10T00:00:00.000Z';

beforeEach(async () => {
  jest.useFakeTimers();
  jest.clearAllMocks();
  await i18n.changeLanguage('en');
  await AsyncStorage.clear();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
  jest.useRealTimers();
});

const seed = (ids: string[] = []) =>
  AsyncStorage.setItem(recordKey, JSON.stringify({ baseline, ids }));

/** Opens Challenges with the server's completed section; the active section is empty. */
async function openChallenges(completed: ReturnType<typeof completedFixture>[]) {
  const view = await renderWithApi(
    <CelebrationProvider>
      <ChallengesScreen />
    </CelebrationProvider>,
    {
      mocks: [
        challengesMock('ACTIVE', [challengeFixture('active-1')]),
        challengesMock('COMPLETED', completed),
      ] as never,
    },
  );
  await view.release();
  await screen.findByTestId('challenge-active-1');
  return view;
}

/** Lets the stored record and any celebration settle. */
async function settle() {
  await act(async () => {
    jest.advanceTimersByTime(200);
  });
}

describe('celebrating a completion that arrived outside the check-in flow', () => {
  it('plays once for a new completion and never again for the same one', async () => {
    await seed();
    const first = await openChallenges([
      completedFixture('won', {
        title: 'Five cities',
        description: 'Check in in five cities',
        completedAt: '2026-11-20T09:00:00Z',
      }),
    ]);

    expect(await screen.findByTestId('celebration')).toBeTruthy();
    expect(screen.getByText('Challenge completed')).toBeTruthy();
    expect(screen.getAllByText('Five cities').length).toBeGreaterThan(0);
    expect(screen.getByText('Check in in five cities')).toBeTruthy();
    expect(screen.getByText('+120')).toBeTruthy();

    // Leaving and opening the screen again (a new mount, a fresh cache) does not celebrate it again.
    await first.unmount();
    await openChallenges([completedFixture('won', { completedAt: '2026-11-20T09:00:00Z' })]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(JSON.parse((await AsyncStorage.getItem(recordKey))!).ids).toEqual(['won']);
  });

  it('is remembered before it plays, so closing the app mid-celebration never repeats it', async () => {
    await seed();
    await openChallenges([completedFixture('won', { completedAt: '2026-11-20T09:00:00Z' })]);
    await screen.findByTestId('celebration');
    expect(JSON.parse((await AsyncStorage.getItem(recordKey))!).ids).toEqual(['won']);
  });

  it('does not celebrate a completion the check-in result already showed', async () => {
    await seed();
    await celebratedChallenges.markSeen('user-1', ['won']);
    await openChallenges([completedFixture('won', { completedAt: '2026-11-20T09:00:00Z' })]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
  });

  it('does not celebrate history from before this device knew the account', async () => {
    await seed();
    await openChallenges([completedFixture('old', { completedAt: '2026-10-02T09:00:00Z' })]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
  });

  it('starts the record without celebrating when the device has none yet', async () => {
    await openChallenges([completedFixture('old', { completedAt: '2026-11-20T09:00:00Z' })]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(JSON.parse((await AsyncStorage.getItem(recordKey))!).ids).toEqual([]);
  });

  it('plays several in a row with their place and a skip-all, each remembered', async () => {
    await seed();
    await openChallenges([
      completedFixture('b', { title: 'Second win', completedAt: '2026-11-21T09:00:00Z' }),
      completedFixture('a', { title: 'First win', completedAt: '2026-11-20T09:00:00Z' }),
    ]);
    expect(await screen.findByTestId('celebration-step')).toHaveTextContent('1 of 2');
    expect(screen.getByTestId('celebration-skip-all')).toBeTruthy();
    expect(JSON.parse((await AsyncStorage.getItem(recordKey))!).ids.sort()).toEqual(['a', 'b']);
  });

  it('keeps each user separate on the same device', async () => {
    await seed();
    useSessionStore.setState({ status: 'signedIn', userId: 'user-2' });
    await AsyncStorage.setItem(
      'gezgin.celebratedChallenges.user-2',
      JSON.stringify({ baseline, ids: ['won'] }),
    );
    await openChallenges([completedFixture('won', { completedAt: '2026-11-20T09:00:00Z' })]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(await AsyncStorage.getItem(recordKey)).toContain('"ids":[]');
  });
});
