import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import { Icon, Text, borderWidths, categoryIcon, useTheme } from '@/ui';

/**
 * The pin of one visited place (DESIGN_SYSTEM 9.6): the category glyph in a `primary` disc with a
 * `surface` ring, so it reads on light, dark and satellite tiles alike. The selected place (its
 * sheet is open) turns `accent`. The disc is `avatarMd`; the frame around it is a full 44 pt
 * touch target.
 */
export function MapMarker({
  category,
  selected = false,
  testID,
}: {
  category: string;
  selected?: boolean;
  testID?: string;
}) {
  const { colors, sizes, radii } = useTheme();
  return (
    <View
      testID={testID}
      style={{
        width: sizes.touchTarget,
        height: sizes.touchTarget,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <View
        style={{
          width: sizes.avatarMd,
          height: sizes.avatarMd,
          borderRadius: radii.pill,
          borderWidth: borderWidths.medium,
          borderColor: colors.surface,
          backgroundColor: selected ? colors.accent : colors.primary,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <Icon name={categoryIcon(category)} size="sm" color="textInverse" />
      </View>
    </View>
  );
}

/** Which of the three cluster sizes a count gets; bigger groups get a bigger marker. */
export function clusterTier(count: number): 'small' | 'medium' | 'large' {
  if (count < 10) return 'small';
  if (count < 100) return 'medium';
  return 'large';
}

/**
 * The marker of several visited places: a `surface` disc with a `primary` ring and the count in
 * `numeralSmall`, so it is clearly not a pin. Three sizes by count (under 10, under 100, more).
 */
export function ClusterMarker({ count, testID }: { count: number; testID?: string }) {
  const { colors, sizes, spacing, radii } = useTheme();
  const format = useFormat();
  const tier = clusterTier(count);
  const diameter =
    tier === 'small'
      ? sizes.touchTarget
      : tier === 'medium'
        ? sizes.touchTarget + spacing.sm
        : sizes.avatarLg;
  return (
    <View
      testID={testID}
      style={{
        width: diameter,
        height: diameter,
        borderRadius: radii.pill,
        borderWidth: borderWidths.ring,
        borderColor: colors.primary,
        backgroundColor: colors.surface,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Text variant="numeralSmall" color="primary" numberOfLines={1}>
        {format.number(count)}
      </Text>
    </View>
  );
}
