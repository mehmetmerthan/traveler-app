import { ApolloClient } from '@apollo/client';
import { MockLink } from '@apollo/client/testing';
import path from 'node:path';

import { router } from 'expo-router';
import { act, fireEvent, renderRouter, screen } from 'expo-router/testing-library';

import { unreadCountMock } from '@/features/notifications/test-utils';
import { preloadRoutes } from '@/features/shell/preload-routes';
import { createAppCache } from '@/lib/apollo';
import { initI18n } from '@/lib/i18n';

import { useSessionStore } from '../auth/session-store';
import { createTestRuntime as mockCreateTestRuntime } from '../auth/test-utils';
import { CheckInDocument, UpdateCheckInDocument } from './checkin-operations';
import { checkInFixture, rulesMock } from './test-utils';

initI18n('en');

let mockClient: ApolloClient | undefined;
jest.mock('../auth/api-runtime', () => ({
  createAppApiRuntime: () => mockCreateTestRuntime({ client: mockClient }),
}));
jest.mock('@/ui/theme/fonts', () => ({
  useAppFonts: () => ({ ready: true, failed: false }),
}));
jest.mock('expo-splash-screen', () => ({
  preventAutoHideAsync: jest.fn(() => Promise.resolve()),
  hideAsync: jest.fn(() => Promise.resolve()),
}));

const appRoot = path.resolve(__dirname, '../../../app');
preloadRoutes(appRoot);

afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
  mockClient = undefined;
});

/** A server that answers the edit screen's requests, any number of times. */
function serve() {
  const mocks = [
    {
      request: { query: CheckInDocument, variables: { id: 'c1' } },
      result: { data: { checkIn: checkInFixture('c1', { photos: [] }) } },
    },
    rulesMock,
    {
      request: {
        query: UpdateCheckInDocument,
        variables: { input: { checkInId: 'c1', caption: 'New caption' } },
      },
      result: {
        data: {
          updateCheckIn: {
            __typename: 'UpdateCheckInPayload',
            checkIn: checkInFixture('c1', {
              photos: [],
              caption: 'New caption',
              editedAt: '2026-11-29T12:00:00Z',
            }),
          },
        },
      },
    },
    unreadCountMock(),
  ];
  mockClient = new ApolloClient({
    link: new MockLink(
      mocks.map((mock) => ({ ...mock, maxUsageCount: Number.POSITIVE_INFINITY })) as never,
    ),
    cache: createAppCache(),
  });
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
}

/** Home first, then the edit screen on top of it, so there is somewhere to go back to. */
async function openEditOverHome() {
  serve();
  await renderRouter(appRoot, { initialUrl: '/profile' });
  await screen.findByTestId('screen-profile');
  await act(async () => router.push('/check-in/c1/edit'));
  await screen.findByTestId('check-in-edit-caption');
}

describe('edit check-in: the leave guard through the real router', () => {
  it('asks before leaving with unsaved edits, and stays on "Keep editing"', async () => {
    await openEditOverHome();
    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), 'New caption');
    await act(async () => router.back());
    expect(await screen.findByText('Discard your changes?')).toBeTruthy();
    expect(screen).toHavePathname('/check-in/c1/edit');

    await fireEvent.press(screen.getByRole('button', { name: 'Keep editing' }));
    expect(screen).toHavePathname('/check-in/c1/edit');
    expect(screen.getByDisplayValue('New caption')).toBeTruthy();
  });

  it('leaves without asking once the changes are saved', async () => {
    await openEditOverHome();
    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), 'New caption');
    await fireEvent.press(screen.getByTestId('check-in-edit-save'));

    // Saving lets the screen go (allowLeave, then router.back) with no discard dialog.
    expect(await screen.findByTestId('screen-profile')).toBeTruthy();
    expect(screen).toHavePathname('/profile');
    expect(screen.queryByText('Discard your changes?')).toBeNull();
  });
});
