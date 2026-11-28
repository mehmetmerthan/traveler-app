import { use } from 'react';
import { SafeAreaInsetsContext, type EdgeInsets } from 'react-native-safe-area-context';

const noInsets: EdgeInsets = { top: 0, right: 0, bottom: 0, left: 0 };

/**
 * Safe-area insets that fall back to zero when no SafeAreaProvider is mounted (tests, previews).
 * Expo Router mounts the provider in the app, so real insets are used there.
 */
export function useInsets(): EdgeInsets {
  return use(SafeAreaInsetsContext) ?? noInsets;
}
