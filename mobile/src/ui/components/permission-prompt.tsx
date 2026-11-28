import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { PermissionKind, PermissionState } from '@/lib/permissions/permissions';

import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Button } from './button';
import { EmptyState } from './empty-state';

export type PermissionPromptProps = {
  kind: PermissionKind;
  /**
   * `undetermined`: explains why before the system dialog. `denied`: explains what is missing
   * and offers to ask again. `blocked`: sends the user to the system settings.
   */
  state: Exclude<PermissionState, 'granted'>;
  /** Shows the system dialog (the helper's `request`). */
  onAllow: () => void;
  /** Opens the system settings. Defaults to `Linking.openSettings()` through the caller's helper. */
  onOpenSettings: () => void;
  /** Optional dismissal: the feature works without this permission ("Not now"). */
  onNotNow?: () => void;
  /** The system dialog is open: the button shows its busy state. */
  busy?: boolean;
  /** Overrides the default copy for this kind (already localized). */
  title?: string;
  body?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const icons: Record<PermissionKind, IconName> = {
  location: 'map-marker-outline',
  camera: 'camera-outline',
  photos: 'image-multiple-outline',
  notifications: 'bell-outline',
};

/**
 * Explains a permission before asking (PERM-2) and what to do after a refusal (PERM-4):
 * rationale, then "Continue"; denied, then "Try again"; blocked, then "Open settings".
 */
export function PermissionPrompt({
  kind,
  state,
  onAllow,
  onOpenSettings,
  onNotNow,
  busy = false,
  title,
  body,
  testID,
  style,
}: PermissionPromptProps) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const copy = state === 'undetermined' ? 'rationale' : state;
  const action =
    state === 'blocked'
      ? {
          label: t('permissions.openSettings'),
          onPress: onOpenSettings,
          icon: 'cog-outline' as const,
        }
      : {
          label: state === 'denied' ? t('permissions.tryAgain') : t('permissions.allow'),
          onPress: onAllow,
          loading: busy,
        };

  return (
    <View testID={testID} style={style}>
      <EmptyState
        icon={icons[kind]}
        tone={state === 'undetermined' ? 'primary' : 'neutral'}
        title={title ?? t(`permissions.${kind}.title`)}
        body={body ?? t(`permissions.${kind}.${copy}`)}
        action={action}
      />
      {onNotNow ? (
        <View style={{ alignItems: 'center', marginTop: -spacing.md }}>
          <Button label={t('permissions.notNow')} variant="ghost" onPress={onNotNow} />
        </View>
      ) : null}
    </View>
  );
}
