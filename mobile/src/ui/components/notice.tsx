import { View, type StyleProp, type ViewStyle } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Button } from './button';
import { Icon } from './icon';
import { Text } from './text';

export type NoticeTone = 'info' | 'warning' | 'danger' | 'success';

export type NoticeAction = {
  label: string;
  onPress: () => void;
  /** The first action is the one to take; later ones are alternatives. */
  variant?: 'primary' | 'secondary';
  loading?: boolean;
  disabled?: boolean;
  testID?: string;
};

export type NoticeProps = {
  tone?: NoticeTone;
  icon?: IconName;
  title: string;
  /** What happened and what to do about it, already localized. */
  body?: string;
  actions?: readonly NoticeAction[];
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const tones: Record<NoticeTone, { bg: ColorToken; fg: ColorToken; icon: IconName }> = {
  info: { bg: 'infoSoft', fg: 'onInfoSoft', icon: 'information-outline' },
  warning: { bg: 'warningSoft', fg: 'onWarningSoft', icon: 'alert-outline' },
  danger: { bg: 'dangerSoft', fg: 'onDangerSoft', icon: 'alert-circle-outline' },
  success: { bg: 'successSoft', fg: 'onSuccessSoft', icon: 'check-circle-outline' },
};

/**
 * An inline message inside a screen's flow: a tinted panel with an icon, a title, one explaining
 * line and up to two actions. It keeps the form around it on screen (unlike `ErrorState`, which
 * replaces a whole screen), so the user never loses what they typed. Announced when it appears.
 */
export function Notice({
  tone = 'info',
  icon,
  title,
  body,
  actions = [],
  testID,
  style,
}: NoticeProps) {
  const { colors, spacing, radii } = useTheme();
  const spec = tones[tone];

  return (
    <View
      testID={testID}
      accessible
      accessibilityRole={tone === 'danger' ? 'alert' : undefined}
      accessibilityLiveRegion="polite"
      accessibilityLabel={body ? `${title}. ${body}` : title}
      style={[
        {
          gap: spacing.md,
          padding: spacing.lg,
          borderRadius: radii.md,
          borderCurve: 'continuous',
          backgroundColor: colors[spec.bg],
        },
        style,
      ]}
    >
      <View style={{ flexDirection: 'row', gap: spacing.md }}>
        <Icon name={icon ?? spec.icon} color={spec.fg} />
        <View style={{ flex: 1, gap: spacing.xs }}>
          <Text variant="bodyStrong" color={spec.fg}>
            {title}
          </Text>
          {body ? (
            <Text variant="body" color={spec.fg}>
              {body}
            </Text>
          ) : null}
        </View>
      </View>
      {actions.length > 0 ? (
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm }}>
          {actions.map((action, index) => (
            <Button
              key={action.label}
              testID={action.testID}
              label={action.label}
              onPress={action.onPress}
              variant={action.variant ?? (index === 0 ? 'primary' : 'secondary')}
              loading={action.loading}
              disabled={action.disabled}
              size="sm"
            />
          ))}
        </View>
      ) : null}
    </View>
  );
}
