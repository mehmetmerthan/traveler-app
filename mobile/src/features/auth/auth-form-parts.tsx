import { Stack } from 'expo-router';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { Button, Icon, Screen, Text, useTheme, useToast } from '@/ui';

import { useAuth, useResendCountdown } from './auth-provider';
import type { CodeKind } from './cooldown-store';

/** Shared frame of the signed-out forms: native back header, heading, form, footer links. */
export function AuthFormScreen({
  testID,
  title,
  subtitle,
  children,
  footer,
}: {
  testID: string;
  title: string;
  subtitle?: string;
  children: ReactNode;
  footer?: ReactNode;
}) {
  const { spacing } = useTheme();
  return (
    <>
      <Stack.Screen options={{ title: '' }} />
      <Screen testID={testID} keyboardAvoiding>
        <View style={{ gap: spacing.xl, paddingTop: spacing.md }}>
          <View style={{ gap: spacing.sm }}>
            <Text variant="title1" accessibilityRole="header">
              {title}
            </Text>
            {subtitle ? (
              <Text variant="bodyLarge" color="textSecondary">
                {subtitle}
              </Text>
            ) : null}
          </View>
          <View style={{ gap: spacing.lg }}>{children}</View>
          {footer ? <View style={{ gap: spacing.xs, alignItems: 'center' }}>{footer}</View> : null}
        </View>
      </Screen>
    </>
  );
}

/** Form-level failure, announced when it appears. The text is already localized. */
export function FormBanner({ message, testID }: { message: string | null; testID?: string }) {
  const { spacing, colors, radii } = useTheme();
  if (!message) return null;
  return (
    <View
      testID={testID ?? 'form-error'}
      accessibilityRole="alert"
      accessibilityLiveRegion="polite"
      style={{
        flexDirection: 'row',
        gap: spacing.sm,
        padding: spacing.md,
        borderRadius: radii.sm,
        backgroundColor: colors.dangerSoft,
        alignItems: 'flex-start',
      }}
    >
      <Icon name="alert-circle-outline" size="md" color="danger" />
      <Text variant="body" color="danger" style={{ flex: 1 }}>
        {message}
      </Text>
    </View>
  );
}

/**
 * "Send a new code" with the server's countdown. The wait comes from the last code request
 * (`resendCooldownSeconds`) or from a `RATE_LIMITED` answer (`retryAfterSeconds`), never from a
 * constant. `prominent` raises it to a filled button after an expired or exhausted code.
 */
export function ResendCode({
  kind,
  email,
  canSend,
  prominent = false,
}: {
  kind: CodeKind;
  email: string;
  /** False while the address is not a valid email yet. */
  canSend: boolean;
  prominent?: boolean;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const toast = useToast();
  const message = useErrorMessage();
  const format = useFormat();
  const { spacing } = useTheme();
  const seconds = useResendCountdown(kind, email);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function resend() {
    if (busy || seconds > 0 || !canSend) return;
    setBusy(true);
    setError(null);
    try {
      if (kind === 'verify') await auth.resendVerificationCode(email.trim());
      else await auth.requestPasswordReset(email.trim());
      toast.show({ message: t('auth.resend.sent'), tone: 'success' });
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  const waiting = seconds > 0;
  return (
    <View style={{ gap: spacing.sm }}>
      <FormBanner message={error} testID="resend-error" />
      <Button
        testID="resend-code"
        label={
          waiting
            ? t('auth.resend.wait', { seconds: format.number(seconds) })
            : t('auth.resend.action')
        }
        variant={prominent ? 'primary' : 'secondary'}
        icon="email-fast-outline"
        fullWidth
        loading={busy}
        disabled={waiting || !canSend}
        onPress={() => void resend()}
      />
    </View>
  );
}
