import { View } from 'react-native';

import type { spacing as spacingTokens } from '../theme/layout';
import { useTheme } from '../theme/theme-provider';

export type SpacerProps = {
  /** Spacing token. Omit to fill the remaining space in a flex container. */
  size?: keyof typeof spacingTokens;
  horizontal?: boolean;
};

/** Empty space from the spacing scale (or flexible space when no size is given). */
export function Spacer({ size, horizontal = false }: SpacerProps) {
  const { spacing } = useTheme();
  const dimension =
    size === undefined
      ? { flex: 1 }
      : horizontal
        ? { width: spacing[size] }
        : { height: spacing[size] };
  return (
    <View
      testID="spacer"
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={dimension}
    />
  );
}
