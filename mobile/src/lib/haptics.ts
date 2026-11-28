import * as Haptics from 'expo-haptics';

/**
 * Haptic feedback behind a tiny module so components and tests never touch the native module.
 * Failures (no haptic engine, simulators) are ignored: haptics are never essential.
 */
export function successHaptic(): Promise<void> {
  return Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => undefined);
}
