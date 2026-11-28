import type { ReactNode } from 'react';
import { View, type StyleProp, type ViewProps, type ViewStyle } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { ElevationToken } from '../theme/elevation';
import type { radii as radiiTokens, spacing as spacingTokens } from '../theme/layout';
import { useTheme } from '../theme/theme-provider';

export type SurfaceTone = Extract<
  ColorToken,
  | 'surface'
  | 'canvas'
  | 'sunken'
  | 'inverse'
  | 'primarySoft'
  | 'accentSoft'
  | 'successSoft'
  | 'warningSoft'
  | 'dangerSoft'
  | 'infoSoft'
  | 'lockedBg'
>;

export type SurfaceProps = Omit<ViewProps, 'style'> & {
  tone?: SurfaceTone;
  elevation?: ElevationToken;
  radius?: keyof typeof radiiTokens | 'none';
  padding?: keyof typeof spacingTokens | 'none';
  /** Hairline outline in `borderSubtle`, for surfaces that need an edge where shadows are missing. */
  bordered?: boolean;
  style?: StyleProp<ViewStyle>;
  children?: ReactNode;
};

/** A container with a tone, an elevation level and a radius from the tokens. */
export function Surface({
  tone = 'surface',
  elevation: level = 'none',
  radius = 'none',
  padding = 'none',
  bordered = false,
  style,
  children,
  ...rest
}: SurfaceProps) {
  const { colors, elevation, radii, spacing, borderWidths } = useTheme();
  const shadow = elevation[level];
  return (
    <View
      {...rest}
      style={[
        { backgroundColor: colors[tone] },
        radius !== 'none' ? { borderRadius: radii[radius], borderCurve: 'continuous' } : null,
        padding !== 'none' ? { padding: spacing[padding] } : null,
        bordered ? { borderWidth: borderWidths.hairline, borderColor: colors.borderSubtle } : null,
        shadow ? { boxShadow: shadow } : null,
        style,
      ]}
    >
      {children}
    </View>
  );
}
