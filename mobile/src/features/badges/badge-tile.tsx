import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import { BadgeArt, Text, Touchable, useTheme } from '@/ui';

import { badgeArtFor, monthLabel, progressPercent } from './badge-presentation';

/** What a tile needs of a `UserBadge` (the `UserBadgeFields` fragment). */
export type BadgeTileData = {
  isEarned: boolean;
  month?: string | null;
  progress: { current: number; target: number };
  badge: { id: string; name: string; group: string; tier: string; artworkKey: string };
};

/**
 * One badge of the collection grid: the art in its state, the name, and for a badge in progress
 * "current / target". The whole tile opens the badge detail. The label says the state in words,
 * so earned, locked and in progress never rely on color.
 */
export function BadgeTile({
  item,
  onPress,
  testID,
}: {
  item: BadgeTileData;
  onPress: () => void;
  testID?: string;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const { state, fraction } = badgeArtFor(item);
  const name = item.badge.name;
  const label =
    state === 'earned'
      ? t('badgeArt.earned', { name })
      : state === 'inProgress'
        ? t('badgeArt.inProgress', { name, percent: progressPercent(item.progress) })
        : t('badgeArt.locked', { name });

  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      feedback="scale"
      style={{ flex: 1, alignItems: 'center', gap: spacing.xs, paddingVertical: spacing.sm }}
    >
      <BadgeArt
        artworkKey={item.badge.artworkKey}
        group={item.badge.group}
        tier={item.badge.tier}
        state={state}
        progress={fraction}
        size="md"
        decorative
        monthLabel={monthLabel(item.month, format.lang)}
        testID={testID ? `${testID}-art` : undefined}
      />
      <Text
        variant="caption"
        color={state === 'locked' ? 'textSecondary' : 'textPrimary'}
        numberOfLines={2}
        style={{ textAlign: 'center' }}
      >
        {name}
      </Text>
      {state === 'inProgress' ? (
        <View>
          <Text variant="caption" color="textSecondary">
            {t('badges.progressShort', {
              current: format.number(item.progress.current),
              target: format.number(item.progress.target),
            })}
          </Text>
        </View>
      ) : null}
    </Touchable>
  );
}
