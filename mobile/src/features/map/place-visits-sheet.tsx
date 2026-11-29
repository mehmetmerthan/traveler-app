import { useQuery } from '@apollo/client/react';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { CheckInCard } from '@/features/checkin/check-in-card';
import { JournalEmpty, JournalFooter } from '@/features/checkin/journal-parts';
import { PlaceCardDocument } from '@/features/places/places-operations';
import { placeWhere } from '@/features/places/place-row';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { BottomSheet, Button, Icon, Tag, Text, categoryIcon, useTheme } from '@/ui';

import { usePlaceVisits, type VisitedPlace } from './use-visit-map';

function Fact({ label, value, testID }: { label: string; value: string; testID: string }) {
  const { spacing } = useTheme();
  return (
    <View style={{ flex: 1, gap: spacing.xxs }}>
      <Text variant="caption" color="textSecondary">
        {label}
      </Text>
      <Text testID={testID} variant="bodyStrong">
        {value}
      </Text>
    </View>
  );
}

/**
 * The marker sheet (MAP-3, MAP-4): the place (name, category, where it is, how often and when it
 * was visited, a link to the place screen) and every visit of this user there, newest first, a page
 * at a time. The visit numbers come from the map entry (already on the device); the category name
 * and the address come from `place(id)`; the visits come from `userCheckIns(userId, placeId)`.
 * Navigation closes the sheet first: a sheet is a modal and would stay on top of the next screen.
 */
export function PlaceVisitsSheet({
  userId,
  place,
  onClose,
}: {
  userId: string;
  /** The place to show; `null` closes the sheet. */
  place: VisitedPlace | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  // The sheet animates out after `place` is gone: keep showing the last place meanwhile.
  const [shown, setShown] = useState(place);
  if (place && place !== shown) setShown(place);
  const current = place ?? shown;
  const placeId = current?.placeId;

  const detail = useQuery(PlaceCardDocument, {
    variables: { id: placeId ?? '' },
    skip: !placeId,
  });
  const visits = usePlaceVisits(userId, placeId);

  const go = (href: ReturnType<typeof routes.place>) => {
    onClose();
    router.push(href);
  };

  const full = detail.data?.place;
  const where = full ? placeWhere(full) : null;

  return (
    <BottomSheet
      testID="place-sheet"
      visible={place !== null}
      onClose={onClose}
      title={current?.name}
    >
      {current ? (
        <View style={{ gap: spacing.lg }}>
          <View style={{ gap: spacing.sm }}>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
              <Icon name={categoryIcon(current.category)} size="sm" color="primary" />
              {full ? (
                <Tag testID="place-sheet-category" label={full.category.name} tone="primary" />
              ) : null}
            </View>
            {where ? (
              <Text testID="place-sheet-where" variant="body" color="textSecondary">
                {where}
              </Text>
            ) : null}
          </View>

          <View style={{ gap: spacing.md }}>
            <Text testID="place-sheet-visits" variant="title3">
              {format.count('map.sheet.visits', current.visitCount)}
            </Text>
            <View style={{ flexDirection: 'row', gap: spacing.lg }}>
              <Fact
                testID="place-sheet-first"
                label={t('places.detail.firstVisit')}
                value={format.date(current.firstVisitAt)}
              />
              <Fact
                testID="place-sheet-last"
                label={t('places.detail.lastVisit')}
                value={format.date(current.lastVisitAt)}
              />
            </View>
          </View>

          <Button
            testID="place-sheet-open"
            label={t('map.sheet.openPlace')}
            icon="map-marker-outline"
            variant="secondary"
            fullWidth
            onPress={() => go(routes.place(current.placeId))}
          />

          <Text variant="title3" accessibilityRole="header">
            {t('map.sheet.visitsTitle')}
          </Text>
          <View style={{ gap: spacing.md }}>
            {visits.items.map((checkIn) => (
              <CheckInCard
                key={checkIn.id}
                testID={`place-sheet-check-in-${checkIn.id}`}
                checkIn={checkIn}
                showPlace={false}
                onPress={() => go(routes.checkIn(checkIn.id))}
                onPressPlace={() => go(routes.place(current.placeId))}
                onOpenPhoto={(index) => go(routes.checkInPhotos(checkIn.id, index))}
              />
            ))}
            {visits.items.length === 0 ? (
              <JournalEmpty
                testID="place-sheet-journal"
                journal={visits}
                onRetry={() => void visits.refetch().catch(() => undefined)}
              />
            ) : null}
            <JournalFooter testID="place-sheet-journal" journal={visits} />
          </View>
        </View>
      ) : null}
    </BottomSheet>
  );
}
