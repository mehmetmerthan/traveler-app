import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { PlaceRow } from '@/features/places/place-row';
import type { ExplorePlaceFieldsFragment, ExploreSectionKind } from '@/graphql/graphql';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Button, Icon, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import { sectionIcons, slugOfKind } from './explore-kinds';

export type ExplorePlaceData = ExplorePlaceFieldsFragment;

/** One explore place as a `PlaceRow`; the popular section also says how busy the place has been. */
export function ExplorePlaceRow({
  entry,
  kind,
  testID,
}: {
  entry: ExplorePlaceData;
  kind: ExploreSectionKind;
  testID?: string;
}) {
  const format = useFormat();
  const note =
    kind === 'POPULAR' && entry.recentCheckInCount > 0
      ? format.count('explore.recentCheckIns', entry.recentCheckInCount)
      : null;
  return (
    <PlaceRow
      testID={testID ?? `explore-place-${entry.place.id}`}
      place={entry.place}
      distanceMeters={entry.distanceMeters}
      note={note}
      onPress={() => router.push(routes.place(entry.place.id))}
    />
  );
}

/** The title of a section: a tinted glyph, the name and one line that says how it is ordered. */
export function SectionTitle({
  kind,
  trailing,
}: {
  kind: ExploreSectionKind;
  trailing?: React.ReactNode;
}) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
      <View
        style={{
          width: sizes.avatarSm,
          height: sizes.avatarSm,
          borderRadius: radii.pill,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: colors.primarySoft,
        }}
      >
        <Icon name={sectionIcons[kind]} color="onPrimarySoft" />
      </View>
      <View style={{ flex: 1 }}>
        <Text variant="title3" accessibilityRole="header">
          {t(`explore.sections.${kind}.title`)}
        </Text>
        <Text variant="caption" color="textSecondary">
          {t(`explore.sections.${kind}.hint`)}
        </Text>
      </View>
      {trailing}
    </View>
  );
}

/** A section with its preview places and, when the server has more, "See all". */
export function ExploreSectionBlock({
  kind,
  places,
  hasMore,
}: {
  kind: ExploreSectionKind;
  places: readonly ExplorePlaceData[];
  hasMore: boolean;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const title = t(`explore.sections.${kind}.title`);
  return (
    <View testID={`explore-section-${kind}`} style={{ gap: spacing.md }}>
      <SectionTitle
        kind={kind}
        trailing={
          hasMore ? (
            <Button
              testID={`explore-see-all-${kind}`}
              label={t('explore.seeAll')}
              accessibilityHint={t('explore.seeAllHint', { section: title })}
              variant="ghost"
              size="sm"
              onPress={() => router.push(routes.exploreSection(slugOfKind(kind)))}
            />
          ) : null
        }
      />
      {places.length === 0 ? (
        <Text
          testID={`explore-empty-${kind}`}
          variant="body"
          color="textSecondary"
          style={{ paddingHorizontal: spacing.xs }}
        >
          {t(`explore.sections.${kind}.empty`)}
        </Text>
      ) : (
        places.map((entry) => <ExplorePlaceRow key={entry.place.id} entry={entry} kind={kind} />)
      )}
    </View>
  );
}

/** Placeholder sections shaped like the real ones while Explore loads. */
export function ExploreSkeleton({ testID }: { testID?: string }) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID={testID}
      accessibilityLabel={t('explore.loading')}
      style={{ gap: spacing.xl }}
    >
      {[0, 1].map((section) => (
        <View key={section} style={{ gap: spacing.md }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
            <Skeleton shape="circle" width={sizes.avatarSm} height={sizes.avatarSm} />
            <Skeleton shape="line" width="40%" />
          </View>
          {[0, 1, 2].map((row) => (
            <Skeleton key={row} shape="block" height={sizes.avatarLg} />
          ))}
        </View>
      ))}
    </SkeletonGroup>
  );
}
