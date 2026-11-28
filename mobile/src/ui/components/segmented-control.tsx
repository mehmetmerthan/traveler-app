import { View, type StyleProp, type ViewStyle } from 'react-native';

import { useTheme } from '../theme/theme-provider';
import { Text } from './text';
import { Touchable } from './touchable';

export type SegmentOption<T extends string> = {
  value: T;
  label: string;
  accessibilityLabel?: string;
};

export type SegmentedControlProps<T extends string> = {
  options: readonly SegmentOption<T>[];
  value: T;
  onChange: (value: T) => void;
  /** Names the group for assistive technology. */
  accessibilityLabel?: string;
  disabled?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Mutually exclusive choice between two to four short options (same look on both platforms). */
export function SegmentedControl<T extends string>({
  options,
  value,
  onChange,
  accessibilityLabel,
  disabled = false,
  testID,
  style,
}: SegmentedControlProps<T>) {
  const { colors, spacing, sizes, radii, elevation } = useTheme();
  return (
    <View
      testID={testID}
      accessibilityRole="radiogroup"
      accessibilityLabel={accessibilityLabel}
      style={[
        {
          flexDirection: 'row',
          padding: spacing.xxs,
          borderRadius: radii.sm,
          borderCurve: 'continuous',
          backgroundColor: colors.sunken,
        },
        style,
      ]}
    >
      {options.map((option) => {
        const selected = option.value === value;
        return (
          <Touchable
            key={option.value}
            accessibilityRole="radio"
            accessibilityLabel={option.accessibilityLabel ?? option.label}
            accessibilityState={{ checked: selected, disabled }}
            disabled={disabled}
            onPress={() => onChange(option.value)}
            feedback="opacity"
            style={{
              flex: 1,
              minHeight: sizes.touchTarget - spacing.xs,
              paddingHorizontal: spacing.sm,
              alignItems: 'center',
              justifyContent: 'center',
              borderRadius: radii.sm - spacing.xxs,
              borderCurve: 'continuous',
              backgroundColor: selected ? colors.surface : 'transparent',
              boxShadow: selected ? elevation.low : undefined,
            }}
          >
            <Text
              variant="label"
              color={disabled ? 'disabledText' : selected ? 'textPrimary' : 'textSecondary'}
              align="center"
            >
              {option.label}
            </Text>
          </Touchable>
        );
      })}
    </View>
  );
}
