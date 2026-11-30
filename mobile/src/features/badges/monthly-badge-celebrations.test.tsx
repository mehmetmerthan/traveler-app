import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { useEffect } from 'react';
import { AccessibilityInfo, AppState } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { renderWithApi } from '@/features/profile/test-utils';
import { i18n } from '@/lib/i18n';
import { CelebrationProvider, useCelebration } from '@/ui';

import { celebratedBadges } from './celebrated-badges';
import { BadgeCollectionDocument } from './badge-operations';
import { badgeCollectionMock, monthlyBadge } from './test-utils';
import { useMonthlyBadgeCelebrations } from './use-monthly-badge-celebrations';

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

const recordKey = 'gezgin.celebratedBadges.user-1';
const baseline = '2026-11-01T00:00:00.000Z';

beforeEach(async () => {
  jest.clearAllMocks();
  await i18n.changeLanguage('en');
  await AsyncStorage.clear();
  jest.spyOn(AccessibilityInfo, 'isReduceMotionEnabled').mockResolvedValue(false);
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => {
  jest.restoreAllMocks();
  useSessionStore.setState({ status: 'loading', userId: null });
});

const seed = () => AsyncStorage.setItem(recordKey, JSON.stringify({ baseline, ids: [] }));
const ids = async () => JSON.parse((await AsyncStorage.getItem(recordKey))!).ids as string[];

/** A monthly winner badge granted on `day` of December 2026. */
const won = (month: string, id: string, earnedAt: string, name = `Champion ${month}`) => {
  const row = monthlyBadge(month, id);
  return { ...row, earnedAt, badge: { ...row.badge, name } };
};

/** The signed-in area's hook; `existing` is a celebration that is already on screen when the data arrives. */
function Host({ existing = false }: { existing?: boolean }) {
  useMonthlyBadgeCelebrations();
  const { show } = useCelebration();
  useEffect(() => {
    if (existing) show({ title: 'Something else' });
  }, [existing, show]);
  return null;
}

async function openArea(monthly: ReturnType<typeof won>[], existing = false) {
  const view = await renderWithApi(
    <CelebrationProvider>
      <Host existing={existing} />
    </CelebrationProvider>,
    { mocks: [badgeCollectionMock('user-1', { monthly })] as never },
  );
  await view.release();
  return view;
}

async function openAreaWith(mocks: object[]) {
  const view = await renderWithApi(
    <CelebrationProvider>
      <Host />
    </CelebrationProvider>,
    { mocks: mocks as never },
  );
  await view.release();
  return view;
}

const settle = () => act(async () => undefined);

describe('celebrating a monthly winner badge granted by the monthly close (UX-3)', () => {
  it('plays once with the badge art, and never again on a later visit', async () => {
    await seed();
    const row = won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z');
    const first = await openArea([row]);

    expect(await screen.findByTestId('celebration')).toBeTruthy();
    expect(screen.getByText('Monthly winner badge')).toBeTruthy();
    expect(screen.getAllByText('Champion 2026-10').length).toBeGreaterThan(0);
    // Remembered before it plays.
    expect(await ids()).toEqual(['monthly-champion:2026-10']);

    await first.unmount();
    await openArea([row]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
  });

  it('says nothing for a badge granted before the baseline', async () => {
    await seed();
    await openArea([won('2026-09', 'monthly-champion', '2026-10-02T00:05:00Z')]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(await ids()).toEqual([]);
  });

  it('on a device that has no record yet, starts one and replays no history', async () => {
    await openArea([won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z')]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
    expect(JSON.parse((await AsyncStorage.getItem(recordKey))!).ids).toEqual([]);
  });

  it('queues behind a celebration that is already showing, then plays', async () => {
    (AccessibilityInfo.isReduceMotionEnabled as jest.Mock).mockResolvedValue(true);
    await seed();
    await openArea([won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z')], true);
    expect(await screen.findByText('Something else')).toBeTruthy();
    await settle();
    expect(screen.queryByText('Monthly winner badge')).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Continue' }));
    expect(await screen.findByText('Monthly winner badge')).toBeTruthy();
    expect(await ids()).toEqual(['monthly-champion:2026-10']);
  });

  it('asks again when the app returns to the foreground and celebrates a month that closed meanwhile', async () => {
    await seed();
    const handlers: ((state: string) => void)[] = [];
    jest.spyOn(AppState, 'addEventListener').mockImplementation(((
      _type: string,
      handler: never,
    ) => {
      handlers.push(handler);
      return { remove: jest.fn() };
    }) as never);
    const view = await openAreaWith([
      badgeCollectionMock('user-1', { monthly: [] }),
      badgeCollectionMock('user-1', {
        monthly: [won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z')],
      }),
    ]);
    // The first answer is in the cache before the app is sent to the background and back.
    await waitFor(() =>
      expect(
        view.client.readQuery({ query: BadgeCollectionDocument, variables: { userId: 'user-1' } }),
      ).toBeTruthy(),
    );
    expect(screen.queryByTestId('celebration')).toBeNull();

    expect(handlers.length).toBeGreaterThan(0);
    await act(async () => handlers.forEach((handler) => handler('active')));
    await view.release();
    expect(await screen.findByText('Monthly winner badge')).toBeTruthy();
    expect(await ids()).toEqual(['monthly-champion:2026-10']);
  });

  it('survives a failing store: no celebration and no crash', async () => {
    await seed();
    jest.spyOn(celebratedBadges, 'claim').mockRejectedValue(new Error('disk full'));
    await openArea([won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z')]);
    await settle();
    expect(screen.queryByTestId('celebration')).toBeNull();
  });

  it('plays two in a row with their place and skip all', async () => {
    await seed();
    await openArea([
      won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z'),
      won('2026-10', 'monthly-second', '2026-11-02T00:05:00Z', 'Second 2026-10'),
    ]);
    expect(await screen.findByTestId('celebration-step')).toHaveTextContent('1 of 2');
    expect(screen.getByTestId('celebration-skip-all')).toBeTruthy();
    expect((await ids()).sort()).toEqual(['monthly-champion:2026-10', 'monthly-second:2026-10']);
  });

  it('with reduce motion on: no confetti, and the content with its dismiss action at once', async () => {
    (AccessibilityInfo.isReduceMotionEnabled as jest.Mock).mockResolvedValue(true);
    await seed();
    await openArea([won('2026-10', 'monthly-champion', '2026-11-02T00:05:00Z')]);
    await screen.findByTestId('celebration');
    await settle();
    expect(
      screen.queryByTestId('celebration-confetti', { includeHiddenElements: true }),
    ).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Continue' }));
    expect(screen.queryByTestId('celebration')).toBeNull();
  });
});
