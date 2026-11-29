import { router } from 'expo-router';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { ApiErrorState } from '@/features/system/api-error-state';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Card, Dialog, Notice, Text, useTheme, useToast } from '@/ui';

import { CommentComposer } from './comment-composer';
import { CommentRow, CommentRowsSkeleton } from './comment-row';
import { LoadMoreFooter } from './load-more-footer';
import { useComments, useDeleteComment, type CommentData } from './use-comments';
import { useOpenProfile } from './use-open-profile';

export type CommentsSectionProps = {
  checkInId: string;
  /** The server's counter (`CheckIn.commentCount`). It can exceed the list, which is never counted. */
  commentCount: number;
  /** The comments or the check-in came back `NOT_FOUND`: the screen should check the check-in. */
  onCheckInGone: () => void;
};

/**
 * The conversation under a check-in (CMT-1 to CMT-5): comments oldest first with "Show more",
 * deletion behind a confirmation for the comments the server allows the viewer to delete, and the
 * composer at the end. States: skeleton, error with retry (offline included), empty invitation.
 */
export function CommentsSection({ checkInId, commentCount, onCheckInGone }: CommentsSectionProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const openProfile = useOpenProfile();
  const comments = useComments(checkInId);
  const remover = useDeleteComment();
  const [toDelete, setToDelete] = useState<CommentData | null>(null);

  const gone = !!comments.error && normalizeError(comments.error).code === 'NOT_FOUND';
  useEffect(() => {
    if (gone) onCheckInGone();
  }, [gone, onCheckInGone]);

  const confirmDelete = async () => {
    if (!toDelete) return;
    if (await remover.remove(toDelete.id)) {
      setToDelete(null);
      toast.show({ message: t('social.comments.deleted'), tone: 'success' });
    }
  };

  const body = (() => {
    if (gone) return null;
    if (comments.error) {
      return (
        <ApiErrorState
          testID="comments-error"
          error={comments.error}
          retrying={comments.loading}
          onRetry={() => void comments.refetch().catch(() => undefined)}
        />
      );
    }
    if (!comments.loaded) {
      return (
        <CommentRowsSkeleton testID="comments-skeleton" label={t('social.comments.loading')} />
      );
    }
    if (comments.items.length === 0) {
      return (
        <View testID="comments-empty" style={{ gap: spacing.xs }}>
          <Text variant="bodyStrong">{t('social.comments.emptyTitle')}</Text>
          <Text variant="body" color="textSecondary">
            {t('social.comments.emptyBody')}
          </Text>
        </View>
      );
    }
    return (
      <View testID="comments-list" style={{ gap: spacing.lg }}>
        {comments.items.map((comment) => (
          <CommentRow
            key={comment.id}
            comment={comment}
            onOpenAuthor={() => openProfile(comment.author.id)}
            onReport={() => router.push(routes.report('COMMENT', comment.id))}
            onDelete={() => {
              remover.clearError();
              setToDelete(comment);
            }}
          />
        ))}
        <LoadMoreFooter
          testID="comments-more"
          hasNextPage={comments.hasNextPage}
          loadingMore={comments.loadingMore}
          moreError={comments.moreError}
          onLoadMore={() => void comments.loadMore()}
          moreLabel={t('social.comments.more')}
          errorTitle={t('social.comments.moreErrorTitle')}
          loading={
            <CommentRowsSkeleton
              testID="comments-more-loading"
              label={t('social.comments.loading')}
              count={1}
            />
          }
        />
      </View>
    );
  })();

  return (
    <Card testID="comments-section" padding="lg" style={{ gap: spacing.lg }}>
      <Text variant="title3" accessibilityRole="header">
        {commentCount > 0
          ? t('social.comments.titleCount', { count: format.number(commentCount) })
          : t('social.comments.title')}
      </Text>
      {body}
      <CommentComposer
        checkInId={checkInId}
        onCheckInGone={onCheckInGone}
        onPosted={(shown) => {
          if (!shown) toast.show({ message: t('social.comments.postedBelow'), tone: 'success' });
        }}
      />

      <Dialog
        testID="comment-delete-dialog"
        visible={toDelete !== null}
        title={t('social.comments.deleteTitle')}
        message={t('social.comments.deleteBody')}
        confirmLabel={t('social.comments.deleteConfirm')}
        cancelLabel={t('social.comments.deleteCancel')}
        destructive
        loading={remover.deleting}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setToDelete(null)}
      >
        {remover.error ? (
          <Notice
            testID="comment-delete-error"
            tone="danger"
            title={t('social.comments.deleteFailed')}
            body={errorMessage(remover.error)}
          />
        ) : null}
      </Dialog>
    </Card>
  );
}
