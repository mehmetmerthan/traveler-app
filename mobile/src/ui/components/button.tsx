import { ActivityIndicator, View, type StyleProp, type ViewStyle } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';

export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'destructive';
export type ButtonSize = 'sm' | 'md' | 'lg';

export type ButtonProps = {
  label: string;
  onPress?: () => void;
  variant?: ButtonVariant;
  size?: ButtonSize;
  /** Shows a spinner, ignores presses and announces the busy state. The label stays. */
  loading?: boolean;
  disabled?: boolean;
  /** Leading icon. */
  icon?: IconName;
  /** Stretch to the full width of the parent. */
  fullWidth?: boolean;
  /** Spoken name when the visible label is not enough on its own ("Unblock" in a list of people). It starts with the label. */
  accessibilityLabel?: string;
  accessibilityHint?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

type Palette = {
  bg: ColorToken | 'transparent';
  bgPressed: ColorToken | 'transparent';
  fg: ColorToken;
};

const palettes: Record<ButtonVariant, Palette> = {
  primary: { bg: 'primary', bgPressed: 'primaryPressed', fg: 'textInverse' },
  secondary: { bg: 'primarySoft', bgPressed: 'primarySoft', fg: 'onPrimarySoft' },
  ghost: { bg: 'transparent', bgPressed: 'transparent', fg: 'primary' },
  destructive: { bg: 'danger', bgPressed: 'danger', fg: 'textInverse' },
};

const heightKeys = { sm: 'buttonHeightSm', md: 'buttonHeightMd', lg: 'buttonHeightLg' } as const;

/** Primary action control. Filled variants scale on press; ghost dims (DESIGN_SYSTEM 7.3). */
export function Button({
  label,
  onPress,
  variant = 'primary',
  size = 'md',
  loading = false,
  disabled = false,
  icon,
  fullWidth = false,
  accessibilityLabel,
  accessibilityHint,
  testID,
  style,
}: ButtonProps) {
  const { colors, sizes, spacing, radii } = useTheme();
  const inactive = disabled || loading;
  const palette = palettes[variant];

  const resolve = (token: ColorToken | 'transparent') =>
    token === 'transparent' ? 'transparent' : colors[token];
  const foreground: ColorToken = disabled ? 'disabledText' : palette.fg;
  const filled = variant !== 'ghost';

  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled: inactive, busy: loading }}
      disabled={inactive}
      onPress={onPress}
      feedback={filled ? 'scale' : 'opacity'}
      style={({ pressed }) => [
        {
          minHeight: sizes[heightKeys[size]],
          minWidth: sizes.touchTarget,
          paddingHorizontal: size === 'sm' ? spacing.md : spacing.lg,
          borderRadius: size === 'sm' ? radii.sm : radii.md,
          borderCurve: 'continuous',
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: disabled
            ? colors.disabledBg
            : resolve(pressed ? palette.bgPressed : palette.bg),
        },
        fullWidth ? { alignSelf: 'stretch' } : { alignSelf: 'flex-start' },
        style,
      ]}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
        {loading ? (
          <ActivityIndicator size="small" color={colors[foreground]} />
        ) : icon ? (
          <Icon name={icon} size="sm" color={foreground} />
        ) : null}
        <Text variant="label" color={foreground} align="center" style={{ flexShrink: 1 }}>
          {label}
        </Text>
      </View>
    </Touchable>
  );
}
