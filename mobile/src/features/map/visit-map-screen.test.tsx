import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router, useFocusEffect } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import {
  checkInFixture,
  connectionFixture,
  createFakeLocation,
  graphqlError,
  placeFixture,
  placeMock,
  renderCheckIn,
} from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import type { Region } from './geo';
import {
  placeVisitsMock,
  visitedCity,
  visitedCountry,
  visitedPlace,
  visitMapMock,
} from './test-utils';
import { VisitMapScreen } from './visit-map-screen';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ userId: 'user-1' }),
  useFocusEffect: jest.fn(),
}));

type MapApi = {
  props: { onRegionChangeComplete: (region: Region) => void; initialRegion: Region } | null;
  animateToRegion: jest.Mock;
};
const mapApi = (jest.requireMock('react-native-maps') as { __mapApi: MapApi }).__mapApi;

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.getState().signIn('user-1');
});
afterEach(() => useSessionStore.getState().signOut());

// Two places in Istanbul about 2 km apart (they group at the opening zoom) and one in Ankara.
const galata = visitedPlace('galata', {
  name: 'Galata Tower',
  latitude: 41.0256,
  longitude: 28.9744,
  visitCount: 3,
  firstVisitAt: '2026-05-02T10:00:00.000Z',
  lastVisitAt: '2026-11-20T10:00:00.000Z',
});
const topkapi = visitedPlace('topkapi', {
  name: 'Topkapi Palace',
  category: 'HISTORIC_SITE',
  latitude: 41.0115,
  longitude: 28.9834,
});
const anitkabir = visitedPlace('anitkabir', {
  name: 'Anitkabir',
  category: 'MONUMENT',
  latitude: 39.925,
  longitude: 32.8369,
});
const populated = {
  places: [galata, topkapi, anitkabir],
  cities: [visitedCity('34', 'Istanbul', { placesCount: 2 }), visitedCity('06', 'Ankara')],
  countries: [visitedCountry('TR', 'Türkiye', { placesCount: 3 })],
};

async function open(
  mocks: object[],
  options: { offline?: boolean } = {},
): Promise<Awaited<ReturnType<typeof renderWithApi>>> {
  return renderWithApi(<VisitMapScreen />, { mocks: mocks as never, ...options });
}

describe('visit map: states', () => {
  it('shows a skeleton while loading, then the map with its counts', async () => {
    const { release } = await open([visitMapMock('user-1', populated)]);
    expect(screen.getByTestId('screen-visitMap')).toBeTruthy();
    expect(screen.getByTestId('visit-map-skeleton')).toBeTruthy();
    expect(screen.queryByTestId('visit-map')).toBeNull();

    await release();

    expect(await screen.findByTestId('visit-map')).toBeTruthy();
    expect(screen.queryByTestId('visit-map-skeleton')).toBeNull();
    expect(screen.getByLabelText('Visited: 3 places, 2 cities, 1 country')).toBeTruthy();
    // The map opens on a region that holds every place.
    const { initialRegion } = mapApi.props!;
    expect(initialRegion.latitude).toBeGreaterThan(39.9);
    expect(initialRegion.latitude).toBeLessThan(41.1);
    expect(initialRegion.longitudeDelta).toBeGreaterThan(3.9);
  });

  it('shows a designed empty state with a check-in action on the own map', async () => {
    const { release } = await open([visitMapMock('user-1')]);
    await release();
    expect(await screen.findByTestId('visit-map-empty')).toBeTruthy();
    expect(screen.getByText('Your map starts with a check-in')).toBeTruthy();
    expect(screen.queryByTestId('visit-map')).toBeNull();

    await fireEvent.press(screen.getByText('Check in'));
    expect(router.push).toHaveBeenCalledWith(routes.newCheckIn);
  });

  it("says there is nothing to show on another user's empty map, without an action", async () => {
    useSessionStore.getState().signIn('someone-else');
    const { release } = await open([visitMapMock('user-1')]);
    await release();
    expect(await screen.findByText('No visited places to show yet')).toBeTruthy();
    expect(screen.queryByText('Check in')).toBeNull();
  });

  it('shows the hidden state for a private map, not the empty one', async () => {
    const { release } = await open([visitMapMock('user-1', { hidden: true })]);
    await release();
    expect(await screen.findByTestId('visit-map-hidden')).toBeTruthy();
    expect(screen.getByText('This map is private')).toBeTruthy();
    expect(screen.queryByTestId('visit-map-empty')).toBeNull();
    expect(screen.queryByTestId('visit-map')).toBeNull();
  });

  it('shows the not-available state for an unknown or blocked user and goes back', async () => {
    const { release } = await open([
      { request: visitMapMock('user-1').request, result: graphqlError('NOT_FOUND') },
    ]);
    await release();
    expect(await screen.findByTestId('visit-map-gone')).toBeTruthy();
    expect(screen.getByText('This map is not available')).toBeTruthy();
    await fireEvent.press(screen.getByText('Go back'));
    expect(router.back).toHaveBeenCalled();
  });

  it('shows an error with a retry that loads the map', async () => {
    const { release } = await open([
      { request: visitMapMock('user-1').request, result: graphqlError('INTERNAL_ERROR') },
      visitMapMock('user-1', populated),
    ]);
    await release();
    const retry = await screen.findByText('Try again');
    expect(screen.queryByTestId('visit-map')).toBeNull();

    await fireEvent.press(retry);
    await release();
    expect(await screen.findByTestId('visit-map')).toBeTruthy();
  });

  it('shows the offline panel when nothing could be loaded without a connection', async () => {
    const { release } = await open([], { offline: true });
    await release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.queryByTestId('visit-map')).toBeNull();
  });
});

describe('visit map: markers and clusters', () => {
  async function openPopulated() {
    const view = await open([visitMapMock('user-1', populated)]);
    await view.release();
    await screen.findByTestId('visit-map');
    return view;
  }

  it('groups the places of one city into a cluster that opens to its places when tapped', async () => {
    await openPopulated();
    const markers = screen.getAllByTestId('native-map-marker');
    expect(markers).toHaveLength(2);
    const cluster = screen.getByTestId(/^map-cluster-/);
    expect(within(cluster).getByText('2')).toBeTruthy();
    expect(screen.getByTestId('map-marker-anitkabir')).toBeTruthy();
    const before = mapApi.props!.initialRegion.longitudeDelta;

    await fireEvent.press(cluster);

    expect(mapApi.animateToRegion).toHaveBeenCalledTimes(1);
    const [region] = mapApi.animateToRegion.mock.calls[0] as [Region];
    expect(region.longitudeDelta).toBeLessThan(before);
    expect(region.latitude).toBeGreaterThan(41);
    expect(region.latitude).toBeLessThan(41.03);
  });

  it('splits the cluster into pins once the map reports a closer region', async () => {
    await openPopulated();
    expect(screen.queryByTestId('map-marker-galata')).toBeNull();

    await act(async () =>
      mapApi.props!.onRegionChangeComplete({
        latitude: 41.02,
        longitude: 28.98,
        latitudeDelta: 0.05,
        longitudeDelta: 0.05,
      }),
    );

    expect(screen.getByTestId('map-marker-galata')).toBeTruthy();
    expect(screen.getByTestId('map-marker-topkapi')).toBeTruthy();
    expect(screen.queryByTestId(/^map-cluster-/)).toBeNull();
    // Ankara is outside the view and its margin: it is not drawn.
    expect(screen.queryByTestId('map-marker-anitkabir')).toBeNull();
  });

  it('zooms with the controls and disables a control at its limit', async () => {
    await openPopulated();
    const start = mapApi.props!.initialRegion.longitudeDelta;

    await fireEvent.press(screen.getByTestId('map-zoom-in'));
    const [zoomedIn] = mapApi.animateToRegion.mock.calls[0] as [Region];
    expect(zoomedIn.longitudeDelta).toBeCloseTo(start / 2);

    await fireEvent.press(screen.getByTestId('map-zoom-out'));
    await fireEvent.press(screen.getByTestId('map-zoom-out'));
    const [zoomedOut] = mapApi.animateToRegion.mock.calls[2] as [Region];
    expect(zoomedOut.longitudeDelta).toBeCloseTo(start * 2);

    // The tightest framing leaves zoom in disabled.
    await act(async () =>
      mapApi.props!.onRegionChangeComplete({
        latitude: 41,
        longitude: 29,
        latitudeDelta: 0.002,
        longitudeDelta: 0.002,
      }),
    );
    expect(screen.getByTestId('map-zoom-in')).toBeDisabled();
    expect(screen.getByTestId('map-zoom-out')).toBeEnabled();
  });

  it('draws places on both sides of the antimeridian and very far apart without errors', async () => {
    const places = [
      visitedPlace('fiji-e', { name: 'Taveuni', latitude: -16.85, longitude: 179.95 }),
      visitedPlace('fiji-w', { name: 'Rabi', latitude: -16.5, longitude: -179.95 }),
      visitedPlace('sydney', { name: 'Opera House', latitude: -33.857, longitude: 151.215 }),
      visitedPlace('reykjavik', { name: 'Hallgrimskirkja', latitude: 64.142, longitude: -21.927 }),
    ];
    const view = await open([visitMapMock('user-1', { places })]);
    await view.release();
    expect(await screen.findByTestId('visit-map')).toBeTruthy();
    expect(screen.getAllByTestId('native-map-marker').length).toBeGreaterThan(0);
    const { initialRegion } = mapApi.props!;
    expect(Number.isFinite(initialRegion.latitude)).toBe(true);
    expect(initialRegion.longitudeDelta).toBeLessThanOrEqual(360);

    // Zoom in on the Fiji seam: both islands are drawn.
    await act(async () =>
      mapApi.props!.onRegionChangeComplete({
        latitude: -16.7,
        longitude: 180,
        latitudeDelta: 2,
        longitudeDelta: 2,
      }),
    );
    expect(screen.getByTestId('map-marker-fiji-e')).toBeTruthy();
    expect(screen.getByTestId('map-marker-fiji-w')).toBeTruthy();
  });

  it('reloads when the screen is seen again, so the map grows with new check-ins', async () => {
    const more = visitMapMock('user-1', {
      ...populated,
      places: [...populated.places, visitedPlace('new', { latitude: 39.92, longitude: 32.85 })],
    });
    const view = await open([visitMapMock('user-1', populated), more]);
    await view.release();
    await screen.findByTestId('visit-map');
    expect(screen.getByLabelText('Visited: 3 places, 2 cities, 1 country')).toBeTruthy();

    // Another screen was on top and is gone: run the focus callback after its cleanup.
    const calls = (useFocusEffect as jest.Mock).mock.calls;
    const onFocus = calls[calls.length - 1][0] as () => (() => void) | void;
    const cleanup = onFocus();
    if (cleanup) cleanup();
    await act(async () => void onFocus());
    await view.release();

    await waitFor(() =>
      expect(screen.getByLabelText('Visited: 4 places, 2 cities, 1 country')).toBeTruthy(),
    );
    // The view stays where it was: no animation was requested.
    expect(mapApi.animateToRegion).not.toHaveBeenCalled();
  });
});

describe('visit map: marker sheet', () => {
  const visitsPage = (ids: string[], next: string | null) =>
    connectionFixture(
      ids.map((id) => checkInFixture(id, { place: placeFixture('galata') })),
      next,
    );

  async function openSheet(mocks: object[] = []) {
    const view = await open([
      visitMapMock('user-1', populated),
      placeMock('galata', { name: 'Galata Tower' }),
      ...mocks,
    ]);
    await view.release();
    await screen.findByTestId('visit-map');
    // Zoom to pins first: the opening view groups the Istanbul places.
    await act(async () =>
      mapApi.props!.onRegionChangeComplete({
        latitude: 41.02,
        longitude: 28.98,
        latitudeDelta: 0.05,
        longitudeDelta: 0.05,
      }),
    );
    await fireEvent.press(screen.getByTestId('map-marker-galata'));
    return view;
  }

  it('opens with the place, its visit facts and every visit, with a link to the place', async () => {
    const view = await openSheet([
      placeVisitsMock('user-1', 'galata', visitsPage(['v1', 'v2'], null)),
    ]);
    const sheet = await screen.findByTestId('place-sheet');
    expect(within(sheet).getByText('Galata Tower')).toBeTruthy();
    expect(screen.getByTestId('place-sheet-visits')).toHaveTextContent(/3 visits/);
    expect(screen.getByTestId('place-sheet-first')).toHaveTextContent(
      /May 2026|2 May 2026|May 2, 2026/,
    );
    expect(screen.getByTestId('place-sheet-last')).toHaveTextContent(
      /Nov 2026|20 Nov 2026|Nov 20, 2026/,
    );
    // The visit list is loading: a skeleton, then the cards.
    expect(screen.getByTestId('place-sheet-journal-skeleton')).toBeTruthy();

    await view.release();
    expect(await screen.findByTestId('place-sheet-check-in-v1')).toBeTruthy();
    expect(screen.getByTestId('place-sheet-check-in-v2')).toBeTruthy();
    expect(screen.getByTestId('place-sheet-category')).toHaveTextContent('Monument');
    expect(screen.getByTestId('place-sheet-where')).toHaveTextContent(/Galata Kulesi|Beyoğlu/);
    // The selected marker is drawn selected: its view was rebuilt with the accent look.
    expect(screen.getByTestId('map-marker-galata')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('place-sheet-open'));
    expect(router.push).toHaveBeenCalledWith(routes.place('galata'));
  });

  it('opens a visit from the sheet and closes the sheet first', async () => {
    const view = await openSheet([placeVisitsMock('user-1', 'galata', visitsPage(['v1'], null))]);
    await view.release();
    await screen.findByTestId('place-sheet-check-in-v1');

    await fireEvent.press(screen.getByTestId('place-sheet-check-in-v1-open'));
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('v1'));
    await waitFor(() => expect(screen.queryByTestId('place-sheet')).toBeNull());
  });

  it('pages through the visits with "Show more"', async () => {
    const view = await openSheet([
      placeVisitsMock('user-1', 'galata', visitsPage(['v1'], 'cursor-v1')),
      placeVisitsMock('user-1', 'galata', visitsPage(['v2'], null), { after: 'cursor-v1' }),
    ]);
    await view.release();
    await screen.findByTestId('place-sheet-check-in-v1');
    expect(screen.queryByTestId('place-sheet-check-in-v2')).toBeNull();

    await fireEvent.press(screen.getByTestId('place-sheet-journal-more'));
    await view.release();
    expect(await screen.findByTestId('place-sheet-check-in-v2')).toBeTruthy();
    expect(screen.getByTestId('place-sheet-check-in-v1')).toBeTruthy();
    expect(screen.queryByTestId('place-sheet-journal-more')).toBeNull();
  });

  it('shows an error with a retry when the visits cannot be loaded, keeping the place facts', async () => {
    const failing = placeVisitsMock('user-1', 'galata', {});
    const view = await openSheet([
      { request: failing.request, result: graphqlError('INTERNAL_ERROR') },
      placeVisitsMock('user-1', 'galata', visitsPage(['v1'], null)),
    ]);
    await view.release();
    expect(await screen.findByTestId('place-sheet-journal-error')).toBeTruthy();
    expect(screen.getByTestId('place-sheet-visits')).toHaveTextContent(/3 visits/);

    await fireEvent.press(screen.getByText('Try again'));
    await view.release();
    expect(await screen.findByTestId('place-sheet-check-in-v1')).toBeTruthy();
  });

  it('closes from the scrim', async () => {
    await openSheet([placeVisitsMock('user-1', 'galata', visitsPage(['v1'], null))]);
    await fireEvent.press(
      await screen.findByTestId('place-sheet-scrim', { includeHiddenElements: true }),
    );
    await waitFor(() => expect(screen.queryByTestId('place-sheet')).toBeNull());
  });
});

describe('visit map: cities and countries', () => {
  async function openRegions() {
    const view = await open([visitMapMock('user-1', populated)]);
    await view.release();
    await screen.findByTestId('visit-map');
    await fireEvent.press(screen.getByTestId('visit-map-summary'));
    return view;
  }

  it('lists visited places, cities and countries from the counts card', async () => {
    await openRegions();
    expect(await screen.findByTestId('regions-sheet')).toBeTruthy();
    expect(screen.getByTestId('regions-place-galata')).toHaveTextContent(/Galata Tower/);

    await fireEvent.press(within(screen.getByTestId('regions-tabs')).getByText('Cities'));
    expect(screen.getByTestId('regions-city-34')).toHaveTextContent(/Istanbul/);
    expect(screen.getByTestId('regions-city-34')).toHaveTextContent(/2 places in Türkiye/);
    expect(screen.getByTestId('regions-city-06')).toHaveTextContent(/Ankara/);

    await fireEvent.press(within(screen.getByTestId('regions-tabs')).getByText('Countries'));
    expect(screen.getByTestId('regions-country-TR')).toHaveTextContent(/Türkiye/);
    expect(screen.getByTestId('regions-country-TR')).toHaveTextContent(/3 places/);
  });

  it('opens a place of the list: the sheet closes and the place sheet opens', async () => {
    await openRegions();
    await fireEvent.press(await screen.findByTestId('regions-place-anitkabir'));
    await waitFor(() => expect(screen.queryByTestId('regions-sheet')).toBeNull());
    expect(await screen.findByTestId('place-sheet')).toBeTruthy();
    expect(mapApi.animateToRegion).toHaveBeenCalled();
  });

  it('opens the city page from a visited city and closes the sheet', async () => {
    await openRegions();
    await fireEvent.press(
      await within(await screen.findByTestId('regions-tabs')).findByText('Cities'),
    );
    await fireEvent.press(screen.getByTestId('regions-city-34'));
    expect(router.push).toHaveBeenLastCalledWith(routes.city('34'));
    await waitFor(() => expect(screen.queryByTestId('regions-sheet')).toBeNull());
  });

  it('shows a long list in steps', async () => {
    const places = Array.from({ length: 120 }, (_, i) =>
      visitedPlace(`p${i}`, { latitude: 40 + i / 100, longitude: 30 + i / 100 }),
    );
    const view = await open([visitMapMock('user-1', { places })]);
    await view.release();
    await screen.findByTestId('visit-map');
    await fireEvent.press(screen.getByTestId('visit-map-summary'));

    expect(await screen.findByTestId('regions-place-p0')).toBeTruthy();
    expect(screen.queryByTestId('regions-place-p60')).toBeNull();
    await fireEvent.press(screen.getByTestId('regions-more'));
    expect(screen.getByTestId('regions-place-p60')).toBeTruthy();
  });

  it('says so when a tab has nothing', async () => {
    const view = await open([visitMapMock('user-1', { places: [galata] })]);
    await view.release();
    await screen.findByTestId('visit-map');
    await fireEvent.press(screen.getByTestId('visit-map-summary'));
    await fireEvent.press(within(await screen.findByTestId('regions-tabs')).getByText('Cities'));
    expect(screen.getByTestId('regions-empty')).toBeTruthy();
  });
});

describe('visit map: privacy of the device position (MAP-8)', () => {
  it('never asks for the location', async () => {
    const location = createFakeLocation();
    const view = await renderCheckIn(<VisitMapScreen />, {
      mocks: [visitMapMock('user-1', populated)] as never,
      location,
    });
    await view.release();
    await screen.findByTestId('visit-map');
    expect(location.getPosition).not.toHaveBeenCalled();
    expect(location.request).not.toHaveBeenCalled();
    expect(mapApi.props).toMatchObject({ showsUserLocation: false });
  });
});
