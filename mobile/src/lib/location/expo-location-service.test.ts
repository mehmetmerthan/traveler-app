import * as Location from 'expo-location';

import { createExpoLocationService } from './expo-location-service';
import { LocationError } from './location-port';

jest.mock('expo-location', () => ({
  Accuracy: { High: 4 },
  getForegroundPermissionsAsync: jest.fn(),
  requestForegroundPermissionsAsync: jest.fn(),
  hasServicesEnabledAsync: jest.fn(),
  getCurrentPositionAsync: jest.fn(),
}));

const mocked = Location as jest.Mocked<typeof Location>;
const granted = { status: 'granted', granted: true, canAskAgain: true };

beforeEach(() => {
  jest.clearAllMocks();
  mocked.getForegroundPermissionsAsync.mockResolvedValue(granted as never);
  mocked.hasServicesEnabledAsync.mockResolvedValue(true);
});

async function reasonOf(promise: Promise<unknown>) {
  try {
    await promise;
  } catch (error) {
    return error instanceof LocationError ? error.reason : 'not-a-location-error';
  }
  return 'no-error';
}

describe('Expo location service', () => {
  it('reads a position with accuracy and the mocked flag', async () => {
    mocked.getCurrentPositionAsync.mockResolvedValue({
      coords: { latitude: 41.0, longitude: 29.0, accuracy: 12.5 },
      mocked: true,
    } as never);
    await expect(createExpoLocationService().getPosition()).resolves.toEqual({
      latitude: 41.0,
      longitude: 29.0,
      accuracyMeters: 12.5,
      isMocked: true,
    });
  });

  it('reports no accuracy as null and a missing mocked flag (iOS) as not mocked', async () => {
    mocked.getCurrentPositionAsync.mockResolvedValue({
      coords: { latitude: 1, longitude: 2, accuracy: null },
    } as never);
    await expect(createExpoLocationService().getPosition()).resolves.toMatchObject({
      accuracyMeters: null,
      isMocked: false,
    });
  });

  it('fails with permission when access is not granted, without asking again', async () => {
    mocked.getForegroundPermissionsAsync.mockResolvedValue({
      status: 'denied',
      granted: false,
      canAskAgain: false,
    } as never);
    expect(await reasonOf(createExpoLocationService().getPosition())).toBe('permission');
    expect(mocked.requestForegroundPermissionsAsync).not.toHaveBeenCalled();
  });

  it('fails with services-disabled when location is switched off', async () => {
    mocked.hasServicesEnabledAsync.mockResolvedValue(false);
    expect(await reasonOf(createExpoLocationService().getPosition())).toBe('services-disabled');
  });

  it('fails with unavailable when the read throws', async () => {
    mocked.getCurrentPositionAsync.mockRejectedValue(new Error('no fix'));
    expect(await reasonOf(createExpoLocationService().getPosition())).toBe('unavailable');
  });

  it('fails with timeout when no fix arrives in time', async () => {
    jest.useFakeTimers();
    try {
      mocked.getCurrentPositionAsync.mockReturnValue(new Promise(() => undefined));
      const result = reasonOf(createExpoLocationService().getPosition());
      await jest.advanceTimersByTimeAsync(60000);
      expect(await result).toBe('timeout');
    } finally {
      jest.useRealTimers();
    }
  });
});
