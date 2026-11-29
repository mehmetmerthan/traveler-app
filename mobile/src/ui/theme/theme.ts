import { colors, type ColorToken } from './colors';
import { elevation } from './elevation';
import { categoryIcons, uiIcons } from './icons';
import { aspectRatios, borderWidths, radii, sizes, spacing } from './layout';
import { celebration, durations, easings, listEntrance, press, sheetDrag, springs } from './motion';
import { fontFamilies, maxFontSizeMultiplier, textStyles, textVariants } from './typography';

/** The complete theme object that `useTheme()` returns. */
export const lightTheme = {
  scheme: 'light',
  colors,
  fontFamilies,
  textVariants,
  textStyles,
  maxFontSizeMultiplier,
  spacing,
  radii,
  borderWidths,
  sizes,
  aspectRatios,
  elevation,
  motion: { durations, easings, springs, press, listEntrance, celebration, sheetDrag },
  icons: { category: categoryIcons, ui: uiIcons },
} as const;

type LightTheme = typeof lightTheme;

/** Widened so a future dark theme (same keys, other values) is assignable. */
export type Theme = Omit<LightTheme, 'scheme' | 'colors'> & {
  scheme: 'light' | 'dark';
  colors: Record<ColorToken, string>;
};
