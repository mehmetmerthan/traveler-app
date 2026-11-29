import { fireEvent, screen, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { routes } from '@/lib/routes';

import { ExploreSectionScreen } from './explore-section-screen';
import {
  createFakeLocation,
  exploreEntry,
  graphqlError,
  here,
  renderCheckIn,
  sectionPageMock,
} from './test-utils';

let mockKind = 'popular';
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ kind: mockKind }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockKind = 'popular';
});

describe('explore: see all', () => {
  it('lists the section and loads the next page on request', async () => {
    const view = await renderCheckIn(<ExploreSectionScreen />, {
      mocks: [
        sectionPageMock('POPULAR', [exploreEntry('p1', { recent: 3 }), exploreEntry('p2')], 'c2'),
        sectionPageMock('POPULAR', [exploreEntry('p3')], null, { after: 'c2' }),
      ] as never,
      location: createFakeLocation({ permission: 'denied' }),
    });
    expect(screen.getByTestId('explore-section-skeleton')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('Place p1')).toBeTruthy();
    expect(screen.getByText('Place p2')).toBeTruthy();
    expect(screen.queryByText('Place p3')).toBeNull();

    await fireEvent.press(screen.getByTestId('explore-section-more'));
    await view.release();
    expect(await screen.findByText('Place p3')).toBeTruthy();
    expect(screen.queryByTestId('explore-section-more')).toBeNull();

    await fireEvent.press(screen.getByTestId('explore-place-p3'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('p3'));
  });

  it('keeps the loaded places and offers a retry when the next page fails', async () => {
    const view = await renderCheckIn(<ExploreSectionScreen />, {
      mocks: [
        sectionPageMock('POPULAR', [exploreEntry('p1')], 'c1'),
        sectionPageMock('POPULAR', [], null, {
          after: 'c1',
          response: { result: graphqlError('INTERNAL_ERROR') },
        }),
        sectionPageMock('POPULAR', [exploreEntry('p2')], null, { after: 'c1' }),
      ] as never,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    await screen.findByText('Place p1');
    await fireEvent.press(screen.getByTestId('explore-section-more'));
    await view.release();
    const notice = await screen.findByTestId('explore-section-more-error');
    expect(screen.getByText('Place p1')).toBeTruthy();
    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Place p2')).toBeTruthy();
  });

  it('says so when the section is empty', async () => {
    const view = await renderCheckIn(<ExploreSectionScreen />, {
      mocks: [sectionPageMock('POPULAR', [], null)] as never,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    expect(await screen.findByTestId('explore-section-empty')).toBeTruthy();
  });

  it('shows an error with a retry', async () => {
    const view = await renderCheckIn(<ExploreSectionScreen />, {
      mocks: [
        sectionPageMock('POPULAR', [], null, {
          response: { result: graphqlError('INTERNAL_ERROR') },
        }),
      ] as never,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    expect(await screen.findByTestId('explore-section-error')).toBeTruthy();
  });

  it('shows a not-found state for a section that does not exist', async () => {
    mockKind = 'unknown';
    await renderCheckIn(<ExploreSectionScreen />, { mocks: [] });
    expect(await screen.findByTestId('explore-section-gone')).toBeTruthy();
  });
});

describe('explore: see all nearby', () => {
  it('sends the position it reads and shows distances', async () => {
    mockKind = 'nearby';
    const view = await renderCheckIn(<ExploreSectionScreen />, {
      mocks: [
        sectionPageMock('NEARBY', [exploreEntry('n1', { distanceMeters: 90 })], null, {
          position: here,
        }),
      ] as never,
      location: createFakeLocation({ permission: 'granted' }),
    });
    await view.release();
    expect(await screen.findByText('Place n1')).toBeTruthy();
    expect(screen.getByText('90 m')).toBeTruthy();
  });

  it('offers to turn location on instead of asking the server without a position', async () => {
    mockKind = 'nearby';
    const location = createFakeLocation({ permission: 'undetermined' });
    await renderCheckIn(<ExploreSectionScreen />, { mocks: [] as never, location });
    expect(await screen.findByTestId('explore-nearby-opt-in')).toBeTruthy();
    expect(location.request).not.toHaveBeenCalled();
    expect(location.getPosition).not.toHaveBeenCalled();
  });
});

describe('explore: see all: offline', () => {
  it('says the device is offline, with a retry, when nothing is loaded', async () => {
    const view = await renderCheckIn(<ExploreSectionScreen />, {
      mocks: [] as never,
      offline: true,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});
