import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useFormat } from '@/lib/format/use-format';
import { Card, Icon, Text, useTheme } from '@/ui';

import type { PlaceDetail } from './place-types';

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
 * The viewer's own history with the place (PLC-1): "not visited yet", or how many times with the
 * first and last visit. Everything comes from the viewer-relative fields of the server.
 */
export function PlaceVisitCard({ place }: { place: PlaceDetail }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, sizes, radii } = useTheme();
  const visited = place.viewerVisitCount > 0;
  const title = visited
    ? format.count('places.detail.visits', place.viewerVisitCount)
    : t('places.detail.neverVisited.title');
  const first = place.viewerFirstVisitAt ? format.date(place.viewerFirstVisitAt) : null;
  const last = place.viewerLastVisitAt ? format.date(place.viewerLastVisitAt) : null;

  return (
    <Card testID={visited ? 'place-visited' : 'place-never-visited'} style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarMd,
            height: sizes.avatarMd,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: visited ? colors.successSoft : colors.sunken,
          }}
        >
          <Icon
            name={visited ? 'map-marker-check-outline' : 'map-marker-outline'}
            color={visited ? 'onSuccessSoft' : 'textSecondary'}
          />
        </View>
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text testID="place-visit-title" variant="title3">
            {title}
          </Text>
          {!visited ? (
            <Text variant="body" color="textSecondary">
              {t('places.detail.neverVisited.body')}
            </Text>
          ) : null}
        </View>
      </View>
      {visited && (first || last) ? (
        <View style={{ flexDirection: 'row', gap: spacing.lg }}>
          {first ? (
            <Fact testID="place-first-visit" label={t('places.detail.firstVisit')} value={first} />
          ) : null}
          {last ? (
            <Fact testID="place-last-visit" label={t('places.detail.lastVisit')} value={last} />
          ) : null}
        </View>
      ) : null}
    </Card>
  );
}
