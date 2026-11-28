import type { StyleProp, ViewStyle } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon, type IconSize } from './icon';
import { Touchable } from './touchable';

export type IconButtonVariant = 'plain' | 'tonal' | 'filled';

export type IconButtonProps = {
  icon: IconName;
  /** Required: an icon-only control must be announced. */
  label: string;
  onPress?: () => void;
  variant?: IconButtonVariant;
  /** On state (liked, selected): the icon uses the brand color. */
  selected?: boolean;
  disabled?: boolean;
  iconSize?: IconSize;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const variantStyle: Record<IconButtonVariant, { bg: ColorToken | 'transparent'; fg: ColorToken }> =
  {
    plain: { bg: 'transparent', fg: 'textSecondary' },
    tonal: { bg: 'primarySoft', fg: 'onPrimarySoft' },
    filled: { bg: 'primary', fg: 'textInverse' },
  };

/** Icon-only button centered in a 44 pt touch target. */
export function IconButton({
  icon,
  label,
  onPress,
  variant = 'plain',
  selected = false,
  disabled = false,
  iconSize = 'md',
  testID,
  style,
}: IconButtonProps) {
  const { colors, sizes, radii } = useTheme();
  const spec = variantStyle[variant];
  const foreground: ColorToken = disabled ? 'disabledText' : selected ? 'primary' : spec.fg;
  const background = disabled
    ? colors.disabledBg
    : spec.bg === 'transparent'
      ? 'transparent'
      : colors[spec.bg];

  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      feedback={variant === 'plain' ? 'opacity' : 'scale'}
      style={[
        {
          width: sizes.touchTarget,
          height: sizes.touchTarget,
          borderRadius: radii.pill,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: background,
        },
        style,
      ]}
    >
      <Icon name={icon} size={iconSize} color={foreground} />
    </Touchable>
  );
}
