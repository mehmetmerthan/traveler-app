import type { StyleProp, ViewStyle } from 'react-native';

import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';

export type ChipProps = {
  label: string;
  /** Selected filter: tinted background and a medium outline. */
  selected?: boolean;
  onPress?: () => void;
  icon?: IconName;
  disabled?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Filter chip. Toggles between a quiet outlined state and a tinted selected state. */
export function Chip({
  label,
  selected = false,
  onPress,
  icon,
  disabled = false,
  testID,
  style,
}: ChipProps) {
  const { colors, spacing, sizes, radii, borderWidths } = useTheme();
  const foreground = disabled ? 'disabledText' : selected ? 'onPrimarySoft' : 'textPrimary';
  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      feedback="scale"
      style={[
        {
          minHeight: sizes.buttonHeightSm,
          flexDirection: 'row',
          alignItems: 'center',
          alignSelf: 'flex-start',
          gap: spacing.xs,
          paddingHorizontal: spacing.md,
          borderRadius: radii.pill,
          borderWidth: selected ? borderWidths.medium : borderWidths.hairline,
          borderColor: disabled
            ? colors.disabledBg
            : selected
              ? colors.primary
              : colors.borderStrong,
          backgroundColor: disabled
            ? colors.disabledBg
            : selected
              ? colors.primarySoft
              : colors.surface,
        },
        style,
      ]}
    >
      {selected && !icon ? <Icon name="check" size="sm" color={foreground} /> : null}
      {icon ? <Icon name={icon} size="sm" color={foreground} /> : null}
      <Text variant="label" color={foreground}>
        {label}
      </Text>
    </Touchable>
  );
}
