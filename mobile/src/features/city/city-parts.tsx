import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import type { CityQuery } from '@/graphql/graphql';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Card, Icon, Skeleton, SkeletonGroup, Tag, Text, useTheme } from '@/ui';

export type CityData = CityQuery['city'];

/** The name of the city, its country and how many places it holds. */
export function CityHero({ city }: { city: CityData }) {
  const format = useFormat();
  const { colors, spacing, sizes, radii } = useTheme();
  return (
    <View
      testID="city-hero"
      style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.lg }}
    >
      <View
        style={{
          width: sizes.avatarLg,
          height: sizes.avatarLg,
          borderRadius: radii.xl,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: colors.infoSoft,
        }}
      >
        <Icon name="city-variant-outline" size="xl" color="onInfoSoft" />
      </View>
      <View style={{ flex: 1, gap: spacing.xs }}>
        <Text variant="title1" accessibilityRole="header">
          {city.name}
        </Text>
        <Text variant="body" color="textSecondary">
          {format.country(city.countryCode)}
        </Text>
        <Tag
          testID="city-places-count"
          tone="neutral"
          icon="map-marker-outline"
          label={format.count('map.counts.places', city.placesCount)}
        />
      </View>
    </View>
  );
}

/**
 * The city's badge. The server returns no badge until the badge catalog exists, and none for
 * cities without one, so the empty state says that plainly instead of promising one.
 */
export function CityBadgeArea({ city }: { city: CityData }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, sizes, radii } = useTheme();
  const badge = city.badge;
  return (
    <Card
      testID={badge ? 'city-badge' : 'city-badge-none'}
      padding="md"
      onPress={badge ? () => router.push(routes.badge(badge.id)) : undefined}
      accessibilityLabel={
        badge ? t('city.badge.label', { name: badge.name }) : t('city.badge.noneTitle')
      }
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarMd,
            height: sizes.avatarMd,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: badge ? colors.accentSoft : colors.sunken,
          }}
        >
          <Icon
            name={badge ? 'medal-outline' : 'lock-outline'}
            color={badge ? 'onAccentSoft' : 'textSecondary'}
          />
        </View>
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text variant="bodyStrong">{badge ? badge.name : t('city.badge.noneTitle')}</Text>
          <Text variant="caption" color="textSecondary">
            {badge
              ? t('city.badge.reward', { points: format.points(badge.rewardPoints) })
              : t('city.badge.noneBody')}
          </Text>
        </View>
        {badge ? <Icon name="chevron-right" color="textSecondary" /> : null}
      </View>
    </Card>
  );
}

/** Placeholder for the head of the page while the city loads. */
export function CitySkeleton({ testID }: { testID?: string }) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID={testID}
      accessibilityLabel={t('city.loading')}
      style={{ gap: spacing.lg, paddingTop: spacing.lg }}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.lg }}>
        <Skeleton shape="block" width={sizes.avatarLg} height={sizes.avatarLg} />
        <View style={{ flex: 1, gap: spacing.sm }}>
          <Skeleton shape="line" width="60%" height={sizes.iconLg} />
          <Skeleton shape="line" width="35%" />
        </View>
      </View>
      <Skeleton shape="block" height={sizes.avatarLg} />
      <Skeleton shape="block" height={sizes.buttonHeightLg} />
      <Skeleton shape="block" height={sizes.avatarLg} />
    </SkeletonGroup>
  );
}
