/** Spacing, shape and size tokens (DESIGN_SYSTEM section 6). 4-point grid. */
export const spacing = {
  xxs: 2,
  xs: 4,
  sm: 8,
  md: 12,
  lg: 16,
  xl: 24,
  xxl: 32,
  xxxl: 48,
} as const;

export const radii = {
  none: 0,
  xs: 6,
  sm: 10,
  md: 14,
  lg: 20,
  xl: 28,
  pill: 999,
} as const;

export const borderWidths = {
  hairline: 1,
  medium: 2,
  /** Surface-colored ring around the check-in button: keeps it dominant where shadows are missing. */
  ring: 3,
} as const;

export const sizes = {
  /** Minimum interactive area in points (WCAG 2.5.8 / HIG). */
  touchTarget: 44,
  /** Horizontal padding of every screen. */
  screenPadding: 16,
  /** Maximum content width, so tablets and web stay readable. */
  contentMaxWidth: 640,
  /** Height of the five-tab bar content area, above the safe-area inset. */
  tabBarHeight: 56,
  /** Diameter of the central check-in button; larger than the tab bar so it dominates. */
  checkInButton: 64,
  inputHeight: 48,
  buttonHeightSm: 36,
  buttonHeightMd: 48,
  buttonHeightLg: 56,
  iconXs: 14,
  iconSm: 18,
  iconMd: 24,
  iconLg: 32,
  iconXl: 48,
  avatarXs: 24,
  avatarSm: 32,
  avatarMd: 40,
  avatarLg: 64,
  avatarXl: 96,
} as const;

/** Aspect ratios (width / height) for imagery. */
export const aspectRatios = {
  photo: 4 / 3,
  cover: 16 / 9,
  square: 1,
  badge: 1,
} as const;
