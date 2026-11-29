/**
 * What a push message tells the app (API_CONTRACT section 11): the id of the notification it
 * announces. The type is informational; routing always comes from the server's `target`.
 */
export type PushPayload = { notificationId: string; type: string | null };

/** Reads the `data` of a push message; `null` when it is not one of ours. */
export function parsePushPayload(data: unknown): PushPayload | null {
  if (typeof data !== 'object' || data === null) return null;
  const { notificationId, type } = data as Record<string, unknown>;
  if (typeof notificationId !== 'string' || notificationId.length === 0) return null;
  return { notificationId, type: typeof type === 'string' ? type : null };
}

/** Subscriptions return a function that removes the listener. */
export type Unsubscribe = () => void;

/**
 * Push messaging behind a small interface (TESTING section 5): only the Expo adapter touches
 * `expo-notifications`; tests provide a fake through `PushProvider`.
 */
export interface PushService {
  /**
   * Shows foreground messages as a banner and creates the Android channel. Safe to call often.
   * Never asks for the permission.
   */
  prepare: () => Promise<void>;
  /**
   * The Expo push token of this device, or `null` when there is none: no EAS project id or
   * Firebase configuration (H-003, H-004), a simulator, or no permission. Never shows a dialog.
   */
  getToken: () => Promise<string | null>;
  /** The system rotated the device token: the Expo token must be read and registered again. */
  onTokenChange: (listener: () => void) => Unsubscribe;
  /** A push arrived while the app is open. */
  onReceived: (listener: (payload: PushPayload | null) => void) => Unsubscribe;
  /** The user tapped a push while the app was running or in the background (warm start). */
  onTap: (listener: (payload: PushPayload) => void) => Unsubscribe;
  /**
   * The tap that launched the app (cold start), once: the system record is cleared so it is
   * never handled twice. `null` when the app was opened any other way.
   */
  takeLaunchTap: () => Promise<PushPayload | null>;
}
