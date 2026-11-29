import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useFormat } from '@/lib/format/use-format';
import { Icon, Tag, Text, useTheme } from '@/ui';

import type { ObtainableBadge, PlaceDetail } from './place-types';

const tierTone = { STANDARD: 'neutral', SPECIAL: 'accent' } as const;

function BadgeLine({ badge, onAccent }: { badge: ObtainableBadge; onAccent: boolean }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, sizes, radii } = useTheme();
  const tone = Object.hasOwn(tierTone, badge.tier)
    ? tierTone[badge.tier as keyof typeof tierTone]
    : null;
  const ink = onAccent ? 'onAccentSoft' : 'textPrimary';
  const points = format.points(badge.rewardPoints);
  return (
    <View
      testID={`place-badge-${badge.id}`}
      accessible
      accessibilityLabel={t('places.detail.badges.lineLabel', { name: badge.name, points })}
      style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}
    >
      <View
        style={{
          width: sizes.avatarMd,
          height: sizes.avatarMd,
          borderRadius: radii.pill,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: colors.surface,
        }}
      >
        <Icon name="medal-outline" color="textPrimary" />
      </View>
      <View style={{ flex: 1, gap: spacing.xxs }}>
        <Text variant="bodyStrong" color={ink}>
          {badge.name}
        </Text>
        <Text variant="caption" color={onAccent ? 'onAccentSoft' : 'textSecondary'}>
          {t('places.detail.badges.reward', { points })}
        </Text>
      </View>
      {tone ? <Tag tone={tone} label={t(`places.detail.badges.tier.${badge.tier}`)} /> : null}
    </View>
  );
}

/**
 * The obtainable-badges area (PLC-2). Prominent when a valid check-in here can earn a landmark
 * badge (`grantsBadge`); lists the badges the server names (an empty list until Phase 5, when the
 * promise stands without names); a quiet line when nothing is linked to the place.
 */
export function PlaceBadges({ place }: { place: PlaceDetail }) {
  const { t } = useTranslation();
  const { colors, spacing, radii } = useTheme();
  const badges = place.obtainableBadges;

  if (!place.grantsBadge && badges.length === 0) {
    return (
      <View testID="place-badges-none" style={{ gap: spacing.xs }}>
        <Text variant="title3" accessibilityRole="header">
          {t('places.detail.badges.title')}
        </Text>
        <Text variant="body" color="textSecondary">
          {t('places.detail.badges.none')}
        </Text>
      </View>
    );
  }

  return (
    <View style={{ gap: spacing.md }}>
      <Text variant="title3" accessibilityRole="header">
        {t('places.detail.badges.title')}
      </Text>
      <View
        testID={place.grantsBadge ? 'place-badges-grants' : 'place-badges-list'}
        style={{
          gap: spacing.md,
          padding: spacing.lg,
          borderRadius: radii.md,
          borderCurve: 'continuous',
          backgroundColor: place.grantsBadge ? colors.accentSoft : colors.sunken,
        }}
      >
        {place.grantsBadge ? (
          <View style={{ gap: spacing.xs }}>
            <Text variant="bodyStrong" color="onAccentSoft">
              {t('places.detail.badges.grantsTitle')}
            </Text>
            <Text variant="body" color="onAccentSoft">
              {badges.length > 0
                ? t('places.detail.badges.grantsBody')
                : t('places.detail.badges.grantsBodyNoNames')}
            </Text>
          </View>
        ) : null}
        {badges.map((badge) => (
          <BadgeLine key={badge.id} badge={badge} onAccent={place.grantsBadge} />
        ))}
      </View>
    </View>
  );
}
