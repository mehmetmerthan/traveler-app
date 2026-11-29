/**
 * Color tokens (DESIGN_SYSTEM section 4). Light theme only; names are semantic so a dark
 * palette can later replace the values without touching feature code. Every value is a
 * 6-digit hex (the overlay is 8-digit: RGBA). The document and this file are compared by a
 * test, so change both together.
 */
export const colors = {
  // Background layers
  canvas: '#F2F6F6',
  surface: '#FFFFFF',
  sunken: '#E4ECED',
  inverse: '#0F2A33',
  // Primary (Cini blue)
  primary: '#0A5C7A',
  primaryPressed: '#084A63',
  primarySoft: '#D6E9EF',
  onPrimarySoft: '#084A63',
  // Accent (Nar red)
  accent: '#C23B4E',
  accentPressed: '#A32F40',
  accentSoft: '#FAE2E5',
  onAccentSoft: '#8A2433',
  // Text
  textPrimary: '#10252C',
  textSecondary: '#41575F',
  textTertiary: '#58707A',
  textInverse: '#FFFFFF',
  // Borders
  borderSubtle: '#D3DFE1',
  borderStrong: '#6B8790',
  // Status
  success: '#1B7F4B',
  successSoft: '#DAF0E3',
  onSuccessSoft: '#14603A',
  warning: '#8F5400',
  warningSoft: '#FBEBCB',
  onWarningSoft: '#6E4100',
  danger: '#B3261E',
  dangerSoft: '#FBE0DE',
  onDangerSoft: '#8C1D17',
  info: '#1F5FA8',
  infoSoft: '#DCE9F7',
  onInfoSoft: '#174A85',
  // Scrim behind sheets, dialogs and text over photos (RGBA, alpha 0xB8 = 72%)
  overlay: '#0F2A33B8',
  // Ranks
  gold: '#D9A21B',
  silver: '#B4C0C5',
  bronze: '#C98250',
  onRank: '#10252C',
  // Disabled and locked
  disabledBg: '#E4ECED',
  disabledText: '#6E838B',
  lockedBg: '#DCE5E7',
  lockedIcon: '#5F7780',
} as const;

export type ColorToken = keyof typeof colors;

export type ContrastPair = {
  fg: ColorToken;
  bg: ColorToken;
  /** 4.5 for normal text, 3 for large text and non-text UI (WCAG 2.2 AA). */
  min: 4.5 | 3;
  use: string;
};

/** Every foreground/background combination features are allowed to use. */
export const contrastPairs: readonly ContrastPair[] = [
  { fg: 'textPrimary', bg: 'canvas', min: 4.5, use: 'Body and titles on the screen background' },
  { fg: 'textPrimary', bg: 'surface', min: 4.5, use: 'Body and titles on cards' },
  { fg: 'textPrimary', bg: 'sunken', min: 4.5, use: 'Text in inputs and wells' },
  { fg: 'textSecondary', bg: 'canvas', min: 4.5, use: 'Supporting text on the screen background' },
  { fg: 'textSecondary', bg: 'surface', min: 4.5, use: 'Supporting text on cards' },
  { fg: 'textSecondary', bg: 'sunken', min: 4.5, use: 'Supporting text in wells' },
  {
    fg: 'textTertiary',
    bg: 'canvas',
    min: 4.5,
    use: 'Timestamps and hints on the screen background',
  },
  { fg: 'textTertiary', bg: 'surface', min: 4.5, use: 'Timestamps and hints on cards' },
  { fg: 'primary', bg: 'canvas', min: 4.5, use: 'Links and text buttons' },
  { fg: 'primary', bg: 'surface', min: 4.5, use: 'Links, text buttons, active tab on cards' },
  { fg: 'accent', bg: 'surface', min: 4.5, use: 'Accent text and icons on cards' },
  { fg: 'accent', bg: 'canvas', min: 4.5, use: 'Accent text and icons on the background' },
  { fg: 'textInverse', bg: 'primary', min: 4.5, use: 'Primary button label' },
  { fg: 'textInverse', bg: 'primaryPressed', min: 4.5, use: 'Primary button label, pressed' },
  { fg: 'textInverse', bg: 'accent', min: 4.5, use: 'Check-in button label and icon' },
  { fg: 'textInverse', bg: 'accentPressed', min: 4.5, use: 'Check-in button, pressed' },
  { fg: 'textInverse', bg: 'danger', min: 4.5, use: 'Destructive button label' },
  { fg: 'textInverse', bg: 'success', min: 4.5, use: 'Success banner and toast' },
  { fg: 'textInverse', bg: 'warning', min: 4.5, use: 'Warning banner and toast' },
  { fg: 'textInverse', bg: 'info', min: 4.5, use: 'Info banner and toast' },
  { fg: 'textInverse', bg: 'inverse', min: 4.5, use: 'Toast and tooltip text' },
  { fg: 'success', bg: 'surface', min: 4.5, use: 'Success text on cards' },
  { fg: 'warning', bg: 'surface', min: 4.5, use: 'Warning text on cards' },
  { fg: 'danger', bg: 'surface', min: 4.5, use: 'Error text on cards' },
  { fg: 'info', bg: 'surface', min: 4.5, use: 'Info text on cards' },
  { fg: 'success', bg: 'canvas', min: 4.5, use: 'Success text on the screen background' },
  { fg: 'warning', bg: 'canvas', min: 4.5, use: 'Warning text on the screen background' },
  {
    fg: 'danger',
    bg: 'canvas',
    min: 4.5,
    use: 'Error text, form error messages on the screen background',
  },
  { fg: 'danger', bg: 'sunken', min: 4.5, use: 'Error text beside inputs and in wells' },
  { fg: 'info', bg: 'canvas', min: 4.5, use: 'Info text on the screen background' },
  {
    fg: 'primary',
    bg: 'sunken',
    min: 4.5,
    use: 'Links and text buttons inside wells and search fields',
  },
  { fg: 'primary', bg: 'primarySoft', min: 4.5, use: 'Links and icons on selected rows' },
  { fg: 'textPrimary', bg: 'primarySoft', min: 4.5, use: 'Body text on selected rows' },
  { fg: 'textSecondary', bg: 'primarySoft', min: 4.5, use: 'Supporting text on selected rows' },
  { fg: 'textPrimary', bg: 'lockedBg', min: 4.5, use: 'Titles on locked badges' },
  { fg: 'textSecondary', bg: 'lockedBg', min: 4.5, use: 'Supporting text on locked badges' },
  { fg: 'onPrimarySoft', bg: 'primarySoft', min: 4.5, use: 'Selected chip, soft tag' },
  { fg: 'onAccentSoft', bg: 'accentSoft', min: 4.5, use: 'Accent tag, counter badge' },
  { fg: 'onSuccessSoft', bg: 'successSoft', min: 4.5, use: 'Success tag' },
  { fg: 'onWarningSoft', bg: 'warningSoft', min: 4.5, use: 'Warning tag' },
  { fg: 'onDangerSoft', bg: 'dangerSoft', min: 4.5, use: 'Error tag and inline error well' },
  { fg: 'onInfoSoft', bg: 'infoSoft', min: 4.5, use: 'Info tag' },
  { fg: 'onRank', bg: 'gold', min: 4.5, use: 'Rank number on gold' },
  { fg: 'onRank', bg: 'silver', min: 4.5, use: 'Rank number on silver' },
  { fg: 'onRank', bg: 'bronze', min: 4.5, use: 'Rank number on bronze' },
  {
    fg: 'disabledText',
    bg: 'disabledBg',
    min: 3,
    use: 'Disabled control (exempt from AA, held at 3:1)',
  },
  { fg: 'lockedIcon', bg: 'lockedBg', min: 3, use: 'Lock glyph on a locked badge' },
  { fg: 'borderStrong', bg: 'surface', min: 3, use: 'Input and control outlines on cards' },
  { fg: 'borderStrong', bg: 'canvas', min: 3, use: 'Input and control outlines on the background' },
  {
    fg: 'onRank',
    bg: 'surface',
    min: 3,
    use: 'Ink ring of medals, rank discs and badges on cards',
  },
  {
    fg: 'onRank',
    bg: 'canvas',
    min: 3,
    use: 'Ink ring of medals, rank discs and badges on the background',
  },
  {
    fg: 'lockedIcon',
    bg: 'surface',
    min: 3,
    use: 'Dashed outline and padlock of a locked badge on cards',
  },
  {
    fg: 'lockedIcon',
    bg: 'canvas',
    min: 3,
    use: 'Dashed outline and padlock of a locked badge on the background',
  },
  {
    fg: 'accent',
    bg: 'primarySoft',
    min: 3,
    use: 'Accent parts of badge artwork on the standard face',
  },
  {
    fg: 'accent',
    bg: 'accentSoft',
    min: 3,
    use: 'Accent parts of badge artwork on the special face',
  },
  {
    fg: 'primary',
    bg: 'accentSoft',
    min: 3,
    use: 'Ink parts of badge artwork on the special face',
  },
];

/** Alpha used by the `overlay` token, read from its 8-digit hex. */
export function hexAlpha(hex: string): number {
  return parseInt(hex.slice(7, 9), 16) / 255;
}

/** Composites an 8-digit hex color over an opaque hex background; returns opaque #RRGGBB. */
export function compositeOver(foreground: string, background: string): string {
  const alpha = hexAlpha(foreground);
  const mix = (shift: number) =>
    Math.round(
      ((parseInt(foreground.slice(1, 7), 16) >> shift) & 255) * alpha +
        ((parseInt(background.slice(1, 7), 16) >> shift) & 255) * (1 - alpha),
    );
  return `#${[16, 8, 0].map((shift) => mix(shift).toString(16).padStart(2, '0')).join('')}`.toUpperCase();
}

export type ScrimPair = { fg: ColorToken; bg: 'overlay'; photo: string; min: 4.5; use: string };

/**
 * Text over photos sits on the `overlay` scrim. The worst case is a pure white photo
 * region under the scrim; the foreground must still reach 4.5:1 against that composite.
 */
export const scrimPairs: readonly ScrimPair[] = [
  {
    fg: 'textInverse',
    bg: 'overlay',
    photo: '#FFFFFF',
    min: 4.5,
    use: 'Text and icons over a photo on the scrim (worst case: white photo)',
  },
];

function channel(value: number): number {
  const s = value / 255;
  return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
}

/** WCAG relative luminance of a #RRGGBB (or #RRGGBBAA, alpha ignored) color. */
export function relativeLuminance(hex: string): number {
  const n = parseInt(hex.slice(1, 7), 16);
  return (
    0.2126 * channel((n >> 16) & 255) + 0.7152 * channel((n >> 8) & 255) + 0.0722 * channel(n & 255)
  );
}

/** WCAG contrast ratio between two opaque hex colors (1 to 21). */
export function contrastRatio(a: string, b: string): number {
  const [hi, lo] = [relativeLuminance(a), relativeLuminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}
