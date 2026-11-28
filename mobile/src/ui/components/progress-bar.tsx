import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';

export type ProgressTone = 'primary' | 'accent' | 'success';

export type ProgressBarProps = {
  /** Current progress; both numbers come from the API. */
  value: number;
  /** Target for `value`. Defaults to 1 (a 0..1 fraction). */
  max?: number;
  tone?: ProgressTone;
  /** What the bar measures, for example the challenge name. */
  accessibilityLabel?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Horizontal progress on a `sunken` track. The value is clamped to 0..max. */
export function ProgressBar({
  value,
  max = 1,
  tone = 'primary',
  accessibilityLabel,
  testID,
  style,
}: ProgressBarProps) {
  const { t } = useTranslation();
  const { colors, spacing, radii } = useTheme();
  const safeMax = max > 0 ? max : 1;
  const clamped = Math.min(Math.max(value, 0), safeMax);
  const fraction = clamped / safeMax;
  const percent = Math.round(fraction * 100);

  return (
    <View
      testID={testID}
      accessible
      accessibilityRole="progressbar"
      accessibilityLabel={accessibilityLabel}
      accessibilityValue={{
        min: 0,
        max: safeMax,
        now: clamped,
        text: t('ui.progress', { percent }),
      }}
      style={[
        {
          height: spacing.sm,
          borderRadius: radii.xs,
          overflow: 'hidden',
          backgroundColor: colors.sunken,
        },
        style,
      ]}
    >
      <View
        testID={testID ? `${testID}-fill` : undefined}
        style={{
          width: `${percent}%`,
          height: '100%',
          borderRadius: radii.xs,
          backgroundColor: colors[tone],
        }}
      />
    </View>
  );
}
