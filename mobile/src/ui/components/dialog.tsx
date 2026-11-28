import type { ReactNode } from 'react';
import { Modal, Pressable, View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Button } from './button';
import { Surface } from './surface';
import { Text } from './text';
import { OverlayToast } from './toast';

export type DialogProps = {
  visible: boolean;
  title: string;
  message?: string;
  /** Extra content between the message and the buttons. */
  children?: ReactNode;
  /** Defaults to the localized "Confirm". Name the action: "Delete", "Sign out". */
  confirmLabel?: string;
  /** Defaults to the localized "Cancel". */
  cancelLabel?: string;
  onConfirm: () => void;
  onCancel: () => void;
  /** Red confirm button for irreversible actions. */
  destructive?: boolean;
  /** Confirm is in flight: its button shows busy and nothing can be dismissed by mistake. */
  loading?: boolean;
  /** Informational dialogs with a single button. */
  hideCancel?: boolean;
  testID?: string;
};

/** Centered confirmation dialog (confirm or destructive). Closing it is the caller's job. */
export function Dialog({
  visible,
  title,
  message,
  children,
  confirmLabel,
  cancelLabel,
  onConfirm,
  onCancel,
  destructive = false,
  loading = false,
  hideCancel = false,
  testID,
}: DialogProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes } = useTheme();
  return (
    <Modal
      visible={visible}
      transparent
      animationType="fade"
      statusBarTranslucent
      onRequestClose={loading ? undefined : onCancel}
    >
      <View
        testID={testID}
        accessibilityViewIsModal
        onAccessibilityEscape={loading ? undefined : onCancel}
        style={{
          flex: 1,
          alignItems: 'center',
          justifyContent: 'center',
          padding: sizes.screenPadding,
          backgroundColor: colors.overlay,
        }}
      >
        <Pressable
          accessible={false}
          importantForAccessibility="no"
          onPress={loading ? undefined : onCancel}
          style={{ position: 'absolute', top: 0, right: 0, bottom: 0, left: 0 }}
        />
        <Surface
          tone="surface"
          radius="xl"
          elevation="high"
          padding="xl"
          accessibilityRole="alert"
          style={{ width: '100%', maxWidth: sizes.contentMaxWidth, gap: spacing.md }}
        >
          <Text variant="title2" accessibilityRole="header">
            {title}
          </Text>
          {message ? (
            <Text variant="body" color="textSecondary">
              {message}
            </Text>
          ) : null}
          {children}
          <View
            style={{
              flexDirection: 'row',
              flexWrap: 'wrap',
              justifyContent: 'flex-end',
              gap: spacing.sm,
              marginTop: spacing.sm,
            }}
          >
            {hideCancel ? null : (
              <Button
                label={cancelLabel ?? t('ui.cancel')}
                variant="ghost"
                disabled={loading}
                onPress={onCancel}
              />
            )}
            <Button
              label={confirmLabel ?? t('ui.confirm')}
              variant={destructive ? 'destructive' : 'primary'}
              loading={loading}
              onPress={onConfirm}
            />
          </View>
        </Surface>
        <OverlayToast />
      </View>
    </Modal>
  );
}
