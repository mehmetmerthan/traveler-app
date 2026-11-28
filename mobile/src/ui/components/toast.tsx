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

/** Shows toasts through `useToast()`. One toast at a time: a new one replaces the current one. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [active, setActive] = useState<ActiveToast | null>(null);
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

  return (
    <ToastContext value={api}>
      {children}
      {active ? <ToastView key={active.id} toast={active} onDismiss={dismiss} /> : null}
    </ToastContext>
  );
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
