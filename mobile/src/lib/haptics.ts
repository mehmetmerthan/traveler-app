import * as Haptics from 'expo-haptics';

/**
 * Haptic feedback behind a tiny module so components and tests never touch the native module.
 * Failures (no haptic engine, simulators) are ignored: haptics are never essential.
 */
export function successHaptic(): Promise<void> {
  return Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => undefined);
}

/** A light tap for a small confirmed choice such as a like. Never fires when removing it. */
export function lightHaptic(): Promise<void> {
  return Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => undefined);
}
