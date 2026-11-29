import {
  createContext,
  use,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { AccessibilityInfo, Modal, Pressable, View } from 'react-native';
import Animated, {
  Easing,
  useAnimatedStyle,
  useSharedValue,
  withDelay,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useTranslation } from 'react-i18next';

import { successHaptic } from '@/lib/haptics';

import { useTheme } from '../theme/theme-provider';
import { Button } from './button';
import { Confetti } from './confetti';
import { Text } from './text';
import { OverlayToast } from './toast';
import { Touchable } from './touchable';
import { useReduceMotionState } from './use-reduce-motion';

export type CelebrationOptions = {
  /** The headline, already localized ("Badge earned"). */
  title: string;
  subtitle?: string;
  /** A short extra sentence under the subtitle (what a badge celebrates), already localized. */
  detail?: string;
  /** Where this one sits in a sequence ("1 of 3"), already localized. Shown above the art. */
  step?: string;
  /** When given, a "skip" control that closes this celebration and every one still waiting. */
  skipAllLabel?: string;
  /** A hero number such as the points won, already formatted ("+120"). */
  value?: string;
  /** Slot for the badge emblem or other art, shown above the title. */
  art?: ReactNode;
  /** Defaults to the localized "Continue". */
  dismissLabel?: string;
  /** Called after this celebration is dismissed (before the next one starts). */
  onDismiss?: () => void;
};

export type CelebrationApi = {
  /** Shows the celebration now, or after the ones already waiting. */
  show: (options: CelebrationOptions) => void;
  /** Dismisses the one on screen; the next one in the queue starts. */
  dismiss: () => void;
  /** Dismisses the one on screen and every one waiting; each `onDismiss` runs in order. */
  dismissAll: () => void;
};

const CelebrationContext = createContext<CelebrationApi | null>(null);

type Queued = CelebrationOptions & { id: number };

/**
 * Hosts the celebration overlay (badge earned, challenge completed, monthly win: UX-3).
 * Celebrations queue and play one after another. Mount once, inside the ToastProvider.
 */
export function CelebrationProvider({ children }: { children: ReactNode }) {
  const [queue, setQueue] = useState<readonly Queued[]>([]);
  // The ref is the source of truth for ordering, so rapid calls never lose or repeat an entry.
  const pending = useRef<readonly Queued[]>([]);
  const counter = useRef(0);

  const update = useCallback((next: readonly Queued[]) => {
    pending.current = next;
    setQueue(next);
  }, []);

  const show = useCallback(
    (options: CelebrationOptions) => {
      counter.current += 1;
      update([...pending.current, { ...options, id: counter.current }]);
    },
    [update],
  );

  const dismiss = useCallback(() => {
    const [head, ...rest] = pending.current;
    if (!head) return;
    update(rest);
    head.onDismiss?.();
  }, [update]);

  const dismissAll = useCallback(() => {
    const all = pending.current;
    if (all.length === 0) return;
    update([]);
    all.forEach((entry) => entry.onDismiss?.());
  }, [update]);

  const api = useMemo<CelebrationApi>(
    () => ({ show, dismiss, dismissAll }),
    [show, dismiss, dismissAll],
  );
  const current = queue[0];

  return (
    <CelebrationContext value={api}>
      {children}
      {current ? (
        <CelebrationOverlay
          key={current.id}
          options={current}
          onDismiss={dismiss}
          onDismissAll={dismissAll}
        />
      ) : null}
    </CelebrationContext>
  );
}

/** Imperative celebration API. Requires a CelebrationProvider above. */
export function useCelebration(): CelebrationApi {
  const api = use(CelebrationContext);
  if (!api) throw new Error('useCelebration must be used inside a CelebrationProvider');
  return api;
}

function CelebrationOverlay({
  options,
  onDismiss,
  onDismissAll,
}: {
  options: CelebrationOptions;
  onDismiss: () => void;
  onDismissAll: () => void;
}) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, motion, radii } = useTheme();
  const reduceMotion = useReduceMotionState();
  const { celebration, durations, springs, listEntrance } = motion;
  const step = (name: (typeof celebration.steps)[number]['name']) =>
    celebration.steps.find((s) => s.name === name)!;

  // Everything below starts from the first frame once the reduce-motion setting is known, so a
  // user with reduce motion on never sees a flash of movement.
  const resolved = reduceMotion !== null;
  const still = reduceMotion === true;

  const dim = useSharedValue(0);
  const emblem = useSharedValue(0);
  const title = useSharedValue(0);
  const settle = useSharedValue(0);
  const [settled, setSettled] = useState(false);
  // A tap on the scrim skips the celebration once the title is there, so a stray tap right
  // after it appears never throws the reward away.
  const [titled, setTitled] = useState(false);

  useEffect(() => {
    if (!resolved) return;
    AccessibilityInfo.announceForAccessibility(
      [options.title, options.subtitle, options.detail, options.value].filter(Boolean).join('. '),
    );

    if (still) {
      void successHaptic();
      // Reduce motion: one quick cross-fade, no scale, travel or confetti (DESIGN_SYSTEM 7.5).
      const fade = { duration: durations.fast };
      dim.value = withTiming(1, fade);
      emblem.value = withTiming(1, fade);
      title.value = withTiming(1, fade);
      settle.value = withTiming(1, fade);
      return;
    }

    const dimStep = step('dim');
    const emblemStep = step('emblem');
    const titleStep = step('title');
    const settleStep = step('settle');
    dim.value = withTiming(1, { duration: dimStep.duration });
    emblem.value = withDelay(emblemStep.delay, withSpring(1, springs.bouncy));
    title.value = withDelay(
      titleStep.delay,
      withTiming(1, { duration: titleStep.duration, easing: Easing.out(Easing.cubic) }),
    );
    settle.value = withDelay(settleStep.delay, withTiming(1, { duration: settleStep.duration }));
    // One success haptic at the emblem step; the dismiss action becomes tappable at settle.
    const haptic = setTimeout(() => void successHaptic(), emblemStep.delay);
    const timer = setTimeout(() => setSettled(true), settleStep.delay);
    const titleTimer = setTimeout(() => setTitled(true), titleStep.delay);
    return () => {
      clearTimeout(haptic);
      clearTimeout(timer);
      clearTimeout(titleTimer);
    };
    // The choreography runs once per celebration, when the reduce-motion setting is known.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resolved, still]);

  const scrimStyle = useAnimatedStyle(() => ({ opacity: dim.value }));
  const emblemStyle = useAnimatedStyle(() => ({
    opacity: emblem.value,
    transform: [{ scale: 0.6 + 0.4 * emblem.value }],
  }));
  const titleStyle = useAnimatedStyle(() => ({
    opacity: title.value,
    transform: [{ translateY: (1 - title.value) * listEntrance.translateY }],
  }));
  const settleStyle = useAnimatedStyle(() => ({ opacity: settle.value }));

  return (
    <Modal transparent visible animationType="none" statusBarTranslucent onRequestClose={onDismiss}>
      <View
        testID="celebration"
        accessibilityViewIsModal
        onAccessibilityEscape={onDismiss}
        style={{ flex: 1, alignItems: 'center', justifyContent: 'center' }}
      >
        <Animated.View
          style={[
            { position: 'absolute', top: 0, right: 0, bottom: 0, left: 0 },
            { backgroundColor: colors.overlay },
            scrimStyle,
          ]}
        >
          <Pressable
            testID="celebration-scrim"
            accessible={false}
            importantForAccessibility="no"
            disabled={!(titled || still)}
            onPress={onDismiss}
            style={{ flex: 1 }}
          />
        </Animated.View>

        {resolved && !still ? (
          <Confetti
            testID="celebration-confetti"
            count={celebration.confettiCount}
            gravity={celebration.confettiGravity}
            durationMs={durations.celebration}
            colors={['primary', 'accent', 'gold', 'surface']}
          />
        ) : null}

        <View
          style={{
            width: '100%',
            maxWidth: sizes.contentMaxWidth,
            alignItems: 'center',
            gap: spacing.lg,
            paddingHorizontal: sizes.screenPadding * 2,
          }}
        >
          {options.step ? (
            <Text variant="label" color="textInverse" align="center" testID="celebration-step">
              {options.step}
            </Text>
          ) : null}
          {options.art ? (
            <Animated.View testID="celebration-art" style={emblemStyle}>
              {options.art}
            </Animated.View>
          ) : null}
          <Animated.View style={[{ alignItems: 'center', gap: spacing.sm }, titleStyle]}>
            <Text variant="display" color="textInverse" align="center" accessibilityRole="header">
              {options.title}
            </Text>
            {options.value ? (
              <Text variant="numeralHero" align="center" style={{ color: colors.gold }}>
                {options.value}
              </Text>
            ) : null}
            {options.subtitle ? (
              <Text variant="bodyLarge" color="textInverse" align="center">
                {options.subtitle}
              </Text>
            ) : null}
            {options.detail ? (
              <Text variant="body" color="textInverse" align="center">
                {options.detail}
              </Text>
            ) : null}
          </Animated.View>
          <Animated.View
            style={[{ marginTop: spacing.md, borderRadius: radii.md }, settleStyle]}
            pointerEvents={settled || still ? 'auto' : 'none'}
          >
            <Button
              label={options.dismissLabel ?? t('ui.celebration.dismiss')}
              onPress={onDismiss}
              testID="celebration-dismiss"
            />
          </Animated.View>
          {options.skipAllLabel ? (
            <Touchable
              testID="celebration-skip-all"
              accessibilityRole="button"
              accessibilityLabel={options.skipAllLabel}
              onPress={onDismissAll}
              style={{
                minHeight: sizes.touchTarget,
                justifyContent: 'center',
                paddingHorizontal: spacing.lg,
              }}
            >
              <Text variant="label" color="textInverse">
                {options.skipAllLabel}
              </Text>
            </Touchable>
          ) : null}
        </View>
        <OverlayToast />
      </View>
    </Modal>
  );
}
