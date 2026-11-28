import type { TextStyle } from 'react-native';

/**
 * Typography tokens (DESIGN_SYSTEM section 5). Fonts come from the bundled
 * @expo-google-fonts packages (SIL OFL); one file per weight, so weight is chosen by family
 * name and never through fontWeight.
 */
export const fontFamilies = {
  displaySemiBold: 'BricolageGrotesque_600SemiBold',
  displayBold: 'BricolageGrotesque_700Bold',
  bodyRegular: 'Figtree_400Regular',
  bodyMedium: 'Figtree_500Medium',
  bodySemiBold: 'Figtree_600SemiBold',
  bodyBold: 'Figtree_700Bold',
} as const;

export type FontFamilyToken = keyof typeof fontFamilies;

export type TextVariantSpec = {
  family: FontFamilyToken;
  size: number;
  lineHeight: number;
  letterSpacing: number;
  /** Tabular figures for numbers that change or align (points, ranks, counts). */
  tabular?: boolean;
};

export const textVariants = {
  display: { family: 'displayBold', size: 32, lineHeight: 38, letterSpacing: -0.4 },
  title1: { family: 'displayBold', size: 26, lineHeight: 32, letterSpacing: -0.3 },
  title2: { family: 'displaySemiBold', size: 21, lineHeight: 27, letterSpacing: -0.2 },
  title3: { family: 'displaySemiBold', size: 18, lineHeight: 24, letterSpacing: 0 },
  bodyLarge: { family: 'bodyRegular', size: 17, lineHeight: 25, letterSpacing: 0 },
  body: { family: 'bodyRegular', size: 15, lineHeight: 22, letterSpacing: 0 },
  bodyStrong: { family: 'bodySemiBold', size: 15, lineHeight: 22, letterSpacing: 0 },
  label: { family: 'bodySemiBold', size: 14, lineHeight: 20, letterSpacing: 0.1 },
  caption: { family: 'bodyMedium', size: 12, lineHeight: 17, letterSpacing: 0.2 },
  numeralHero: {
    family: 'displayBold',
    size: 44,
    lineHeight: 48,
    letterSpacing: -0.5,
    tabular: true,
  },
  numeral: { family: 'displayBold', size: 22, lineHeight: 28, letterSpacing: -0.2, tabular: true },
  numeralSmall: { family: 'bodyBold', size: 14, lineHeight: 20, letterSpacing: 0, tabular: true },
} as const satisfies Record<string, TextVariantSpec>;

export type TextVariant = keyof typeof textVariants;

/** Ready-to-spread React Native text styles for each variant. */
export const textStyles = Object.fromEntries(
  (Object.keys(textVariants) as TextVariant[]).map((name) => {
    const spec: TextVariantSpec = textVariants[name];
    const style: TextStyle = {
      fontFamily: fontFamilies[spec.family],
      fontSize: spec.size,
      lineHeight: spec.lineHeight,
      letterSpacing: spec.letterSpacing,
      ...(spec.tabular ? { fontVariant: ['tabular-nums'] as const } : null),
    };
    return [name, style];
  }),
) as Record<TextVariant, TextStyle>;

/** Largest system font scale the layout is designed for; Text caps scaling here. */
export const maxFontSizeMultiplier = 1.6;

/** After this many milliseconds without fonts the app opens with system fonts. */
export const fontLoadTimeoutMs = 4000;
