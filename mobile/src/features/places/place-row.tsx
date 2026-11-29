import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { PlaceCardFieldsFragment } from '@/graphql/graphql';
import { useFormat } from '@/lib/format/use-format';
import { Card, Icon, Skeleton, SkeletonGroup, Text, categoryIcon, useTheme } from '@/ui';

/** The place fields a row needs (the `PlaceCardFields` fragment). */
export type PlaceCardData = PlaceCardFieldsFragment;

/** One line that says where a place is: its address, or its district and province. */
export function placeWhere(place: Pick<PlaceCardData, 'address' | 'locality' | 'adminArea'>) {
  if (place.address) return place.address;
  const parts = [place.locality, place.adminArea].filter((part): part is string => !!part);
  return parts.length > 0 ? parts.join(', ') : null;
}

export type PlaceRowProps = {
  place: PlaceCardData;
  /** Meters from the searched position, from the server. */
  distanceMeters?: number | null;
  /** One more line of context, already localized (for example how busy the place has been). */
  note?: string | null;
  onPress: () => void;
  testID?: string;
};

/** A place as a pressable card: category icon, name, category label, address or city, distance. */
export function PlaceRow({ place, distanceMeters, note, onPress, testID }: PlaceRowProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, sizes, radii } = useTheme();
  const where = placeWhere(place);
  const distance = typeof distanceMeters === 'number' ? format.distance(distanceMeters) : null;
  const label = distance
    ? where
      ? t('checkin.nearby.rowLabel', {
          name: place.name,
          category: place.category.name,
          where,
          distance,
        })
      : t('checkin.nearby.rowLabelNoWhere', {
          name: place.name,
          category: place.category.name,
          distance,
        })
    : [place.name, place.category.name, where, note].filter(Boolean).join(', ');

  return (
    <Card testID={testID} padding="md" onPress={onPress} accessibilityLabel={label}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarMd,
            height: sizes.avatarMd,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: colors.primarySoft,
          }}
        >
          <Icon name={categoryIcon(place.category.code)} color="onPrimarySoft" />
        </View>
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text variant="title3">{place.name}</Text>
          <Text variant="caption" color="textSecondary">
            {place.category.name}
          </Text>
          {where ? (
            <Text variant="caption" color="textSecondary" numberOfLines={2}>
              {where}
            </Text>
          ) : null}
          {note ? (
            <Text variant="caption" color="primary">
              {note}
            </Text>
          ) : null}
        </View>
        {distance ? <Text variant="numeralSmall">{distance}</Text> : null}
      </View>
    </Card>
  );
}

/** Placeholder rows shaped like `PlaceRow` while places load. */
export function PlaceRowsSkeleton({ label, testID }: { label: string; testID?: string }) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.md }}>
      {[0, 1, 2, 3].map((row) => (
        <Card key={row} padding="md">
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
            <Skeleton shape="circle" width={sizes.avatarMd} height={sizes.avatarMd} />
            <View style={{ flex: 1, gap: spacing.sm }}>
              <Skeleton shape="line" width="60%" />
              <Skeleton shape="line" width="40%" />
            </View>
          </View>
        </Card>
      ))}
    </SkeletonGroup>
  );
}
