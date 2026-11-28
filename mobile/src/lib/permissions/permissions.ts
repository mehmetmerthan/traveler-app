import * as ImagePicker from 'expo-image-picker';
import * as Location from 'expo-location';
import * as Notifications from 'expo-notifications';
import { Linking } from 'react-native';

/**
 * `undetermined`: never asked. `denied`: refused, the system can still ask again.
 * `blocked`: refused for good, only the system settings can change it.
 */
export type PermissionState = 'granted' | 'denied' | 'blocked' | 'undetermined';

export type PermissionKind = 'location' | 'camera' | 'photos' | 'notifications';

/** One capability's permission. Native modules stay behind this interface (TESTING section 5). */
export interface PermissionHelper {
  kind: PermissionKind;
  /** Current state without showing any dialog. */
  get: () => Promise<PermissionState>;
  /** Shows the system dialog when the state allows it; resolves the resulting state. */
  request: () => Promise<PermissionState>;
}

/** The subset of Expo's `PermissionResponse` the mapping needs. */
export type NativePermissionResponse = {
  status: string;
  granted: boolean;
  canAskAgain: boolean;
};

/** Maps an Expo permission response onto the four states used by the app. */
export function toPermissionState(response: NativePermissionResponse): PermissionState {
  if (response.granted) return 'granted';
  if (response.status === 'undetermined') return 'undetermined';
  return response.canAskAgain ? 'denied' : 'blocked';
}

function helper(
  kind: PermissionKind,
  get: () => Promise<NativePermissionResponse>,
  request: () => Promise<NativePermissionResponse>,
): PermissionHelper {
  return {
    kind,
    get: async () => toPermissionState(await get()),
    request: async () => {
      const before = toPermissionState(await get());
      // Asking again is pointless once blocked: the system shows nothing.
      if (before === 'granted' || before === 'blocked') return before;
      return toPermissionState(await request());
    },
  };
}

/** Foreground location only (PERM-3); the app never asks for background location. */
export function createLocationPermission(): PermissionHelper {
  return helper(
    'location',
    () => Location.getForegroundPermissionsAsync(),
    () => Location.requestForegroundPermissionsAsync(),
  );
}

export function createCameraPermission(): PermissionHelper {
  return helper(
    'camera',
    () => ImagePicker.getCameraPermissionsAsync(),
    () => ImagePicker.requestCameraPermissionsAsync(),
  );
}

/**
 * Photo library access. Picking photos through the system picker needs no permission, so the
 * image helper does not ask for it; this exists for features that read the library directly.
 */
export function createPhotoLibraryPermission(): PermissionHelper {
  return helper(
    'photos',
    () => ImagePicker.getMediaLibraryPermissionsAsync(),
    () => ImagePicker.requestMediaLibraryPermissionsAsync(),
  );
}

/** Notification permission only; registering a push token belongs to P4-09. */
export function createNotificationPermission(): PermissionHelper {
  return helper(
    'notifications',
    () => Notifications.getPermissionsAsync(),
    () => Notifications.requestPermissionsAsync(),
  );
}

/** Opens the app's page in the system settings. */
export function openAppSettings(): Promise<void> {
  return Linking.openSettings();
}

/** The default helpers, one per capability. */
export const permissions = {
  location: createLocationPermission(),
  camera: createCameraPermission(),
  photos: createPhotoLibraryPermission(),
  notifications: createNotificationPermission(),
} as const;
