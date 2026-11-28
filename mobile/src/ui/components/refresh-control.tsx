import { RefreshControl } from 'react-native';

import type { ColorToken } from '../theme/colors';
import { useTheme } from '../theme/theme-provider';

export type ThemedRefreshControlProps = {
  refreshing: boolean;
  onRefresh: () => void;
};

/** Token colors for the pull-to-refresh indicator on both platforms. */
export function refreshColors(colors: Record<ColorToken, string>) {
  return {
    tintColor: colors.primary,
    colors: [colors.primary],
    progressBackgroundColor: colors.surface,
  };
}

/** Pull-to-refresh indicator with token colors; pass it as `refreshControl` to a list or Screen. */
export function ThemedRefreshControl({ refreshing, onRefresh }: ThemedRefreshControlProps) {
  const { colors } = useTheme();
  return (
    <RefreshControl refreshing={refreshing} onRefresh={onRefresh} {...refreshColors(colors)} />
  );
}
