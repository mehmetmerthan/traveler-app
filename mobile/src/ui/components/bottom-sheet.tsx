import { useEffect, useState, type ReactNode } from 'react';
import {
  Animated,
  Easing,
  KeyboardAvoidingView,
  Modal,
  Pressable,
  ScrollView,
  View,
  useWindowDimensions,
} from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Text } from './text';
import { OverlayToast } from './toast';
import { useInsets } from './use-insets';
import { useReduceMotion } from './use-reduce-motion';

export type BottomSheetProps = {
  visible: boolean;
  /** Called for the scrim tap and the Android back button. The caller sets `visible` to false. */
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

  // Mount before the enter animation; unmount only after the exit animation finished.
  if (visible && !mounted) setMounted(true);

  useEffect(() => {
    if (!mounted) return;
    const entering = visible;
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
  }, [visible, mounted, reduceMotion, progress, motion]);

  if (!mounted) return null;

  const travel = reduceMotion
    ? 0
    : progress.interpolate({ inputRange: [0, 1], outputRange: [windowHeight, 0] });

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
          <View
            accessibilityElementsHidden
            importantForAccessibility="no-hide-descendants"
            style={{
              alignSelf: 'center',
              width: sizes.avatarMd,
              height: spacing.xs,
              marginTop: spacing.sm,
              borderRadius: radii.pill,
              backgroundColor: colors.borderStrong,
            }}
          />
          <ScrollView
            keyboardShouldPersistTaps="handled"
            contentContainerStyle={{
              paddingHorizontal: sizes.screenPadding,
              paddingTop: spacing.lg,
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
