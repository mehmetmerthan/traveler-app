import type { ReactNode } from 'react';
import { View } from 'react-native';
import { SafeAreaInsetsContext } from 'react-native-safe-area-context';

import { useIsOffline } from '@/lib/connectivity';
import { OfflineBanner, useTheme } from '@/ui';
import { useInsets } from '@/ui/components/use-insets';

/**
 * Wraps the app: while the device is offline a warning banner sits above everything (QLT-4).
 * It occupies the status-bar area itself, so the content below is told the top inset is zero
 * and does not pad for the status bar a second time.
 */
export function ConnectivityBanner({ children }: { children: ReactNode }) {
  const offline = useIsOffline();
  const insets = useInsets();
  const { colors } = useTheme();

  if (!offline) return <>{children}</>;
  return (
    <View style={{ flex: 1 }}>
      <View style={{ paddingTop: insets.top, backgroundColor: colors.warningSoft }}>
        <OfflineBanner visible testID="offline-banner" />
      </View>
      <SafeAreaInsetsContext value={{ ...insets, top: 0 }}>
        <View style={{ flex: 1 }}>{children}</View>
      </SafeAreaInsetsContext>
    </View>
  );
}
