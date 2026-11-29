import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import type { CityRowFieldsFragment } from '@/graphql/graphql';
import { useFormat } from '@/lib/format/use-format';
import { Card, Icon, Text, useTheme } from '@/ui';

/** The city fields a row needs (the `CityRowFields` fragment). */
export type CityRowData = CityRowFieldsFragment;

export type CityRowProps = {
  city: CityRowData;
  onPress: () => void;
  testID?: string;
};

/** A city as a pressable card: a city glyph, the name, and the country with the number of places. */
export function CityRow({ city, onPress, testID }: CityRowProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, sizes, radii } = useTheme();
  const where = t('city.row.subtitle', {
    country: format.country(city.countryCode),
    places: format.count('map.counts.places', city.placesCount),
  });
  return (
    <Card
      testID={testID}
      padding="md"
      onPress={onPress}
      accessibilityLabel={t('city.row.label', { name: city.name, where })}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarMd,
            height: sizes.avatarMd,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: colors.infoSoft,
          }}
        >
          <Icon name="city-variant-outline" color="onInfoSoft" />
        </View>
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text variant="title3" numberOfLines={1}>
            {city.name}
          </Text>
          <Text variant="caption" color="textSecondary" numberOfLines={2}>
            {where}
          </Text>
        </View>
        <Icon name="chevron-right" color="textSecondary" />
      </View>
    </Card>
  );
}
