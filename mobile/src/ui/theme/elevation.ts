/**
 * Elevation tokens (DESIGN_SYSTEM section 6). CSS-style boxShadow strings, supported on iOS
 * and Android by the React Native New Architecture, so one value works on both platforms.
 * Shadows use the ink color at low alpha.
 */
export const elevation = {
  none: undefined,
  low: '0 1px 2px rgba(15, 42, 51, 0.08)',
  mid: '0 4px 12px rgba(15, 42, 51, 0.12)',
  high: '0 10px 28px rgba(15, 42, 51, 0.20)',
} as const;

export type ElevationToken = keyof typeof elevation;
