import { router } from 'expo-router';
import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { ProfileAvatar, ProfileCover } from '@/features/profile/profile-images';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Card, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import type { PlaceCheckInData } from './place-types';

export type PlaceCheckInItemProps = {
  checkIn: PlaceCheckInData;
  onPress?: () => void;
  testID?: string;
};

/**
 * One check-in in a place's list: author, time, a two-line caption excerpt and the first photo as a
 * thumbnail. A compact stand-in for the full `CheckInCard` (P3-06), which can replace this component
 * behind the same props: it opens the check-in detail and reads only the `PlaceCheckInFields` data.
 */
export function PlaceCheckInItem({ checkIn, onPress, testID }: PlaceCheckInItemProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing, sizes } = useTheme();
  const name = `${checkIn.author.firstName} ${checkIn.author.lastName}`.trim();
  const when = format.relative(checkIn.createdAt);
  const thumbnail = checkIn.photos[0];
  const label = [
    t('places.detail.checkIns.itemLabel', { name, when }),
    checkIn.caption,
    checkIn.photos.length > 0
      ? format.count('places.detail.checkIns.photos', checkIn.photos.length)
      : null,
  ]
    .filter(Boolean)
    .join('. ');

  return (
    <Card
      testID={testID ?? `place-check-in-${checkIn.id}`}
      padding="md"
      accessibilityLabel={label}
      onPress={onPress ?? (() => router.push(routes.checkIn(checkIn.id)))}
    >
      <View style={{ flexDirection: 'row', gap: spacing.md }}>
        <ProfileAvatar photo={checkIn.author.avatar} name={name} size="md" decorative />
        <View style={{ flex: 1, gap: spacing.xs }}>
          <View style={{ gap: spacing.xxs }}>
            <Text variant="bodyStrong" numberOfLines={1}>
              {name}
            </Text>
            <Text variant="caption" color="textSecondary">
              {when}
            </Text>
          </View>
          {checkIn.caption ? (
            <Text variant="body" numberOfLines={2}>
              {checkIn.caption}
            </Text>
          ) : null}
        </View>
        {thumbnail ? (
          <ProfileCover
            testID={`place-check-in-${checkIn.id}-photo`}
            photo={{ url: thumbnail.thumbnailUrl }}
            ratio="square"
            decorative
            style={{ width: sizes.avatarLg, alignSelf: 'flex-start' }}
          />
        ) : null}
      </View>
    </Card>
  );
}

/** Placeholder items shaped like `PlaceCheckInItem` while a page loads. */
export function PlaceCheckInsSkeleton({ label, testID }: { label: string; testID?: string }) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.md }}>
      {[0, 1].map((row) => (
        <Card key={row} padding="md">
          <View style={{ flexDirection: 'row', gap: spacing.md }}>
            <Skeleton shape="circle" width={sizes.avatarMd} height={sizes.avatarMd} />
            <View style={{ flex: 1, gap: spacing.sm }}>
              <Skeleton shape="line" width="40%" />
              <Skeleton shape="line" width="90%" />
            </View>
          </View>
        </Card>
      ))}
    </SkeletonGroup>
  );
}
