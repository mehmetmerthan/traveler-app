import { useEffect, useState, type ReactNode } from 'react';
import {
  Animated,
  Easing,
  KeyboardAvoidingView,
  Modal,
  PanResponder,
  Pressable,
  ScrollView,
  View,
  useWindowDimensions,
} from 'react-native';
import { useTranslation } from 'react-i18next';

import { sheetDrag } from '../theme/motion';
import { useTheme } from '../theme/theme-provider';
import { Text } from './text';
import { OverlayToast } from './toast';
import { useInsets } from './use-insets';
import { useReduceMotion } from './use-reduce-motion';

/**
 * Whether releasing a downward drag of the grab handle closes the sheet: a drag past a quarter
 * of the window (at most 120 pt), or a quick flick of at least 20 pt (`sheetDrag` tokens).
 * Pure, so it is unit tested.
 */
export function shouldDismissSheet(dy: number, vy: number, windowHeight: number): boolean {
  if (dy <= 0) return false;
  const { distanceFraction, maxDistance, flickVelocity, flickMinDistance } = sheetDrag;
  return (
    dy > Math.min(maxDistance, windowHeight * distanceFraction) ||
    (vy > flickVelocity && dy > flickMinDistance)
  );
}

export type BottomSheetProps = {
  visible: boolean;
  /**
   * Called for the scrim tap, the Android back button and a swipe down on the grab handle. The
   * caller sets `visible` to false.
   */
  onClose: () => void;
  title?: string;
  children?: ReactNode;
  testID?: string;
};

/**
 * Modal sheet that rises from the bottom over a scrim. It slides with the `slow` duration, or
 * cross-fades under reduce motion. Content scrolls when it is taller than the screen.
 */
export function BottomSheet({ visible, onClose, title, children, testID }: BottomSheetProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii, elevation, motion } = useTheme();
  const insets = useInsets();
  const { height: windowHeight } = useWindowDimensions();
  const reduceMotion = useReduceMotion();
  const [progress] = useState(() => new Animated.Value(0));
  const [mounted, setMounted] = useState(visible);
  // How far the grab handle has pulled the sheet down; reset when the sheet opens again.
  const [drag] = useState(() => new Animated.Value(0));
  // What the drag handlers need to see fresh, kept in a plain object (not read while rendering).
  const [latest] = useState(() => ({
    onClose,
    windowHeight,
    settle: motion.springs.gentle,
    reduce: reduceMotion,
    fast: motion.durations.fast,
  }));
  useEffect(() => {
    // The responder is created once and outlives renders, so it reads the latest values here.
    /* eslint-disable react-hooks/immutability */
    latest.onClose = onClose;
    latest.windowHeight = windowHeight;
    latest.settle = motion.springs.gentle;
    latest.reduce = reduceMotion;
    latest.fast = motion.durations.fast;
    /* eslint-enable react-hooks/immutability */
  });
  const [pan] = useState(() => {
    // Back into place: the sheets' gentle spring, or a short timing under reduce motion.
    const settle = () =>
      (latest.reduce
        ? Animated.timing(drag, { toValue: 0, duration: latest.fast, useNativeDriver: true })
        : Animated.spring(drag, { toValue: 0, ...latest.settle, useNativeDriver: true })
      ).start();
    return PanResponder.create({
      onStartShouldSetPanResponder: () => true,
      onMoveShouldSetPanResponder: () => true,
      onPanResponderMove: (_event, gesture) => drag.setValue(Math.max(0, gesture.dy)),
      onPanResponderRelease: (_event, gesture) => {
        if (shouldDismissSheet(gesture.dy, gesture.vy, latest.windowHeight)) latest.onClose();
        else settle();
      },
      onPanResponderTerminate: settle,
    });
  });

  // Mount before the enter animation; unmount only after the exit animation finished.
  if (visible && !mounted) setMounted(true);

  useEffect(() => {
    if (!mounted) return;
    const entering = visible;
    if (entering) drag.setValue(0);
    const duration = reduceMotion
      ? motion.durations.fast
      : entering
        ? motion.durations.slow
        : motion.durations.base;
    const [x1, y1, x2, y2] = entering ? motion.easings.decelerate : motion.easings.accelerate;
    Animated.timing(progress, {
      toValue: entering ? 1 : 0,
      duration,
      easing: Easing.bezier(x1, y1, x2, y2),
      useNativeDriver: true,
    }).start(({ finished }) => {
      if (finished && !entering) setMounted(false);
    });
  }, [visible, mounted, reduceMotion, progress, motion, drag]);

  if (!mounted) return null;

  const slide = reduceMotion
    ? 0
    : progress.interpolate({ inputRange: [0, 1], outputRange: [windowHeight, 0] });
  const travel = Animated.add(slide, drag);

  return (
    <Modal transparent visible animationType="none" statusBarTranslucent onRequestClose={onClose}>
      <KeyboardAvoidingView
        style={{ flex: 1, justifyContent: 'flex-end' }}
        behavior={process.env.EXPO_OS === 'ios' ? 'padding' : undefined}
      >
        <Animated.View
          style={{
            position: 'absolute',
            top: 0,
            right: 0,
            bottom: 0,
            left: 0,
            opacity: progress,
            backgroundColor: colors.overlay,
          }}
        >
          <Pressable
            testID={testID ? `${testID}-scrim` : undefined}
            accessibilityRole="button"
            accessibilityLabel={t('ui.sheetHandle')}
            onPress={onClose}
            style={{ flex: 1 }}
          />
        </Animated.View>
        <Animated.View
          testID={testID}
          accessibilityViewIsModal
          onAccessibilityEscape={onClose}
          style={{
            transform: [{ translateY: travel }],
            opacity: reduceMotion ? progress : 1,
            maxHeight: windowHeight - insets.top - spacing.xl,
            width: '100%',
            maxWidth: sizes.contentMaxWidth,
            alignSelf: 'center',
            borderTopLeftRadius: radii.xl,
            borderTopRightRadius: radii.xl,
            borderCurve: 'continuous',
            backgroundColor: colors.surface,
            boxShadow: elevation.high,
          }}
        >
          {/* The grab handle: drag it down to close. Closing has non-gesture routes too (scrim, back). */}
          <View
            testID={testID ? `${testID}-handle` : undefined}
            accessibilityElementsHidden
            importantForAccessibility="no-hide-descendants"
            style={{
              paddingVertical: spacing.md,
              alignItems: 'center',
            }}
            {...pan.panHandlers}
          >
            <View
              style={{
                width: sizes.avatarMd,
                height: spacing.xs,
                borderRadius: radii.pill,
                backgroundColor: colors.borderStrong,
              }}
            />
          </View>
          <ScrollView
            keyboardShouldPersistTaps="handled"
            contentContainerStyle={{
              paddingHorizontal: sizes.screenPadding,
              paddingTop: spacing.sm,
              paddingBottom: insets.bottom + spacing.lg,
              gap: spacing.md,
            }}
          >
            {title ? (
              <Text variant="title3" accessibilityRole="header">
                {title}
              </Text>
            ) : null}
            {children}
          </ScrollView>
        </Animated.View>
        <OverlayToast />
      </KeyboardAvoidingView>
    </Modal>
  );
}
