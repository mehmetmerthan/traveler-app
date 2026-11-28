import type { StyleProp, ViewStyle } from 'react-native';
import { View } from 'react-native';

import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';

type ChoiceBase = {
  label: string;
  disabled?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

export type CheckboxProps = ChoiceBase & {
  checked: boolean;
  onChange: (checked: boolean) => void;
};

export type RadioProps = ChoiceBase & {
  selected: boolean;
  onSelect: () => void;
};

type ChoiceProps = ChoiceBase & {
  kind: 'checkbox' | 'radio';
  on: boolean;
  onPress: () => void;
};

function Choice({ kind, on, onPress, label, disabled = false, testID, style }: ChoiceProps) {
  const { colors, spacing, sizes, radii, borderWidths } = useTheme();
  const boxRadius = kind === 'radio' ? radii.pill : radii.xs;
  const edge = disabled ? colors.disabledText : on ? colors.primary : colors.borderStrong;
  return (
    <Touchable
      testID={testID}
      accessibilityRole={kind}
      accessibilityLabel={label}
      accessibilityState={{ checked: on, disabled }}
      disabled={disabled}
      onPress={onPress}
      feedback="opacity"
      style={[
        {
          minHeight: sizes.touchTarget,
          flexDirection: 'row',
          alignItems: 'center',
          gap: spacing.md,
        },
        style,
      ]}
    >
      <View
        style={{
          width: sizes.iconMd,
          height: sizes.iconMd,
          borderRadius: boxRadius,
          borderWidth: borderWidths.medium,
          borderColor: edge,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: kind === 'checkbox' && on && !disabled ? colors.primary : colors.surface,
        }}
      >
        {kind === 'checkbox' && on ? (
          <Icon name="check" size="sm" color={disabled ? 'disabledText' : 'textInverse'} />
        ) : null}
        {kind === 'radio' && on ? (
          <View
            style={{
              width: sizes.iconXs,
              height: sizes.iconXs,
              borderRadius: radii.pill,
              backgroundColor: edge,
            }}
          />
        ) : null}
      </View>
      <Text variant="body" color={disabled ? 'disabledText' : 'textPrimary'} style={{ flex: 1 }}>
        {label}
      </Text>
    </Touchable>
  );
}

/** Checkbox with its label; the whole row is the touch target. */
export function Checkbox({ checked, onChange, ...rest }: CheckboxProps) {
  return <Choice {...rest} kind="checkbox" on={checked} onPress={() => onChange(!checked)} />;
}

/** Radio option with its label. Group several; the caller owns which one is selected. */
export function Radio({ selected, onSelect, ...rest }: RadioProps) {
  return <Choice {...rest} kind="radio" on={selected} onPress={onSelect} />;
}
