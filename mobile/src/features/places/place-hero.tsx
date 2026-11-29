import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { ProfileCover } from '@/features/profile/profile-images';
import { useFormat } from '@/lib/format/use-format';
import { Icon, Tag, Text, categoryIcon, useTheme } from '@/ui';

import type { PlaceDetail } from './place-types';

/** Locality, province and country as one line, without repeats: "Beyoglu, Istanbul, Turkiye". */
export function placeRegion(
  place: Pick<PlaceDetail, 'locality' | 'adminArea'>,
  countryName: string,
) {
  return [place.locality, place.adminArea, countryName]
    .filter((part): part is string => !!part)
    .filter((part, index, all) => all.indexOf(part) === index)
    .join(', ');
}

/** The designed stand-in for a place without a photo (every Google place): a category glyph on a soft field. */
function PhotoFallback({ place }: { place: PlaceDetail }) {
  const { colors, aspectRatios, radii } = useTheme();
  return (
    <View
      testID="place-photo-fallback"
      accessible={false}
      style={{
        width: '100%',
        aspectRatio: aspectRatios.cover,
        borderRadius: radii.md,
        borderCurve: 'continuous',
        backgroundColor: colors.primarySoft,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Icon name={categoryIcon(place.category.code)} size="xl" color="onPrimarySoft" />
    </View>
  );
}

/**
 * Top of the place detail: the photo with the attribution the provider requires, or the designed
 * fallback; then the name, the category and where the place is.
 */
export function PlaceHero({ place }: { place: PlaceDetail }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const region = placeRegion(place, format.country(place.countryCode));

  return (
    <View style={{ gap: spacing.lg }}>
      <View style={{ gap: spacing.xs }}>
        {place.photo ? (
          <ProfileCover
            testID="place-photo"
            photo={place.photo}
            ratio="cover"
            accessibilityLabel={t('places.detail.photoLabel', { name: place.name })}
          />
        ) : (
          <PhotoFallback place={place} />
        )}
        {place.photo?.attribution ? (
          <Text testID="place-photo-attribution" variant="caption" color="textSecondary">
            {place.photo.attribution}
          </Text>
        ) : null}
      </View>

      <View style={{ gap: spacing.sm }}>
        <Text testID="place-name" variant="title1" accessibilityRole="header">
          {place.name}
        </Text>
        <Tag
          testID="place-category"
          tone="primary"
          icon={categoryIcon(place.category.code)}
          label={place.category.name}
        />
        <View style={{ gap: spacing.xxs }}>
          {place.address ? (
            <Text testID="place-address" variant="body">
              {place.address}
            </Text>
          ) : null}
          <Text testID="place-region" variant="body" color="textSecondary">
            {region}
          </Text>
        </View>
      </View>
    </View>
  );
}
