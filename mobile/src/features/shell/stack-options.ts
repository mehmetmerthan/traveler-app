import type { NativeStackNavigationOptions } from 'expo-router';

import { useTheme } from '@/ui';

/**
 * Header options shared by every pushed screen (DESIGN_SYSTEM section 10): canvas background,
 * no shadow, title in the display family, back chevron in `primary`. Titles come from the
 * screens themselves (see `PlaceholderScreen`).
 */
export function useStackScreenOptions(): NativeStackNavigationOptions {
  const { colors, textStyles } = useTheme();
  return {
    headerShown: true,
    headerShadowVisible: false,
    headerBackButtonDisplayMode: 'minimal',
    headerTintColor: colors.primary,
    headerStyle: { backgroundColor: colors.canvas },
    headerTitleStyle: {
      color: colors.textPrimary,
      fontFamily: textStyles.title3.fontFamily,
      fontSize: textStyles.title3.fontSize,
    },
    contentStyle: { backgroundColor: colors.canvas },
  };
}
