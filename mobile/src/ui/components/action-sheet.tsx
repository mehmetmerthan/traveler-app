import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { BottomSheet } from './bottom-sheet';
import { Button } from './button';
import { Divider } from './divider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';

export type ActionSheetAction = {
  key: string;
  label: string;
  icon?: IconName;
  /** Irreversible or risky: shown in the danger color. */
  destructive?: boolean;
  disabled?: boolean;
  onPress: () => void;
};

export type ActionSheetProps = {
  visible: boolean;
  onClose: () => void;
  title?: string;
  message?: string;
  actions: readonly ActionSheetAction[];
  /** Defaults to the localized "Cancel". */
  cancelLabel?: string;
  testID?: string;
};

/** A bottom sheet with a list of actions and a cancel button. Choosing an action closes it first. */
export function ActionSheet({
  visible,
  onClose,
  title,
  message,
  actions,
  cancelLabel,
  testID,
}: ActionSheetProps) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <BottomSheet visible={visible} onClose={onClose} title={title} testID={testID}>
      {message ? (
        <Text variant="body" color="textSecondary">
          {message}
        </Text>
      ) : null}
      <View>
        {actions.map((action, index) => (
          <View key={action.key}>
            {index > 0 ? <Divider /> : null}
            <Touchable
              accessibilityRole="button"
              accessibilityLabel={action.label}
              accessibilityState={{ disabled: !!action.disabled }}
              disabled={action.disabled}
              onPress={() => {
                onClose();
                action.onPress();
              }}
              style={{
                minHeight: sizes.touchTarget + spacing.sm,
                flexDirection: 'row',
                alignItems: 'center',
                gap: spacing.md,
              }}
            >
              {action.icon ? (
                <Icon
                  name={action.icon}
                  color={
                    action.disabled
                      ? 'disabledText'
                      : action.destructive
                        ? 'danger'
                        : 'textSecondary'
                  }
                />
              ) : null}
              <Text
                variant="bodyLarge"
                color={
                  action.disabled ? 'disabledText' : action.destructive ? 'danger' : 'textPrimary'
                }
                style={{ flex: 1 }}
              >
                {action.label}
              </Text>
            </Touchable>
          </View>
        ))}
      </View>
      <Button
        label={cancelLabel ?? t('ui.cancel')}
        variant="secondary"
        fullWidth
        onPress={onClose}
      />
    </BottomSheet>
  );
}
