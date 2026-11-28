import * as ImagePicker from 'expo-image-picker';
import * as Location from 'expo-location';
import * as Notifications from 'expo-notifications';

import {
  createCameraPermission,
  createLocationPermission,
  createNotificationPermission,
  createPhotoLibraryPermission,
  toPermissionState,
} from './permissions';

jest.mock('expo-location', () => ({
  getForegroundPermissionsAsync: jest.fn(),
  requestForegroundPermissionsAsync: jest.fn(),
}));
jest.mock('expo-image-picker', () => ({
  getCameraPermissionsAsync: jest.fn(),
  requestCameraPermissionsAsync: jest.fn(),
  getMediaLibraryPermissionsAsync: jest.fn(),
  requestMediaLibraryPermissionsAsync: jest.fn(),
}));
jest.mock('expo-notifications', () => ({
  getPermissionsAsync: jest.fn(),
  requestPermissionsAsync: jest.fn(),
}));

const granted = { status: 'granted', granted: true, canAskAgain: true };
const undetermined = { status: 'undetermined', granted: false, canAskAgain: true };
const denied = { status: 'denied', granted: false, canAskAgain: true };
const blocked = { status: 'denied', granted: false, canAskAgain: false };

describe('toPermissionState', () => {
  it('maps the four states', () => {
    expect(toPermissionState(granted)).toBe('granted');
    expect(toPermissionState(undetermined)).toBe('undetermined');
    expect(toPermissionState(denied)).toBe('denied');
    expect(toPermissionState(blocked)).toBe('blocked');
  });
});

describe.each([
  [
    'location',
    createLocationPermission,
    Location.getForegroundPermissionsAsync,
    Location.requestForegroundPermissionsAsync,
  ],
  [
    'camera',
    createCameraPermission,
    ImagePicker.getCameraPermissionsAsync,
    ImagePicker.requestCameraPermissionsAsync,
  ],
  [
    'photos',
    createPhotoLibraryPermission,
    ImagePicker.getMediaLibraryPermissionsAsync,
    ImagePicker.requestMediaLibraryPermissionsAsync,
  ],
  [
    'notifications',
    createNotificationPermission,
    Notifications.getPermissionsAsync,
    Notifications.requestPermissionsAsync,
  ],
] as const)('%s permission', (kind, create, getMock, requestMock) => {
  const get = getMock as unknown as jest.Mock;
  const request = requestMock as unknown as jest.Mock;
  beforeEach(() => {
    get.mockReset();
    request.mockReset();
  });

  it('reads the state without asking', async () => {
    get.mockResolvedValue(undetermined);
    const helper = create();
    expect(helper.kind).toBe(kind);
    expect(await helper.get()).toBe('undetermined');
    expect(request).not.toHaveBeenCalled();
  });

  it('asks when undetermined or denied and returns the resulting state', async () => {
    get.mockResolvedValue(undetermined);
    request.mockResolvedValue(granted);
    expect(await create().request()).toBe('granted');

    get.mockResolvedValue(denied);
    request.mockResolvedValue(blocked);
    expect(await create().request()).toBe('blocked');
  });

  it('never shows a dialog once blocked or granted', async () => {
    get.mockResolvedValue(blocked);
    expect(await create().request()).toBe('blocked');
    get.mockResolvedValue(granted);
    expect(await create().request()).toBe('granted');
    expect(request).not.toHaveBeenCalled();
  });
});
