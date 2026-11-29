import { ApolloClient } from '@apollo/client';
import { MockLink } from '@apollo/client/testing';
import path from 'node:path';
import { AccessibilityInfo } from 'react-native';

import { fireEvent, renderRouter, screen, waitFor } from 'expo-router/testing-library';

import { createAppCache } from '@/lib/apollo';
import { preloadRoutes } from '@/features/shell/preload-routes';
import { initI18n } from '@/lib/i18n';
import { NearbyPlacesDocument } from '@/features/places/places-operations';

import { createTestRuntime as mockCreateTestRuntime } from '../auth/test-utils';
import { useSessionStore } from '../auth/session-store';
import { CheckInRulesDocument, CreateCheckInDocument } from './checkin-operations';
import { useComposeStore } from './compose-store';
import {
  createFakeLocation,
  defaultPosition,
  placeFixture,
  resultFixture,
  rulesFixture,
  type FakeLocation,
} from './test-utils';

initI18n('en');

let mockClient: ApolloClient | undefined;
let mockLocation: FakeLocation;
jest.mock('../auth/api-runtime', () => ({
  createAppApiRuntime: () => mockCreateTestRuntime({ client: mockClient }),
}));
jest.mock('@/lib/location/expo-location-service', () => ({
  createExpoLocationService: () => mockLocation,
}));
jest.mock('@/lib/uuid', () => ({ newUuid: () => 'req-flow' }));
jest.mock('@/ui/theme/fonts', () => ({ useAppFonts: () => ({ ready: true, failed: false }) }));
jest.mock('expo-splash-screen', () => ({
  preventAutoHideAsync: jest.fn(() => Promise.resolve()),
  hideAsync: jest.fn(() => Promise.resolve()),
}));

// Absolute and derived from this file (see TESTING section 7).
const appRoot = path.resolve(__dirname, '../../../app');
preloadRoutes(appRoot);

const input = {
  clientRequestId: 'req-flow',
  placeId: 'place-1',
  position: {
    latitude: defaultPosition.latitude,
    longitude: defaultPosition.longitude,
    accuracyMeters: 8,
    isMocked: false,
  },
  mediaIds: [],
};

function serveFlow() {
  mockLocation = createFakeLocation();
  const createCheckIn = jest.fn(() => ({
    data: {
      createCheckIn: resultFixture({
        points: {
          __typename: 'PointsBreakdown',
          total: 100,
          lines: [{ reason: 'CHECKIN_BASE', amount: 100 }],
        },
      }),
    },
  }));
  mockClient = new ApolloClient({
    link: new MockLink([
      {
        request: {
          query: NearbyPlacesDocument,
          variables: {
            position: { latitude: input.position.latitude, longitude: input.position.longitude },
          },
        },
        result: {
          data: {
            nearbyPlaces: [
              { __typename: 'NearbyPlace', distanceMeters: 90, place: placeFixture('place-1') },
            ],
          },
        },
        maxUsageCount: Number.POSITIVE_INFINITY,
      },
      {
        request: { query: CheckInRulesDocument },
        result: { data: { checkInRules: rulesFixture } },
        maxUsageCount: Number.POSITIVE_INFINITY,
      },
      {
        request: { query: CreateCheckInDocument, variables: { input } },
        result: createCheckIn,
      },
    ]),
    cache: createAppCache(),
  });
  return createCheckIn;
}

/** Home first, then the central action: the flow is a modal above the tabs. */
async function openFlow() {
  await renderRouter(appRoot);
  await fireEvent.press(await screen.findByTestId('tab-check-in'));
}

let reduceMotionSpy: jest.SpyInstance | undefined;
beforeEach(() => {
  // Reduce motion on: the points total is final at once instead of counting up.
  reduceMotionSpy = jest.spyOn(AccessibilityInfo, 'isReduceMotionEnabled').mockResolvedValue(true);
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
  useComposeStore.getState().reset();
});
afterEach(() => {
  reduceMotionSpy?.mockRestore();
  useSessionStore.setState({ status: 'loading', userId: null });
  mockClient = undefined;
});

describe('check-in flow, end to end through the router', () => {
  it('goes from the nearby list to compose and to the result, and cannot go back to compose', async () => {
    const createCheckIn = serveFlow();
    await openFlow();

    await fireEvent.press(await screen.findByTestId('place-place-1'));
    expect(await screen.findByTestId('screen-compose')).toBeTruthy();
    expect(screen).toHavePathname('/new-check-in/compose');
    // The place came from the nearby list's cache: no second request for it.
    expect(await screen.findByTestId('compose-submit')).toBeTruthy();
    expect(screen.getByText('Galata Tower')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('compose-submit'));
    expect(await screen.findByText('Check-in shared')).toBeTruthy();
    expect(screen).toHavePathname('/new-check-in/result');
    expect(createCheckIn).toHaveBeenCalledTimes(1);
    // The total counts up to the server's number.
    await waitFor(() => expect(screen.getByTestId('result-points-total')).toHaveTextContent('100'));
    // Compose was replaced by the result: nothing to go back to inside the flow.
    expect(screen.queryByTestId('compose-submit')).toBeNull();
  });

  it('closes the flow from the result and starts the next check-in clean', async () => {
    serveFlow();
    await openFlow();
    await fireEvent.press(await screen.findByTestId('place-place-1'));
    await fireEvent.press(await screen.findByTestId('compose-submit'));
    await screen.findByText('Check-in shared');

    await fireEvent.press(screen.getByTestId('result-done'));
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
    await waitFor(() => expect(useComposeStore.getState().session).toBeNull());
    expect(useComposeStore.getState().result).toBeNull();
  });

  it('closes the flow from compose without asking when nothing was written', async () => {
    serveFlow();
    await openFlow();
    await fireEvent.press(await screen.findByTestId('place-place-1'));
    await screen.findByTestId('compose-submit');
    await fireEvent.press(screen.getByTestId('check-in-flow-close'));
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
    expect(screen.queryByText('Discard this draft?')).toBeNull();
    await waitFor(() => expect(useComposeStore.getState().session).toBeNull());
  });

  it('asks before closing compose with a draft, keeps it on "Keep writing", drops it on "Discard draft"', async () => {
    serveFlow();
    await openFlow();
    await fireEvent.press(await screen.findByTestId('place-place-1'));
    await screen.findByTestId('compose-submit');
    await fireEvent.changeText(screen.getByTestId('compose-caption'), 'draft');

    await fireEvent.press(screen.getByTestId('check-in-flow-close'));
    expect(await screen.findByText('Discard this draft?')).toBeTruthy();
    expect(screen).toHavePathname('/new-check-in/compose');

    await fireEvent.press(screen.getByRole('button', { name: 'Keep writing' }));
    await waitFor(() => expect(screen.queryByText('Discard this draft?')).toBeNull());
    expect(screen).toHavePathname('/new-check-in/compose');
    expect(useComposeStore.getState().session?.caption).toBe('draft');

    await fireEvent.press(screen.getByTestId('check-in-flow-close'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Discard draft' }));
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
    await waitFor(() => expect(useComposeStore.getState().session).toBeNull());
  });

  it('goes back from compose to the nearby list with Change place', async () => {
    serveFlow();
    await openFlow();
    await fireEvent.press(await screen.findByTestId('place-place-1'));
    await fireEvent.press(await screen.findByTestId('compose-change-place'));
    expect(await screen.findByTestId('place-place-1')).toBeTruthy();
    expect(screen).toHavePathname('/new-check-in');
  });
});
