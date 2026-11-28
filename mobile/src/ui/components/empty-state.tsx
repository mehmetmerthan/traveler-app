import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Button, type ButtonProps } from './button';
import { Icon } from './icon';
import { Text } from './text';

export type StateTone = 'primary' | 'accent' | 'danger' | 'neutral';

export type StateAction = Pick<ButtonProps, 'label' | 'onPress' | 'icon' | 'loading'> & {
  variant?: ButtonProps['variant'];
};

export type EmptyStateProps = {
  /** Defaults to a compass. Pick a glyph that fits the screen. */
  icon?: IconName;
  /** Defaults to the localized generic title. */
  title?: string;
  /** Say what to do next. Defaults to the localized generic line. */
  body?: string;
  action?: StateAction;
  tone?: StateTone;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const tones: Record<StateTone, { bg: ColorToken; fg: ColorToken }> = {
  primary: { bg: 'primarySoft', fg: 'onPrimarySoft' },
  accent: { bg: 'accentSoft', fg: 'onAccentSoft' },
  danger: { bg: 'dangerSoft', fg: 'onDangerSoft' },
  neutral: { bg: 'sunken', fg: 'textSecondary' },
};

/** Centered icon, title, one line of guidance and one action (DESIGN_SYSTEM 8.3). */
export function EmptyState({
  icon = 'compass-outline',
  title,
  body,
  action,
  tone = 'primary',
  testID,
  style,
}: EmptyStateProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  const spec = tones[tone];

  return (
    <View
      testID={testID}
      style={[{ alignItems: 'center', gap: spacing.md, padding: spacing.xxl }, style]}
    >
      <View
        style={{
          width: sizes.avatarXl,
          height: sizes.avatarXl,
          borderRadius: radii.pill,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: colors[spec.bg],
        }}
      >
        <Icon name={icon} size="xl" color={spec.fg} />
      </View>
      <Text variant="title3" align="center" accessibilityRole="header">
        {title ?? t('ui.empty.title')}
      </Text>
      <Text variant="body" color="textSecondary" align="center">
        {body ?? t('ui.empty.body')}
      </Text>
      {action ? (
        <Button
          label={action.label}
          onPress={action.onPress}
          icon={action.icon}
          loading={action.loading}
          variant={action.variant ?? 'primary'}
          style={{ marginTop: spacing.sm }}
        />
      ) : null}
    </View>
  );
}
