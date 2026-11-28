import type { ReactNode } from 'react';
import type { StyleProp, ViewStyle } from 'react-native';

import type { spacing as spacingTokens } from '../theme/layout';
import { useTheme } from '../theme/theme-provider';
import { Surface } from './surface';
import { Touchable } from './touchable';

export type CardProps = {
  children?: ReactNode;
  padding?: keyof typeof spacingTokens | 'none';
  /** Makes the whole card pressable (scale feedback, button role). */
  onPress?: () => void;
  accessibilityLabel?: string;
  accessibilityHint?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** The card family base: white surface, `md` radius, `low` elevation. Compose content inside. */
export function Card({
  children,
  padding = 'lg',
  onPress,
  accessibilityLabel,
  accessibilityHint,
  testID,
  style,
}: CardProps) {
  const { colors, radii, spacing, elevation } = useTheme();

  if (onPress) {
    return (
      <Touchable
        testID={testID}
        accessibilityRole="button"
        accessibilityLabel={accessibilityLabel}
        accessibilityHint={accessibilityHint}
        onPress={onPress}
        feedback="scale"
        style={[
          {
            backgroundColor: colors.surface,
            borderRadius: radii.md,
            borderCurve: 'continuous',
            padding: padding === 'none' ? 0 : spacing[padding],
            boxShadow: elevation.low,
          },
          style,
        ]}
      >
        {children}
      </Touchable>
    );
  }

  return (
    <Surface
      testID={testID}
      tone="surface"
      radius="md"
      elevation="low"
      padding={padding}
      accessibilityLabel={accessibilityLabel}
      style={style}
    >
      {children}
    </Surface>
  );
}
