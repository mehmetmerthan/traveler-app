import { useEffect, useState, type ReactNode } from 'react';
import {
  Animated,
  Easing,
  View,
  type DimensionValue,
  type StyleProp,
  type ViewStyle,
} from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { useReduceMotion } from './use-reduce-motion';

export type SkeletonShape = 'line' | 'circle' | 'block';

export type SkeletonProps = {
  shape?: SkeletonShape;
  /** Overrides the shape default. Use `sizes.*` and `spacing.*` tokens for fixed values. */
  width?: DimensionValue;
  height?: DimensionValue;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Lowest opacity of the loading pulse (a presentation value; the pulse is 1 down to this and back). */
export const skeletonPulseOpacity = 0.5;

/** A placeholder shape that pulses while content loads. Static under reduce motion. */
export function Skeleton({ shape = 'line', width, height, testID, style }: SkeletonProps) {
  const { colors, spacing, sizes, radii, motion } = useTheme();
  const reduceMotion = useReduceMotion();
  const [pulse] = useState(() => new Animated.Value(1));

  useEffect(() => {
    if (reduceMotion) {
      pulse.setValue(1);
      return undefined;
    }
    const animation = Animated.loop(
      Animated.sequence([
        Animated.timing(pulse, {
          toValue: skeletonPulseOpacity,
          duration: motion.durations.slow,
          easing: Easing.inOut(Easing.ease),
          useNativeDriver: true,
        }),
        Animated.timing(pulse, {
          toValue: 1,
          duration: motion.durations.slow,
          easing: Easing.inOut(Easing.ease),
          useNativeDriver: true,
        }),
      ]),
    );
    animation.start();
    return () => animation.stop();
  }, [reduceMotion, pulse, motion.durations.slow]);

  const shapeStyle: ViewStyle =
    shape === 'circle'
      ? { width: sizes.avatarMd, height: sizes.avatarMd, borderRadius: radii.pill }
      : shape === 'block'
        ? {
            width: '100%',
            height: sizes.avatarXl,
            borderRadius: radii.md,
            borderCurve: 'continuous',
          }
        : { width: '100%', height: spacing.md, borderRadius: radii.xs };

  return (
    <Animated.View
      testID={testID}
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={[
        shapeStyle,
        { backgroundColor: colors.sunken, opacity: pulse },
        width !== undefined ? { width } : null,
        height !== undefined ? { height } : null,
        style,
      ]}
    />
  );
}

export type SkeletonGroupProps = {
  children: ReactNode;
  /** Defaults to the localized "Loading". */
  accessibilityLabel?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Wraps skeleton shapes so assistive technology hears one "Loading" instead of many shapes. */
export function SkeletonGroup({ children, accessibilityLabel, testID, style }: SkeletonGroupProps) {
  const { t } = useTranslation();
  return (
    <View
      testID={testID}
      accessible
      accessibilityRole="progressbar"
      accessibilityLabel={accessibilityLabel ?? t('ui.loading')}
      accessibilityState={{ busy: true }}
      style={style}
    >
      {children}
    </View>
  );
}
