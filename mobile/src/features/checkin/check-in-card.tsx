import { router } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import type { CheckInFieldsFragment } from '@/graphql/graphql';
import { ProfileAvatar } from '@/features/profile/profile-images';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Card, Icon, Skeleton, SkeletonGroup, Text, Touchable, useTheme } from '@/ui';

import { PhotoCarousel } from './photo-carousel';

/** A check-in as the cards read it (the `CheckInFields` fragment). */
export type CheckInCardData = CheckInFieldsFragment;

export type CheckInCardProps = {
  checkIn: CheckInCardData;
  /**
   * `list` (journal, place list, feed): the caption is clamped, thumbnails load and the header
   * and caption open the check-in. `detail`: the full caption and the display photos.
   */
  variant?: 'list' | 'detail';
  /** The place line. Off where the place is the screen itself. */
  showPlace?: boolean;
  /** Opens the check-in. Defaults to the detail route. Only used by the `list` variant. */
  onPress?: () => void;
  /**
   * Makes the author header a link to the author's profile. In the `list` variant it replaces
   * "open the check-in" on the header (the feed: the caption and the comments entry open it);
   * without it the `detail` header is plain.
   */
  onPressAuthor?: () => void;
  /** Opens the place. Defaults to the place route. */
  onPressPlace?: () => void;
  /** Opens a photo full screen. Defaults to the viewer route. */
  onOpenPhoto?: (index: number) => void;
  /** Slot under the card body: the likes and comments row (`CheckInCardFooter`). Nothing is drawn by default. */
  footer?: ReactNode;
  testID?: string;
};

/** The author's full name as the cards show it. */
export function authorName(author: { firstName: string; lastName: string }): string {
  return `${author.firstName} ${author.lastName}`.trim();
}

/** The one line that says where a place is: district and province, whichever the server knows. */
function placeCity(place: CheckInCardData['place']): string {
  return [place.locality, place.adminArea].filter(Boolean).join(', ');
}

/**
 * A check-in as a card (CHK-14 to CHK-17, FEED-2, FEED-5, FEED-6): author, time and an "edited"
 * marker, the photos as a swipeable carousel, the caption and the place. Variants without a photo,
 * with one photo and with many photos share one layout. The card never decides what the viewer
 * may do: edit and delete live on the detail screen and follow the server's flags.
 */
export function CheckInCard({
  checkIn,
  variant = 'list',
  showPlace = true,
  onPress,
  onPressAuthor,
  onPressPlace,
  onOpenPhoto,
  footer,
  testID,
}: CheckInCardProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const id = testID ?? `check-in-${checkIn.id}`;
  const name = authorName(checkIn.author);
  const relative = format.relative(checkIn.createdAt);
  // Device time zone (Intl default): the same clock the viewer reads. Past four weeks the relative
  // text is already a date, so only the exact date and time line is drawn.
  const exact = format.dateTime(checkIn.createdAt);
  const showRelative = relative !== format.date(checkIn.createdAt);
  const when = showRelative ? `${relative}, ${exact}` : exact;
  const username = checkIn.author.username;
  const detail = variant === 'detail';
  const open = onPress ?? (() => router.push(routes.checkIn(checkIn.id)));
  const openPlace = onPressPlace ?? (() => router.push(routes.place(checkIn.place.id)));
  const openPhoto =
    onOpenPhoto ?? ((index: number) => router.push(routes.checkInPhotos(checkIn.id, index)));
  const where = placeCity(checkIn.place);

  const header = (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
      <ProfileAvatar photo={checkIn.author.avatar} name={name} size="md" decorative />
      <View style={{ flex: 1, gap: spacing.xxs }}>
        <Text variant="bodyStrong" numberOfLines={1} testID={`${id}-author`}>
          {name}
        </Text>
        <Text variant="caption" color="textSecondary" numberOfLines={1} testID={`${id}-username`}>
          @{username}
        </Text>
        <View
          style={{ flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: spacing.sm }}
        >
          {showRelative ? (
            <Text variant="caption" color="textSecondary" testID={`${id}-when`}>
              {relative}
            </Text>
          ) : null}
          <Text variant="caption" color="textSecondary" testID={`${id}-datetime`}>
            {exact}
          </Text>
          {checkIn.editedAt ? (
            <View
              testID={`${id}-edited`}
              accessible
              accessibilityLabel={t('checkin.card.editedLabel')}
              style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xxs }}
            >
              <Icon name="pencil-outline" size="xs" color="textSecondary" />
              <Text variant="caption" color="textSecondary">
                {t('checkin.card.edited')}
              </Text>
            </View>
          ) : null}
        </View>
      </View>
    </View>
  );

  return (
    <Card testID={id} padding="md" style={{ gap: spacing.md }}>
      {onPressAuthor ? (
        <Touchable
          testID={`${id}-author-link`}
          accessibilityRole="link"
          accessibilityLabel={t('checkin.card.authorLabel', { name, username, when })}
          onPress={onPressAuthor}
        >
          {header}
        </Touchable>
      ) : detail ? (
        header
      ) : (
        <Touchable
          testID={`${id}-open`}
          accessibilityRole="button"
          accessibilityLabel={t('checkin.card.openLabel', { name, username, when })}
          onPress={open}
        >
          {header}
        </Touchable>
      )}

      {checkIn.photos.length > 0 ? (
        <PhotoCarousel
          testID={`${id}-photos`}
          photos={checkIn.photos}
          size={detail ? 'full' : 'thumbnail'}
          onOpen={openPhoto}
        />
      ) : null}

      {checkIn.caption ? (
        detail ? (
          <Text variant="body" selectable testID={`${id}-caption`}>
            {checkIn.caption}
          </Text>
        ) : (
          <Touchable
            testID={`${id}-caption-open`}
            accessibilityRole="button"
            accessibilityLabel={checkIn.caption}
            accessibilityHint={t('checkin.card.openLabel', { name, username, when })}
            onPress={open}
          >
            <Text variant="body" numberOfLines={3} testID={`${id}-caption`}>
              {checkIn.caption}
            </Text>
          </Touchable>
        )
      ) : null}

      {showPlace ? (
        <Touchable
          testID={`${id}-place`}
          accessibilityRole="link"
          accessibilityLabel={
            where
              ? t('checkin.card.placeLabel', { name: checkIn.place.name, where })
              : t('checkin.card.placeLabelPlain', { name: checkIn.place.name })
          }
          onPress={openPlace}
          style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}
        >
          <Icon name="map-marker-outline" size="sm" color="primary" />
          <View style={{ flex: 1 }}>
            <Text variant="label" color="primary" numberOfLines={1}>
              {checkIn.place.name}
            </Text>
            {where ? (
              <Text variant="caption" color="textSecondary" numberOfLines={1}>
                {where}
              </Text>
            ) : null}
          </View>
        </Touchable>
      ) : null}

      {footer}
    </Card>
  );
}

/** Placeholder cards shaped like `CheckInCard` while a page loads. */
export function CheckInCardsSkeleton({
  label,
  count = 2,
  testID,
}: {
  label: string;
  count?: number;
  testID?: string;
}) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.md }}>
      {Array.from({ length: count }, (_, row) => (
        <Card key={row} padding="md" style={{ gap: spacing.md }}>
          <View style={{ flexDirection: 'row', gap: spacing.md }}>
            <Skeleton shape="circle" width={sizes.avatarMd} height={sizes.avatarMd} />
            <View style={{ flex: 1, gap: spacing.sm }}>
              <Skeleton shape="line" width="40%" />
              <Skeleton shape="line" width="25%" />
            </View>
          </View>
          <Skeleton shape="block" height={sizes.avatarXl} />
          <Skeleton shape="line" width="90%" />
        </Card>
      ))}
    </SkeletonGroup>
  );
}
