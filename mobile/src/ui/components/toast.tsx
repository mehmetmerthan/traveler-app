import {
  createContext,
  use,
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { AccessibilityInfo, Animated, View } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';
import { useInsets } from './use-insets';
import { useReduceMotion } from './use-reduce-motion';

export type ToastTone = 'neutral' | 'success' | 'error' | 'info';

export type ToastOptions = {
  /** Already localized. */
  message: string;
  tone?: ToastTone;
  /** Milliseconds until it disappears. Defaults to `defaultToastDurationMs`. */
  durationMs?: number;
  /** One optional action, for example "Undo". */
  actionLabel?: string;
  onAction?: () => void;
};

export type ToastApi = {
  show: (options: ToastOptions) => void;
  dismiss: () => void;
};

/** How long a toast stays when the caller gives no duration (a presentation value). */
export const defaultToastDurationMs = 4000;

type ActiveToast = ToastOptions & { id: number };

const ToastContext = createContext<ToastApi | null>(null);

/**
 * What the overlay layers need from the provider. A React Native `Modal` draws in its own native
 * window above everything else, so a toast rendered at the root is hidden while a Dialog or
 * sheet is open (D-043). Each overlay therefore mounts an `OverlayToast` inside its own
 * `Modal`; the most recently opened overlay shows the toast and the root stays quiet.
 */
type ToastHost = {
  active: ActiveToast | null;
  topOverlay: string | null;
  registerOverlay: (id: string) => () => void;
  dismiss: () => void;
};

const ToastHostContext = createContext<ToastHost | null>(null);

/** Shows toasts through `useToast()`. One toast at a time: a new one replaces the current one. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [active, setActive] = useState<ActiveToast | null>(null);
  const [overlays, setOverlays] = useState<readonly string[]>([]);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const counter = useRef(0);

  const clearTimer = useCallback(() => {
    if (timer.current) clearTimeout(timer.current);
    timer.current = null;
  }, []);

  const dismiss = useCallback(() => {
    clearTimer();
    setActive(null);
  }, [clearTimer]);

  const show = useCallback(
    (options: ToastOptions) => {
      clearTimer();
      counter.current += 1;
      setActive({ ...options, id: counter.current });
      AccessibilityInfo.announceForAccessibility(options.message);
      timer.current = setTimeout(() => {
        timer.current = null;
        setActive(null);
      }, options.durationMs ?? defaultToastDurationMs);
    },
    [clearTimer],
  );

  useEffect(() => clearTimer, [clearTimer]);

  const api = useMemo<ToastApi>(() => ({ show, dismiss }), [show, dismiss]);

  const registerOverlay = useCallback((id: string) => {
    setOverlays((current) => [...current, id]);
    return () => setOverlays((current) => current.filter((other) => other !== id));
  }, []);

  const topOverlay = overlays.length > 0 ? overlays[overlays.length - 1] : null;
  const host = useMemo<ToastHost>(
    () => ({ active, topOverlay, registerOverlay, dismiss }),
    [active, topOverlay, registerOverlay, dismiss],
  );

  return (
    <ToastContext value={api}>
      <ToastHostContext value={host}>
        {children}
        {active && topOverlay === null ? (
          <ToastView key={active.id} toast={active} onDismiss={dismiss} />
        ) : null}
      </ToastHostContext>
    </ToastContext>
  );
}

/**
 * Place once inside every `Modal`-based overlay. Shows the active toast above that overlay
 * while it is the topmost one; renders nothing otherwise (and without a ToastProvider).
 */
export function OverlayToast() {
  const host = use(ToastHostContext);
  const id = useId();
  const register = host?.registerOverlay;
  useEffect(() => register?.(id), [register, id]);
  if (!host?.active || host.topOverlay !== id) return null;
  return <ToastView key={host.active.id} toast={host.active} onDismiss={host.dismiss} />;
}

/** Imperative toast API for event handlers and effects. Requires a ToastProvider above. */
export function useToast(): ToastApi {
  const api = use(ToastContext);
  if (!api) throw new Error('useToast must be used inside a ToastProvider');
  return api;
}

const tones: Record<ToastTone, { bg: ColorToken; icon?: IconName }> = {
  neutral: { bg: 'inverse' },
  success: { bg: 'success', icon: 'check-circle-outline' },
  error: { bg: 'danger', icon: 'alert-circle-outline' },
  info: { bg: 'info', icon: 'information-outline' },
};

function ToastView({ toast, onDismiss }: { toast: ActiveToast; onDismiss: () => void }) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii, elevation, motion } = useTheme();
  const insets = useInsets();
  const reduceMotion = useReduceMotion();
  const [appear] = useState(() => new Animated.Value(0));
  const spec = tones[toast.tone ?? 'neutral'];

  useEffect(() => {
    if (reduceMotion) {
      appear.setValue(1);
      return;
    }
    Animated.timing(appear, {
      toValue: 1,
      duration: motion.durations.fast,
      useNativeDriver: true,
    }).start();
  }, [appear, reduceMotion, motion.durations.fast]);

  return (
    <View
      pointerEvents="box-none"
      style={{
        position: 'absolute',
        top: insets.top + spacing.sm,
        left: sizes.screenPadding,
        right: sizes.screenPadding,
        alignItems: 'center',
      }}
    >
      <Animated.View
        testID="toast"
        accessibilityRole="alert"
        accessibilityLiveRegion="polite"
        style={{
          opacity: appear,
          width: '100%',
          maxWidth: sizes.contentMaxWidth,
          flexDirection: 'row',
          alignItems: 'center',
          gap: spacing.md,
          paddingVertical: spacing.md,
          paddingLeft: spacing.lg,
          paddingRight: spacing.sm,
          borderRadius: radii.md,
          borderCurve: 'continuous',
          backgroundColor: colors[spec.bg],
          boxShadow: elevation.high,
        }}
      >
        {spec.icon ? <Icon name={spec.icon} color="textInverse" /> : null}
        <Text variant="body" color="textInverse" style={{ flex: 1 }}>
          {toast.message}
        </Text>
        {toast.actionLabel ? (
          <Touchable
            accessibilityRole="button"
            accessibilityLabel={toast.actionLabel}
            onPress={() => {
              toast.onAction?.();
              onDismiss();
            }}
            style={{
              minHeight: sizes.touchTarget,
              paddingHorizontal: spacing.md,
              justifyContent: 'center',
            }}
          >
            <Text variant="label" color="textInverse">
              {toast.actionLabel}
            </Text>
          </Touchable>
        ) : (
          <Touchable
            accessibilityRole="button"
            accessibilityLabel={t('ui.dismiss')}
            onPress={onDismiss}
            style={{
              width: sizes.touchTarget,
              height: sizes.touchTarget,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Icon name="close" color="textInverse" />
          </Touchable>
        )}
      </Animated.View>
    </View>
  );
}
