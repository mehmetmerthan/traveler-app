import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { Linking } from 'react-native';

import { routes } from '@/lib/routes';

import { ExploreScreen } from './explore-screen';
import {
  createFakeLocation,
  exploreEntry,
  graphqlError,
  here,
  renderCheckIn,
  sectionFixture,
  sectionsMock,
} from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({}),
}));

beforeEach(() => jest.clearAllMocks());

const popular = sectionFixture(
  'POPULAR',
  [exploreEntry('p1', { recent: 12 }), exploreEntry('p2')],
  true,
);
const badges = sectionFixture('BADGE_PLACES', [exploreEntry('b1')]);
const nearby = sectionFixture('NEARBY', [exploreEntry('n1', { distanceMeters: 150 })], true);

describe('explore: without location', () => {
  it('shows popular and badge places and never asks for permission on open', async () => {
    const location = createFakeLocation({ permission: 'undetermined' });
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [sectionsMock([popular, badges])] as never,
      location,
    });
    expect(screen.getByTestId('explore-skeleton')).toBeTruthy();
    await view.release();

    expect(await screen.findByText('Place p1')).toBeTruthy();
    expect(screen.getByText('Place b1')).toBeTruthy();
    expect(screen.getByText('12 recent check-ins')).toBeTruthy();
    expect(screen.queryByTestId('explore-section-NEARBY')).toBeNull();
    // The optional way to turn nearby places on is there, and nothing was requested.
    expect(screen.getByTestId('explore-nearby-opt-in')).toBeTruthy();
    expect(location.request).not.toHaveBeenCalled();
    expect(location.getPosition).not.toHaveBeenCalled();
  });

  it('turns nearby places on only when the user asks, then shows the nearby section', async () => {
    const location = createFakeLocation({ permission: 'undetermined' });
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [
        sectionsMock([popular, badges]),
        sectionsMock([nearby, popular, badges], here),
      ] as never,
      location,
    });
    await view.release();
    await screen.findByText('Place p1');

    await fireEvent.press(screen.getByTestId('explore-nearby-opt-in-enable'));
    expect(location.request).toHaveBeenCalledTimes(1);
    await view.release();

    expect(await screen.findByText('Place n1')).toBeTruthy();
    expect(location.getPosition).toHaveBeenCalledTimes(1);
    expect(screen.queryByTestId('explore-nearby-opt-in')).toBeNull();
    expect(screen.getByText('150 m')).toBeTruthy();
  });

  it('offers to try again after a refusal and the settings once access is blocked', async () => {
    const location = createFakeLocation({ permission: 'denied', afterRequest: 'blocked' });
    const openSettings = jest.spyOn(Linking, 'openSettings').mockResolvedValue();
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [sectionsMock([popular, badges])] as never,
      location,
    });
    await view.release();
    await screen.findByText('Place p1');
    expect(screen.getByText(/Location is off, so nearby places are hidden/)).toBeTruthy();

    await fireEvent.press(screen.getByTestId('explore-nearby-opt-in-enable'));
    expect(await screen.findByText(/Location is turned off for Gezgin/)).toBeTruthy();
    await fireEvent.press(screen.getByTestId('explore-nearby-opt-in-settings'));
    expect(openSettings).toHaveBeenCalledTimes(1);
    openSettings.mockRestore();
  });
});

describe('explore: with location', () => {
  it('reads the position it is already allowed to read and shows nearby first', async () => {
    const location = createFakeLocation({ permission: 'granted' });
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [sectionsMock([nearby, popular, badges], here)] as never,
      location,
    });
    await view.release();
    expect(await screen.findByText('Place n1')).toBeTruthy();
    expect(location.request).not.toHaveBeenCalled();
    const order = screen
      .getAllByTestId(/^explore-section-(NEARBY|POPULAR|BADGE_PLACES)$/)
      .map((node) => node.props.testID);
    expect(order).toEqual([
      'explore-section-NEARBY',
      'explore-section-POPULAR',
      'explore-section-BADGE_PLACES',
    ]);
  });

  it('still shows popular places and explains when the position cannot be read', async () => {
    const location = createFakeLocation({ permission: 'granted' });
    location.failWith('timeout');
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [sectionsMock([popular, badges])] as never,
      location,
    });
    await view.release();
    expect(await screen.findByText('Place p1')).toBeTruthy();
    expect(screen.getByTestId('explore-location-problem')).toBeTruthy();
    expect(screen.queryByTestId('explore-section-NEARBY')).toBeNull();
  });

  it('shows an empty nearby section without an error when no place is close', async () => {
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [sectionsMock([sectionFixture('NEARBY', []), popular], here)] as never,
    });
    await view.release();
    expect(await screen.findByTestId('explore-empty-NEARBY')).toBeTruthy();
    expect(screen.getByText('Place p1')).toBeTruthy();
  });
});

describe('explore: navigation', () => {
  it('opens a place, "See all" for sections with more, and the search with the typed text', async () => {
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [sectionsMock([popular, badges])] as never,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('explore-place-p1'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('p1'));

    // Only the section the server says has more offers "See all".
    expect(screen.queryByTestId('explore-see-all-BADGE_PLACES')).toBeNull();
    await fireEvent.press(screen.getByTestId('explore-see-all-POPULAR'));
    expect(router.push).toHaveBeenLastCalledWith(routes.exploreSection('popular'));

    await fireEvent.changeText(screen.getByTestId('explore-search'), ' galata ');
    await fireEvent(screen.getByTestId('explore-search'), 'submitEditing');
    expect(router.push).toHaveBeenLastCalledWith(routes.search('galata'));
  });
});

describe('explore: failure states', () => {
  it('shows an error with a safe retry, and the sections after it', async () => {
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [
        sectionsMock([], undefined, { result: graphqlError('INTERNAL_ERROR') }),
        sectionsMock([popular, badges]),
      ] as never,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    const error = await screen.findByTestId('explore-error');
    expect(screen.getByTestId('explore-nearby-opt-in')).toBeTruthy();
    await fireEvent.press(within(error).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Place p1')).toBeTruthy();
    await waitFor(() => expect(screen.queryByTestId('explore-error')).toBeNull());
  });

  it('shows the offline state when the device has no connection and nothing is loaded', async () => {
    const view = await renderCheckIn(<ExploreScreen />, {
      mocks: [] as never,
      offline: true,
      location: createFakeLocation({ permission: 'denied' }),
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(view.location.request).not.toHaveBeenCalled();
  });
});
