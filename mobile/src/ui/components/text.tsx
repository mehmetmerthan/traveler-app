import {
  Text as NativeText,
  type TextProps as NativeTextProps,
  type TextStyle,
} from 'react-native';

import type { ColorToken } from '../theme/colors';
import { useTheme } from '../theme/theme-provider';
import type { TextVariant } from '../theme/typography';

export type TextProps = NativeTextProps & {
  /** Type scale step (DESIGN_SYSTEM section 5.2). */
  variant?: TextVariant;
  /** Foreground color token; must be a pair verified for the background it sits on. */
  color?: ColorToken;
  align?: TextStyle['textAlign'];
  /** Lower the font scale cap for fixed-size chrome (for example avatar initials). */
  maxScale?: number;
};

/** The only text component: applies the type scale, token color and the font scale cap. */
export function Text({
  variant = 'body',
  color = 'textPrimary',
  align,
  maxScale,
  style,
  ...rest
}: TextProps) {
  const { textStyles, colors, maxFontSizeMultiplier } = useTheme();
  return (
    <NativeText
      maxFontSizeMultiplier={maxScale ?? maxFontSizeMultiplier}
      {...rest}
      style={[
        textStyles[variant],
        { color: colors[color] },
        align ? { textAlign: align } : null,
        style,
      ]}
    />
  );
}
