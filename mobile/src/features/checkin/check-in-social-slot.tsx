import { router } from 'expo-router';
import type { ComponentRef } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { CommentsSection } from '@/features/social/comments-section';
import { LikeButton, type LikeSource } from '@/features/social/like-button';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Card, Icon, Text, Touchable, useTheme } from '@/ui';

export type CheckInSocialSource = LikeSource & { commentCount: number };

/**
 * Where the likes and comments of a check-in appear on its detail screen (FEED-3, FEED-4): the
 * like control, the likes entry that opens the likers list, the comment count, and the
 * conversation below. Counts are the server's counters (`likeCount`, `commentCount`); they can
 * exceed the lists, so they are never derived from them.
 */
export function CheckInSocialSlot({
  checkIn,
  onCheckInGone,
  focusCommentId,
  onRevealComment,
}: {
  checkIn: CheckInSocialSource;
  onCheckInGone: () => void;
  focusCommentId?: string;
  onRevealComment?: (row: ComponentRef<typeof View>) => void;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing, sizes } = useTheme();
  return (
    <View testID="check-in-social" style={{ gap: spacing.lg }}>
      <Card padding="md">
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
          <LikeButton checkIn={checkIn} showCount={false} testID="check-in-like" />
          {checkIn.likeCount > 0 ? (
            <Touchable
              testID="check-in-likers"
              accessibilityRole="link"
              accessibilityLabel={t('social.likers.open', {
                count: format.count('format.units.likes', checkIn.likeCount),
              })}
              onPress={() => router.push(routes.checkInLikers(checkIn.id))}
              style={{ flex: 1, minHeight: sizes.touchTarget, justifyContent: 'center' }}
            >
              <Text variant="label" color="primary">
                {format.count('format.units.likes', checkIn.likeCount)}
              </Text>
            </Touchable>
          ) : (
            <Text
              variant="body"
              color="textSecondary"
              style={{ flex: 1 }}
              testID="check-in-no-likes"
            >
              {t('social.likers.none')}
            </Text>
          )}
          <View
            accessible
            accessibilityLabel={format.count('format.units.comments', checkIn.commentCount)}
            style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}
          >
            <Icon name="comment-outline" color="textSecondary" />
            <Text variant="numeralSmall" color="textSecondary" testID="check-in-comment-count">
              {format.number(checkIn.commentCount)}
            </Text>
          </View>
        </View>
      </Card>
      <CommentsSection
        checkInId={checkIn.id}
        commentCount={checkIn.commentCount}
        onCheckInGone={onCheckInGone}
        focusCommentId={focusCommentId}
        onRevealComment={onRevealComment}
      />
    </View>
  );
}
