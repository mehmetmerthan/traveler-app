import { fireEvent, screen, waitFor } from '@testing-library/react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { photo, renderWithApi } from '@/features/profile/test-utils';

import { CheckInDocument } from './checkin-operations';
import { PhotoViewerScreen } from './photo-viewer-screen';
import { checkInFixture, graphqlError } from './test-utils';

let mockParams: Record<string, string> = { checkInId: 'c1' };
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  useLocalSearchParams: () => mockParams,
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockParams = { checkInId: 'c1' };
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const load = (result: object) => ({
  request: { query: CheckInDocument, variables: { id: 'c1' } },
  result,
});

describe('photo viewer screen: states', () => {
  it('shows a skeleton while the check-in loads', async () => {
    const view = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [
        load({ data: { checkIn: checkInFixture('c1', { photos: [photo('p1')] }) } }),
      ] as never,
    });
    expect(screen.getByTestId('screen-photoViewer')).toBeTruthy();
    expect(screen.getByTestId('photo-viewer-close')).toBeTruthy();
    expect(
      screen.getByTestId('photo-viewer-skeleton', { includeHiddenElements: true }),
    ).toBeTruthy();
    await view.release();
    await waitFor(() =>
      expect(
        screen.queryByTestId('photo-viewer-skeleton', { includeHiddenElements: true }),
      ).toBeNull(),
    );
  });

  it('says there is nothing to show for a check-in without photos', async () => {
    const view = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [load({ data: { checkIn: checkInFixture('c1', { photos: [] }) } })] as never,
    });
    await view.release();
    expect(await screen.findByTestId('photo-viewer-gone')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [
        load(graphqlError('INTERNAL_ERROR')),
        load({ data: { checkIn: checkInFixture('c1', { photos: [photo('p1')] }) } }),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('screen-photoViewer')).toBeTruthy();
    expect(screen.queryByTestId('photo-viewer-state')).toBeNull();
  });

  it('says the device is offline, with a retry, when nothing is loaded', async () => {
    const view = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [] as never,
      offline: true,
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});
