import type { ComponentRef, Ref } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { ProfileAvatar } from '@/features/profile/profile-images';
import { useFormat } from '@/lib/format/use-format';
import { IconButton, Skeleton, SkeletonGroup, Text, Touchable, useTheme } from '@/ui';

import type { CommentData } from './use-comments';
import { userName } from './user-row';

export type CommentRowProps = {
  comment: CommentData;
  onOpenAuthor: () => void;
  /** Asks to delete. Only drawn when the server says the viewer may (`viewerCanDelete`). */
  onDelete: () => void;
  /** Opens the report dialog. Drawn for comments by other people only (`author.viewerRelationship`). */
  onReport?: () => void;
  /** The comment a notification pointed at: drawn on a soft tint so it is easy to find. */
  highlighted?: boolean;
  /** The row's view, for scrolling it into view. */
  rowRef?: Ref<ComponentRef<typeof View>>;
  testID?: string;
};

/**
 * One comment (CMT-2): avatar, author (opens the profile) with `@username`, relative time, the text, and a delete
 * control that exists only when the server granted it. The row never works out ownership itself.
 */
export function CommentRow({
  comment,
  onOpenAuthor,
  onDelete,
  onReport,
  highlighted = false,
  rowRef,
  testID,
}: CommentRowProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing, colors, radii } = useTheme();
  const id = testID ?? `comment-${comment.id}`;
  const name = userName(comment.author);
  const username = comment.author.username;
  return (
    <View
      ref={rowRef}
      testID={id}
      style={[
        { flexDirection: 'row', gap: spacing.md, alignItems: 'flex-start' },
        highlighted
          ? {
              backgroundColor: colors.primarySoft,
              borderRadius: radii.md,
              padding: spacing.sm,
              margin: -spacing.sm,
            }
          : null,
      ]}
    >
      <Touchable
        testID={`${id}-author`}
        accessibilityRole="link"
        accessibilityLabel={t('social.comments.authorLabel', { name, username })}
        onPress={onOpenAuthor}
      >
        <ProfileAvatar photo={comment.author.avatar} name={name} size="sm" decorative />
      </Touchable>
      <View style={{ flex: 1, gap: spacing.xxs }}>
        <View
          style={{
            flexDirection: 'row',
            flexWrap: 'wrap',
            alignItems: 'baseline',
            columnGap: spacing.sm,
          }}
        >
          <Touchable
            accessibilityRole="link"
            accessibilityLabel={t('social.comments.authorLabel', { name, username })}
            onPress={onOpenAuthor}
            style={{ flexShrink: 1 }}
          >
            <Text variant="label" numberOfLines={1}>
              {name}
            </Text>
          </Touchable>
          <Text
            variant="caption"
            color="textSecondary"
            numberOfLines={1}
            style={{ flexShrink: 1 }}
            testID={`${id}-username`}
          >
            {`@${username}`}
          </Text>
          <Text variant="caption" color="textSecondary" testID={`${id}-when`}>
            {format.relative(comment.createdAt)}
          </Text>
        </View>
        <Text variant="body" selectable testID={`${id}-body`}>
          {comment.body}
        </Text>
      </View>
      {onReport && comment.author.viewerRelationship !== 'SELF' ? (
        <IconButton
          testID={`${id}-report`}
          icon="flag-outline"
          label={t('safety.report.entryComment', { name })}
          onPress={onReport}
        />
      ) : null}
      {comment.viewerCanDelete ? (
        <IconButton
          testID={`${id}-delete`}
          icon="trash-can-outline"
          label={t('social.comments.deleteLabel', { name })}
          onPress={onDelete}
        />
      ) : null}
    </View>
  );
}

/** A comment on its way to the server: dimmed, marked busy, no controls. */
export function PendingCommentRow({ body, testID }: { body: string; testID?: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <View
      testID={testID}
      accessible
      accessibilityLabel={t('social.comments.sendingLabel', { body })}
      accessibilityState={{ busy: true }}
      style={{ gap: spacing.xxs }}
    >
      <Text variant="label" color="textSecondary">
        {t('social.comments.you')}
      </Text>
      <Text variant="body" color="textSecondary">
        {body}
      </Text>
      <Text variant="caption" color="textSecondary">
        {t('social.comments.sending')}
      </Text>
    </View>
  );
}

/** Placeholder rows shaped like `CommentRow` while the comments load. */
export function CommentRowsSkeleton({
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
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.lg }}>
      {Array.from({ length: count }, (_, row) => (
        <View key={row} style={{ flexDirection: 'row', gap: spacing.md }}>
          <Skeleton shape="circle" width={sizes.avatarSm} height={sizes.avatarSm} />
          <View style={{ flex: 1, gap: spacing.sm }}>
            <Skeleton shape="line" width="35%" />
            <Skeleton shape="line" width="80%" />
          </View>
        </View>
      ))}
    </SkeletonGroup>
  );
}
