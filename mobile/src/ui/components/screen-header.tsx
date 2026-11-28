import type { ReactNode } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';

import { useTheme } from '../theme/theme-provider';
import { Text } from './text';

export type ScreenHeaderProps = {
  title: string;
  /** `display` for the Home wordmark, `title1` (default) for the other tab screens. */
  variant?: 'display' | 'title1';
  /** Actions on the right, for example icon buttons. */
  trailing?: ReactNode;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Title row of a tab screen, which has no native header: title left, actions right. */
export function ScreenHeader({
  title,
  variant = 'title1',
  trailing,
  testID,
  style,
}: ScreenHeaderProps) {
  const { spacing, sizes } = useTheme();
  return (
    <View
      testID={testID}
      style={[
        {
          flexDirection: 'row',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: spacing.md,
          minHeight: sizes.touchTarget,
          paddingTop: spacing.sm,
          paddingBottom: spacing.md,
        },
        style,
      ]}
    >
      <Text variant={variant} accessibilityRole="header" style={{ flexShrink: 1 }}>
        {title}
      </Text>
      {trailing ? (
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}>
          {trailing}
        </View>
      ) : null}
    </View>
  );
}
