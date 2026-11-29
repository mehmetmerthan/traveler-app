import { act, fireEvent, screen } from '@testing-library/react-native';
import { router } from 'expo-router';
import { Linking } from 'react-native';

import { NearbyPlacesDocument } from '@/features/places/places-operations';
import { routes } from '@/lib/routes';

import { NearbyScreen } from './nearby-screen';
import {
  createFakeLocation,
  defaultPosition,
  graphqlError,
  placeFixture,
  renderCheckIn,
} from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

beforeEach(() => jest.clearAllMocks());
afterEach(() => jest.useRealTimers());

const here = { latitude: defaultPosition.latitude, longitude: defaultPosition.longitude };

function nearbyMock(places: object[], query?: string) {
  return {
    request: {
      query: NearbyPlacesDocument,
      variables: { position: here, ...(query ? { query } : {}) },
    },
    result: {
      data: {
        nearbyPlaces: places.map((place, index) => ({
          __typename: 'NearbyPlace',
          distanceMeters: 120 + index * 480,
          place,
        })),
      },
    },
  };
}

const galata = placeFixture('place-1');
const topkapi = placeFixture('place-2', {
  name: 'Topkapı Palace',
  address: null,
  category: {
    __typename: 'PlaceCategory',
    code: 'HISTORIC_SITE',
    name: 'Historic site',
    iconKey: 'historic-site',
  },
});

describe('nearby: permission and location', () => {
  it('explains first, then asks, then reads the position and loads places', async () => {
    const location = createFakeLocation({ permission: 'undetermined' });
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata])] as never,
      location,
    });
    expect(await screen.findByTestId('nearby-permission')).toBeTruthy();
    expect(screen.getByText(/only while the app is open/)).toBeTruthy();
    expect(location.getPosition).not.toHaveBeenCalled();

    await fireEvent.press(screen.getByRole('button', { name: 'Continue' }));
    expect(location.request).toHaveBeenCalledTimes(1);
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
    expect(location.getPosition).toHaveBeenCalledTimes(1);
  });

  it('offers to try again after a refusal and opens the settings when blocked', async () => {
    const location = createFakeLocation({ permission: 'denied', afterRequest: 'blocked' });
    await renderCheckIn(<NearbyScreen />, { mocks: [], location });
    expect(await screen.findByText(/Without location access you cannot check in/)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText(/Location access is turned off for Gezgin/)).toBeTruthy();

    const open = jest.spyOn(Linking, 'openSettings').mockResolvedValue();
    await fireEvent.press(screen.getByRole('button', { name: 'Open settings' }));
    expect(open).toHaveBeenCalledTimes(1);
    expect(location.getPosition).not.toHaveBeenCalled();
  });

  it('shows a skeleton while the position is read', async () => {
    const location = createFakeLocation();
    let release: () => void = () => undefined;
    location.getPosition.mockImplementationOnce(
      () => new Promise((resolve) => (release = () => resolve(defaultPosition))),
    );
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata])] as never,
      location,
    });
    expect(await screen.findByTestId('nearby-locating')).toBeTruthy();
    await act(async () => release());
    expect(await screen.findByTestId('nearby-skeleton')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it.each([
    ['services-disabled', 'Location is switched off', 'Open settings'],
    ['timeout', 'Still looking for your location', 'Open settings'],
    ['unavailable', 'We could not read your location', 'Open settings'],
  ] as const)('shows a %s failure with a retry that recovers', async (reason, title, extra) => {
    const location = createFakeLocation();
    location.failWith(reason);
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata])] as never,
      location,
    });
    expect(await screen.findByText(title)).toBeTruthy();
    expect(screen.getByRole('button', { name: extra })).toBeTruthy();

    location.failWith(null);
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
    expect(screen.queryByText(title)).toBeNull();
  });
});

describe('nearby: places', () => {
  it('lists places in the server order with category, address or city and distance', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata, topkapi])] as never,
    });
    expect(screen.getByTestId('screen-nearby')).toBeTruthy();
    await view.release();

    const first = await screen.findByTestId('place-place-1');
    const second = screen.getByTestId('place-place-2');
    expect(first.props.accessibilityLabel).toBe(
      'Galata Tower, Monument, Bereketzade, Galata Kulesi, 120 m away',
    );
    // No address: the district and province stand in for it.
    expect(second.props.accessibilityLabel).toBe(
      'Topkapı Palace, Historic site, Beyoğlu, Istanbul, 600 m away',
    );
    const names = screen.getAllByText(/Galata Tower|Topkapı Palace/).map((n) => n.props.children);
    expect(names).toEqual(['Galata Tower', 'Topkapı Palace']);
    expect(screen.getByText('120 m')).toBeTruthy();
  });

  it('opens compose for the pressed place', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata])] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('place-place-1'));
    expect(router.push).toHaveBeenCalledWith(routes.compose('place-1'));
  });

  it('shows an empty state with a way to look again', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([]), nearbyMock([galata])] as never,
    });
    await view.release();
    expect(await screen.findByText('No places nearby')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Look again' }));
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [
        { request: nearbyMock([]).request, result: graphqlError('INTERNAL_ERROR') },
        nearbyMock([galata]),
      ] as never,
    });
    await view.release();
    expect(await screen.findByText('Something went wrong')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it('shows the offline state when the device has no connection', async () => {
    const view = await renderCheckIn(<NearbyScreen />, { mocks: [], offline: true });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });
});

describe('nearby: name search', () => {
  it('sends the typed name after a pause and shows the matches', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata, topkapi]), nearbyMock([topkapi], 'topk')] as never,
    });
    await view.release();
    await screen.findByText('Galata Tower');

    jest.useFakeTimers();
    await fireEvent.changeText(screen.getByTestId('nearby-search'), '  topk ');
    // Typing alone sends nothing: the request waits for a pause.
    expect(view.gate.held()).toBe(false);
    await act(async () => {
      await jest.advanceTimersByTimeAsync(1000);
    });
    await view.release();
    expect(await screen.findByText('Topkapı Palace')).toBeTruthy();
    expect(screen.queryByText('Galata Tower')).toBeNull();
  });

  it('says so when nothing matches, and clears the search', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [nearbyMock([galata]), nearbyMock([], 'zzz')] as never,
    });
    await view.release();
    await screen.findByText('Galata Tower');

    jest.useFakeTimers();
    await fireEvent.changeText(screen.getByTestId('nearby-search'), 'zzz');
    await act(async () => {
      await jest.advanceTimersByTimeAsync(1000);
    });
    await view.release();
    expect(await screen.findByText('No place matches “zzz”')).toBeTruthy();

    await fireEvent.press(screen.getByRole('button', { name: 'Clear search' }));
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it('asks the user to keep typing while the server finds the text too short', async () => {
    const view = await renderCheckIn(<NearbyScreen />, {
      mocks: [
        nearbyMock([galata]),
        { request: nearbyMock([], 'g').request, result: graphqlError('VALIDATION_FAILED') },
      ] as never,
    });
    await view.release();
    await screen.findByText('Galata Tower');

    jest.useFakeTimers();
    await fireEvent.changeText(screen.getByTestId('nearby-search'), 'g');
    await act(async () => {
      await jest.advanceTimersByTimeAsync(1000);
    });
    await view.release();
    expect(await screen.findByText('Keep typing')).toBeTruthy();
  });
});
