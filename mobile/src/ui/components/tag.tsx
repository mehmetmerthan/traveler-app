import { View, type StyleProp, type ViewStyle } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';

export type TagTone = 'neutral' | 'primary' | 'accent' | 'success' | 'warning' | 'danger' | 'info';

export type TagProps = {
  label: string;
  tone?: TagTone;
  icon?: IconName;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const tones: Record<TagTone, { bg: ColorToken; fg: ColorToken }> = {
  neutral: { bg: 'sunken', fg: 'textSecondary' },
  primary: { bg: 'primarySoft', fg: 'onPrimarySoft' },
  accent: { bg: 'accentSoft', fg: 'onAccentSoft' },
  success: { bg: 'successSoft', fg: 'onSuccessSoft' },
  warning: { bg: 'warningSoft', fg: 'onWarningSoft' },
  danger: { bg: 'dangerSoft', fg: 'onDangerSoft' },
  info: { bg: 'infoSoft', fg: 'onInfoSoft' },
};

/** Small non-interactive pill for status and categories. Status tones always carry text. */
export function Tag({ label, tone = 'neutral', icon, testID, style }: TagProps) {
  const { colors, spacing, radii } = useTheme();
  const spec = tones[tone];
  return (
    <View
      testID={testID}
      style={[
        {
          flexDirection: 'row',
          alignItems: 'center',
          alignSelf: 'flex-start',
          gap: spacing.xs,
          paddingVertical: spacing.xxs,
          paddingHorizontal: spacing.sm,
          borderRadius: radii.pill,
          backgroundColor: colors[spec.bg],
        },
        style,
      ]}
    >
      {icon ? <Icon name={icon} size="xs" color={spec.fg} /> : null}
      <Text variant="caption" color={spec.fg}>
        {label}
      </Text>
    </View>
  );
}
