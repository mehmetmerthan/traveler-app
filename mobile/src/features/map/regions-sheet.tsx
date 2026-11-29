import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import {
  BottomSheet,
  Button,
  Divider,
  EmptyState,
  ListItem,
  SegmentedControl,
  categoryIcon,
  useTheme,
} from '@/ui';

import { listPageSize } from './maps-settings';
import type { VisitedPlace, VisitedRegions } from './use-visit-map';

export type RegionsTab = 'places' | 'cities' | 'countries';

/**
 * The lists behind the map's counts (MAP-2): visited places, cities and countries, each most
 * recently visited first as the server orders them. The place list is also the way to reach a
 * place without the map (screen readers cannot browse native map markers). A long list grows by
 * `listPageSize` rows at a time, so a few thousand places never render at once.
 */
export function RegionsSheet({
  visible,
  tab,
  onTabChange,
  places,
  regions,
  onClose,
  onSelectPlace,
  onSelectCity,
}: {
  visible: boolean;
  tab: RegionsTab;
  onTabChange: (tab: RegionsTab) => void;
  places: readonly VisitedPlace[];
  regions: VisitedRegions | undefined;
  onClose: () => void;
  onSelectPlace: (place: VisitedPlace) => void;
  /** Opens the city page; `cityKey` is the city code of the API. */
  onSelectCity: (cityKey: string) => void;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const [shownByTab, setShownByTab] = useState<Record<RegionsTab, number>>({
    places: listPageSize,
    cities: listPageSize,
    countries: listPageSize,
  });
  const shown = shownByTab[tab];
  const showMore = () => setShownByTab((current) => ({ ...current, [tab]: shown + listPageSize }));

  const cities = regions?.cities ?? [];
  const countries = regions?.countries ?? [];
  const total =
    tab === 'places' ? places.length : tab === 'cities' ? cities.length : countries.length;

  const rows =
    tab === 'places'
      ? places.slice(0, shown).map((place) => (
          <ListItem
            key={place.placeId}
            testID={`regions-place-${place.placeId}`}
            icon={categoryIcon(place.category)}
            title={place.name}
            subtitle={t('map.regions.placeSubtitle', {
              visits: format.count('map.sheet.visits', place.visitCount),
              date: format.date(place.lastVisitAt),
            })}
            onPress={() => onSelectPlace(place)}
          />
        ))
      : tab === 'cities'
        ? cities.slice(0, shown).map((city) => (
            <ListItem
              key={city.key}
              testID={`regions-city-${city.key}`}
              icon="city-variant-outline"
              title={city.name}
              subtitle={t('map.regions.citySubtitle', {
                places: format.count('map.counts.places', city.placesCount),
                country: format.country(city.countryCode),
              })}
              onPress={() => onSelectCity(city.key)}
            />
          ))
        : countries
            .slice(0, shown)
            .map((country) => (
              <ListItem
                key={country.countryCode}
                testID={`regions-country-${country.countryCode}`}
                icon="earth"
                title={country.name}
                subtitle={format.count('map.counts.places', country.placesCount)}
              />
            ));

  return (
    <BottomSheet
      testID="regions-sheet"
      visible={visible}
      onClose={onClose}
      title={t('map.regions.title')}
    >
      <SegmentedControl
        testID="regions-tabs"
        accessibilityLabel={t('map.regions.title')}
        value={tab}
        onChange={onTabChange}
        options={[
          { value: 'places', label: t('map.regions.places') },
          { value: 'cities', label: t('map.regions.cities') },
          { value: 'countries', label: t('map.regions.countries') },
        ]}
      />
      {total === 0 ? (
        <EmptyState
          testID="regions-empty"
          tone="neutral"
          icon="map-marker-off-outline"
          title={t('map.regions.emptyTitle')}
          body={t('map.regions.emptyBody')}
        />
      ) : (
        <View testID={`regions-list-${tab}`} style={{ gap: spacing.xs }}>
          {rows.map((row, index) => (
            <View key={row.key}>
              {index > 0 ? <Divider inset="xxxl" /> : null}
              {row}
            </View>
          ))}
          {total > shown ? (
            <Button
              testID="regions-more"
              label={t('map.regions.more')}
              variant="secondary"
              onPress={showMore}
            />
          ) : null}
        </View>
      )}
    </BottomSheet>
  );
}
