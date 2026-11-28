import { Switch as NativeSwitch, View, type StyleProp, type ViewStyle } from 'react-native';

import { useTheme } from '../theme/theme-provider';

export type SwitchProps = {
  value: boolean;
  onValueChange: (value: boolean) => void;
  /** Required: what the switch controls, announced by assistive technology. */
  label: string;
  disabled?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** The platform switch with token colors, centered in a 44 pt tall box. */
export function Switch({
  value,
  onValueChange,
  label,
  disabled = false,
  testID,
  style,
}: SwitchProps) {
  const { colors, sizes } = useTheme();
  return (
    <View
      style={[
        { minHeight: sizes.touchTarget, justifyContent: 'center', alignSelf: 'flex-start' },
        style,
      ]}
    >
      <NativeSwitch
        testID={testID}
        value={value}
        onValueChange={onValueChange}
        disabled={disabled}
        accessibilityLabel={label}
        accessibilityRole="switch"
        accessibilityState={{ checked: value, disabled }}
        trackColor={{
          false: disabled ? colors.disabledBg : colors.borderStrong,
          true: disabled ? colors.disabledBg : colors.primary,
        }}
        thumbColor={disabled ? colors.disabledText : colors.surface}
        ios_backgroundColor={disabled ? colors.disabledBg : colors.borderStrong}
      />
    </View>
  );
}
