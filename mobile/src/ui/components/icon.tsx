import MaterialCommunityIcons from '@expo/vector-icons/MaterialCommunityIcons';
import type { StyleProp, TextStyle } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';

export type IconSize = 'xs' | 'sm' | 'md' | 'lg' | 'xl';

export type IconProps = {
  name: IconName;
  size?: IconSize;
  color?: ColorToken;
  /** Provide a label only when the icon alone carries meaning; otherwise it is hidden. */
  accessibilityLabel?: string;
  style?: StyleProp<TextStyle>;
};

const sizeKeys = {
  xs: 'iconXs',
  sm: 'iconSm',
  md: 'iconMd',
  lg: 'iconLg',
  xl: 'iconXl',
} as const;

/** MaterialCommunityIcons through token sizes and colors. Decorative unless labelled. */
export function Icon({
  name,
  size = 'md',
  color = 'textSecondary',
  accessibilityLabel,
  style,
}: IconProps) {
  const theme = useTheme();
  const labelled = accessibilityLabel !== undefined;
  return (
    <MaterialCommunityIcons
      name={name}
      size={theme.sizes[sizeKeys[size]]}
      color={theme.colors[color]}
      style={style}
      accessible={labelled}
      accessibilityRole={labelled ? 'image' : undefined}
      accessibilityLabel={accessibilityLabel}
      importantForAccessibility={labelled ? 'yes' : 'no-hide-descendants'}
      accessibilityElementsHidden={!labelled}
    />
  );
}
