import { View, type StyleProp, type ViewStyle } from 'react-native';

import type { spacing as spacingTokens } from '../theme/layout';
import { useTheme } from '../theme/theme-provider';

export type DividerProps = {
  /** Left inset in spacing tokens, for dividers that start after a leading icon or avatar. */
  inset?: keyof typeof spacingTokens | 'none';
  style?: StyleProp<ViewStyle>;
};

/** Hairline separator in `borderSubtle`; invisible to assistive technology. */
export function Divider({ inset = 'none', style }: DividerProps) {
  const { colors, borderWidths, spacing } = useTheme();
  return (
    <View
      testID="divider"
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={[
        {
          height: borderWidths.hairline,
          backgroundColor: colors.borderSubtle,
          marginLeft: inset === 'none' ? 0 : spacing[inset],
        },
        style,
      ]}
    />
  );
}
