/**
 * Motion tokens (DESIGN_SYSTEM section 7). Plain data: nothing here imports an animation
 * library. Easings are cubic-bezier control points [x1, y1, x2, y2].
 */
export const durations = {
  instant: 80,
  fast: 150,
  base: 250,
  slow: 400,
  celebration: 1600,
} as const;

export const easings = {
  standard: [0.2, 0, 0, 1],
  decelerate: [0, 0, 0, 1],
  accelerate: [0.3, 0, 1, 1],
} as const;

/** Spring configs in Reanimated terms (damping, stiffness, mass). */
export const springs = {
  gentle: { damping: 20, stiffness: 180, mass: 1 },
  snappy: { damping: 18, stiffness: 320, mass: 1 },
  bouncy: { damping: 11, stiffness: 240, mass: 1 },
} as const;

export const press = {
  /** Scale of a pressed button or card. */
  scale: 0.97,
  /** Opacity of a pressed plain (text/icon) control. */
  opacity: 0.7,
} as const;

/** Dragging a bottom sheet by its grab handle (DESIGN_SYSTEM section 7.3c). */
export const sheetDrag = {
  /** A drag past this fraction of the window height closes the sheet... */
  distanceFraction: 0.25,
  /** ...but never needs more than this many points. */
  maxDistance: 120,
  /** A flick faster than this (points per millisecond) closes the sheet... */
  flickVelocity: 0.8,
  /** ...once it has moved at least this far. */
  flickMinDistance: 20,
} as const;

export const listEntrance = {
  /** Vertical travel in points. */
  translateY: 12,
  /** Delay between consecutive rows, in milliseconds. */
  stagger: 40,
  /** Only the first rows stagger; later rows appear at once. */
  maxStaggered: 8,
} as const;

/** The celebration sequence (badge earned, challenge completed, monthly win). */
export const celebration = {
  steps: [
    { name: 'dim', delay: 0, duration: 250 },
    { name: 'emblem', delay: 150, duration: 600 },
    { name: 'confetti', delay: 350, duration: 1600 },
    { name: 'title', delay: 700, duration: 400 },
    { name: 'settle', delay: 1800, duration: 400 },
  ],
  confettiCount: 60,
  confettiGravity: 900,
  /** A single success haptic fires at the emblem step. */
  haptic: 'success',
} as const;
