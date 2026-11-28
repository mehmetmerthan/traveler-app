import { useEffect, useMemo } from 'react';
import { View, useWindowDimensions } from 'react-native';
import Animated, {
  Easing,
  useAnimatedStyle,
  useSharedValue,
  withTiming,
  type SharedValue,
} from 'react-native-reanimated';

import type { ColorToken } from '../theme/colors';
import { useTheme } from '../theme/theme-provider';

/** One piece of confetti: launch velocity (points per second), spin and look. */
export type ConfettiPieceSpec = {
  /** Horizontal launch speed, points per second (negative goes left). */
  vx: number;
  /** Vertical launch speed, points per second (negative goes up). */
  vy: number;
  /** Rotation speed in degrees per second. */
  spin: number;
  /** Starting rotation in degrees. */
  rotation: number;
  /** Index into the color list. */
  colorIndex: number;
  /** Large pieces use `spacing.sm`, small ones `spacing.xs`. */
  large: boolean;
  /** A tall strip or a square. */
  strip: boolean;
};

/** Small seeded PRNG (mulberry32): the same seed always gives the same burst, so tests are stable. */
export function createRandom(seed: number): () => number {
  let state = seed >>> 0;
  return () => {
    state = (state + 0x6d2b79f5) >>> 0;
    let t = state;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/**
 * The pieces of a burst from one point: launched upward in a fan, then pulled down by gravity.
 * Launch speeds are physics values for the look of the burst, not product numbers.
 */
export function generateConfetti(count: number, colorCount: number, seed: number) {
  const random = createRandom(seed);
  const pieces: ConfettiPieceSpec[] = [];
  for (let i = 0; i < count; i += 1) {
    const angle = (random() - 0.5) * Math.PI * 0.9; // fan of about 80 degrees either side of up
    const speed = 480 + random() * 520;
    pieces.push({
      vx: Math.sin(angle) * speed,
      vy: -Math.cos(angle) * speed,
      spin: (random() - 0.5) * 900,
      rotation: random() * 360,
      colorIndex: Math.floor(random() * colorCount),
      large: random() > 0.5,
      strip: random() > 0.4,
    });
  }
  return pieces;
}

/** Fraction of the lifetime after which a piece starts to fade out. */
const fadeStart = 0.7;

type PieceProps = {
  spec: ConfettiPieceSpec;
  progress: SharedValue<number>;
  gravity: number;
  seconds: number;
  originX: number;
  originY: number;
  color: string;
  long: number;
  short: number;
};

function ConfettiPiece({
  spec,
  progress,
  gravity,
  seconds,
  originX,
  originY,
  color,
  long,
  short,
}: PieceProps) {
  const animated = useAnimatedStyle(() => {
    const t = progress.value * seconds;
    const fade = progress.value < fadeStart ? 1 : (1 - progress.value) / (1 - fadeStart);
    return {
      opacity: fade,
      transform: [
        { translateX: spec.vx * t },
        { translateY: spec.vy * t + 0.5 * gravity * t * t },
        { rotate: `${spec.rotation + spec.spin * t}deg` },
      ],
    };
  });
  return (
    <Animated.View
      style={[
        {
          position: 'absolute',
          left: originX,
          top: originY,
          width: spec.strip ? short : long,
          height: long,
          backgroundColor: color,
        },
        animated,
      ]}
    />
  );
}

export type ConfettiProps = {
  /** Pieces in the burst (`celebration.confettiCount`). */
  count: number;
  /** Points per second squared (`celebration.confettiGravity`). */
  gravity: number;
  /** Lifetime in milliseconds (`durations.celebration`). */
  durationMs: number;
  colors: readonly ColorToken[];
  /** Burst origin as fractions of the window. Defaults to the horizontal center, 35 % down. */
  origin?: { x: number; y: number };
  seed?: number;
  testID?: string;
};

/**
 * Custom confetti on Reanimated (D-030). One shared progress value drives every piece through a
 * closed-form motion (position = velocity * t + gravity * t^2 / 2), all on the UI thread. It
 * never intercepts touches. Callers do not render it when reduce motion is on.
 */
export function Confetti({
  count,
  gravity,
  durationMs,
  colors: colorTokens,
  origin = { x: 0.5, y: 0.35 },
  seed = 7,
  testID,
}: ConfettiProps) {
  const { colors, spacing } = useTheme();
  const { width, height } = useWindowDimensions();
  const progress = useSharedValue(0);
  const pieces = useMemo(
    () => generateConfetti(count, colorTokens.length, seed),
    [count, colorTokens.length, seed],
  );

  useEffect(() => {
    progress.value = withTiming(1, { duration: durationMs, easing: Easing.linear });
  }, [progress, durationMs]);

  return (
    <View
      testID={testID}
      pointerEvents="none"
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={{ position: 'absolute', top: 0, right: 0, bottom: 0, left: 0, overflow: 'hidden' }}
    >
      {pieces.map((spec, index) => (
        <ConfettiPiece
          key={index}
          spec={spec}
          progress={progress}
          gravity={gravity}
          seconds={durationMs / 1000}
          originX={width * origin.x}
          originY={height * origin.y}
          color={colors[colorTokens[spec.colorIndex]]}
          long={spec.large ? spacing.md : spacing.sm}
          short={spec.large ? spacing.sm : spacing.xs}
        />
      ))}
    </View>
  );
}
