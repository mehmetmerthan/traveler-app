import { Image } from 'expo-image';
import { useCallback, useMemo, useState } from 'react';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  Easing,
  useAnimatedStyle,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { useMediaSource } from '@/lib/api';
import { useReduceMotion, useTheme } from '@/ui';

import { clamp, edgeLimit, zoomTranslation } from './zoom-math';

/**
 * Zoom limits of the photo viewer. Presentation values (DESIGN_SYSTEM 9.6), not product rules:
 * the photo can be enlarged to `maxScale` times its fitted size, and a double tap jumps to
 * `doubleTapScale` times.
 */
export const zoomLimits = { maxScale: 4, doubleTapScale: 2.5 } as const;

/** The strong ease-out of the motion tokens (DESIGN_SYSTEM 7.2). */
const settle = Easing.bezier(0.23, 1, 0.32, 1);

export type ZoomableImageProps = {
  /** The photo URL exactly as the server returned it. */
  url: string;
  /** The size of the area the photo is fitted into. */
  width: number;
  height: number;
  /** Told when the photo becomes zoomed or fits again, so the pager can stop and resume paging. */
  onZoomChange: (zoomed: boolean) => void;
  label: string;
  testID?: string;
};

/**
 * One photo fitted into its area (`contain`) with pinch-to-zoom, double-tap zoom and panning while
 * zoomed. All gesture work runs on the UI thread through shared values; React is told only when the
 * zoomed state changes (once per gesture), never per frame. Zoom is about the pinch point, and the
 * photo can never be dragged past its own edges.
 */
export function ZoomableImage({
  url,
  width,
  height,
  onZoomChange,
  label,
  testID,
}: ZoomableImageProps) {
  const source = useMediaSource(url);
  const reduceMotion = useReduceMotion();
  const { motion } = useTheme();
  const duration = reduceMotion ? 0 : motion.durations.base;

  const scale = useSharedValue(1);
  const startScale = useSharedValue(1);
  const x = useSharedValue(0);
  const y = useSharedValue(0);
  const startX = useSharedValue(0);
  const startY = useSharedValue(0);
  const zoomed = useSharedValue(false);
  // The pan only takes part while zoomed, so at fit size the touch belongs to the pager.
  const [panEnabled, setPanEnabled] = useState(false);
  const handleZoom = useCallback(
    (next: boolean) => {
      setPanEnabled(next);
      onZoomChange(next);
    },
    [onZoomChange],
  );

  const gesture = useMemo(() => {
    const setZoomed = (next: boolean) => {
      'worklet';
      if (zoomed.get() === next) return;
      zoomed.set(next);
      scheduleOnRN(handleZoom, next);
    };
    const reset = () => {
      'worklet';
      scale.set(withTiming(1, { duration, easing: settle }));
      x.set(withTiming(0, { duration, easing: settle }));
      y.set(withTiming(0, { duration, easing: settle }));
      setZoomed(false);
    };
    const pinch = Gesture.Pinch()
      .onStart(() => {
        startScale.set(scale.get());
        startX.set(x.get());
        startY.set(y.get());
      })
      .onUpdate((event) => {
        const next = clamp(startScale.get() * event.scale, 1, zoomLimits.maxScale);
        const ratio = next / startScale.get();
        // Keep the point under the fingers where it was: focal point relative to the center.
        const fx = event.focalX - width / 2;
        const fy = event.focalY - height / 2;
        scale.set(next);
        x.set(zoomTranslation(fx, startX.get(), ratio, width, next));
        y.set(zoomTranslation(fy, startY.get(), ratio, height, next));
      })
      .onEnd(() => {
        if (scale.get() <= 1.01) reset();
        else setZoomed(true);
      });

    const pan = Gesture.Pan()
      .enabled(panEnabled)
      .minPointers(1)
      .maxPointers(2)
      .onStart(() => {
        startX.set(x.get());
        startY.set(y.get());
      })
      .onUpdate((event) => {
        const limitX = edgeLimit(width, scale.get());
        const limitY = edgeLimit(height, scale.get());
        x.set(clamp(startX.get() + event.translationX, -limitX, limitX));
        y.set(clamp(startY.get() + event.translationY, -limitY, limitY));
      });

    const doubleTap = Gesture.Tap()
      .numberOfTaps(2)
      .maxDuration(300)
      .onEnd((event, success) => {
        if (!success) return;
        if (zoomed.get()) {
          reset();
          return;
        }
        const next = zoomLimits.doubleTapScale;
        const fx = event.x - width / 2;
        const fy = event.y - height / 2;
        scale.set(withTiming(next, { duration, easing: settle }));
        x.set(withTiming(zoomTranslation(fx, 0, next, width, next), { duration, easing: settle }));
        y.set(withTiming(zoomTranslation(fy, 0, next, height, next), { duration, easing: settle }));
        setZoomed(true);
      });

    return Gesture.Race(doubleTap, Gesture.Simultaneous(pinch, pan));
  }, [
    width,
    height,
    duration,
    handleZoom,
    panEnabled,
    scale,
    startScale,
    x,
    y,
    startX,
    startY,
    zoomed,
  ]);

  const style = useAnimatedStyle(() => ({
    transform: [{ translateX: x.get() }, { translateY: y.get() }, { scale: scale.get() }],
  }));

  return (
    <GestureDetector gesture={gesture}>
      <Animated.View testID={testID} style={[{ width, height }, style]}>
        <Image
          testID={testID ? `${testID}-image` : undefined}
          source={{ uri: source?.uri, headers: source?.headers }}
          contentFit="contain"
          accessible
          accessibilityRole="image"
          accessibilityLabel={label}
          style={{ width, height }}
        />
      </Animated.View>
    </GestureDetector>
  );
}
