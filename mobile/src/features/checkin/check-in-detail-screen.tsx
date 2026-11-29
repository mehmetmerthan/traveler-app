import { useApolloClient, useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useEffect, useRef, useState, type ComponentRef } from 'react';
import { useTranslation } from 'react-i18next';
import { View, type ScrollViewInstance } from 'react-native';

import { useOpenProfile } from '@/features/social/use-open-profile';
import { DataState, useRefresh } from '@/features/system/data-state';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { routes } from '@/lib/routes';
import {
  ActionSheet,
  Button,
  Dialog,
  EmptyState,
  IconButton,
  Notice,
  Screen,
  ThemedRefreshControl,
  useReduceMotion,
  useTheme,
  useToast,
} from '@/ui';

import { CheckInCard, CheckInCardsSkeleton, type CheckInCardData } from './check-in-card';
import { CheckInSocialSlot } from './check-in-social-slot';
import { CheckInDocument } from './checkin-operations';
import { scrollToRow } from './reveal-comment';
import { forgetCheckIn, useDeleteCheckIn } from './use-delete-check-in';

/** Leaves a screen the way the back button would; a deep link with no history goes to the profile. */
export function leaveScreen() {
  if (router.canGoBack()) router.back();
  else router.replace(routes.profile);
}

/** The check-in is gone for the viewer (deleted, or hidden by privacy): the server answered `NOT_FOUND`. */
export function CheckInGone({
  title,
  body,
  action,
  testID,
}: {
  title: string;
  body: string;
  action: string;
  testID?: string;
}) {
  return (
    <View style={{ flex: 1, justifyContent: 'center' }}>
      <EmptyState
        testID={testID}
        tone="neutral"
        icon="map-marker-off-outline"
        title={title}
        body={body}
        action={{ label: action, onPress: leaveScreen, variant: 'secondary' }}
      />
    </View>
  );
}

function DetailSkeleton() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <View style={{ paddingTop: spacing.lg }}>
      <CheckInCardsSkeleton
        testID="check-in-skeleton"
        label={t('checkin.detail.loading')}
        count={1}
      />
    </View>
  );
}

/** Edit and delete, drawn only when the server says the viewer may use them. */
function OwnerActions({
  checkIn,
  onEdit,
  onDelete,
}: {
  checkIn: CheckInCardData;
  onEdit: () => void;
  onDelete: () => void;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  if (!checkIn.viewerCanEdit && !checkIn.viewerCanDelete) return null;
  return (
    <View testID="check-in-owner-actions" style={{ flexDirection: 'row', gap: spacing.md }}>
      {checkIn.viewerCanEdit ? (
        <Button
          testID="check-in-edit"
          label={t('checkin.detail.edit')}
          icon="pencil-outline"
          variant="secondary"
          style={{ flex: 1 }}
          onPress={onEdit}
        />
      ) : null}
      {checkIn.viewerCanDelete ? (
        <Button
          testID="check-in-delete"
          label={t('checkin.detail.delete')}
          icon="trash-can-outline"
          variant="destructive"
          style={{ flex: 1 }}
          onPress={onDelete}
        />
      ) : null}
    </View>
  );
}

/**
 * Check-in detail (CHK-14 to CHK-17, FEED-2): the full card, the place and author links, and the
 * edit and delete actions that appear only when the server grants them (`viewerCanEdit`,
 * `viewerCanDelete`). A check-in that is deleted or hidden (`NOT_FOUND`) is a designed state, not
 * an error. The social slot holds the like control, the likers entry and the comments. Deleting asks first, then removes the check-in from every cached list.
 */
export function CheckInDetailScreen({ checkInId }: { checkInId: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const client = useApolloClient();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const [menuOpen, setMenuOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [deleted, setDeleted] = useState(false);
  const deletedRef = useRef(false);
  const remover = useDeleteCheckIn(checkInId);

  const query = useQuery(CheckInDocument, {
    variables: { id: checkInId },
    skip: deleted,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const checkIn = query.data?.checkIn;
  const gone = !!query.error && normalizeError(query.error).code === 'NOT_FOUND';
  const { refreshing, onRefresh } = useRefresh(query.refetch);

  // A deleted check-in is dropped from the cache once this screen is gone, so a stale link to it
  // (the result screen, a notification) reads "not available" instead of showing old content.
  useEffect(
    () => () => {
      if (deletedRef.current) forgetCheckIn(client.cache, checkInId);
    },
    [client, checkInId],
  );

  const confirmDelete = async () => {
    if (!(await remover.remove())) return;
    deletedRef.current = true;
    setDeleted(true);
    setConfirmOpen(false);
    toast.show({ message: t('checkin.detail.deleted'), tone: 'success' });
    leaveScreen();
  };

  // Reporting is offered for check-ins the viewer cannot edit; the server decides who that is.
  const canReport = !!checkIn && !checkIn.viewerCanEdit;

  const openAuthor = useOpenProfile();
  const { refetch } = query;
  // A comment notification opens this screen with `?commentId=`: scroll that comment into view.
  const { commentId } = useLocalSearchParams<{ commentId?: string }>();
  const scrollRef = useRef<ScrollViewInstance>(null);
  const reduceMotion = useReduceMotion();
  const revealComment = useCallback(
    (row: ComponentRef<typeof View>) =>
      scrollToRow(scrollRef.current, row, spacing.xl, !reduceMotion),
    [reduceMotion, spacing.xl],
  );
  // The conversation found the check-in gone: ask for the check-in again so it shows that state.
  const onCheckInGone = useCallback(() => void refetch().catch(() => undefined), [refetch]);

  return (
    <>
      <Stack.Screen
        options={{
          title: t('checkin.detail.title'),
          headerRight: canReport
            ? () => (
                <IconButton
                  testID="check-in-more"
                  icon="dots-horizontal"
                  label={t('shell.moreActions')}
                  onPress={() => setMenuOpen(true)}
                />
              )
            : undefined,
        }}
      />
      <Screen
        testID="screen-checkInDetail"
        scrollRef={scrollRef}
        edges={['bottom']}
        keyboardAvoiding
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      >
        {gone ? (
          <CheckInGone
            testID="check-in-gone"
            title={t('checkin.detail.gone.title')}
            body={t('checkin.detail.gone.body')}
            action={t('checkin.detail.gone.action')}
          />
        ) : (
          <DataState
            testID="check-in-state"
            data={checkIn}
            loading={query.loading}
            error={query.error}
            onRetry={() => void query.refetch().catch(() => undefined)}
            skeleton={<DetailSkeleton />}
          >
            {(data) => (
              <View style={{ gap: spacing.lg, paddingTop: spacing.lg }}>
                <CheckInCard
                  testID="check-in-card"
                  variant="detail"
                  checkIn={data}
                  onPressAuthor={() => openAuthor(data.author.id)}
                />
                <CheckInSocialSlot
                  checkIn={data}
                  onCheckInGone={onCheckInGone}
                  focusCommentId={commentId}
                  onRevealComment={revealComment}
                />
                <OwnerActions
                  checkIn={data}
                  onEdit={() => router.push(routes.checkInEdit(data.id))}
                  onDelete={() => {
                    remover.clearError();
                    setConfirmOpen(true);
                  }}
                />
              </View>
            )}
          </DataState>
        )}
      </Screen>

      <ActionSheet
        visible={menuOpen}
        onClose={() => setMenuOpen(false)}
        actions={[
          {
            key: 'report',
            label: t('shell.report'),
            icon: 'flag-outline',
            onPress: () => router.push(routes.report('CHECKIN', checkInId)),
          },
        ]}
      />

      <Dialog
        testID="check-in-delete-dialog"
        visible={confirmOpen}
        title={t('checkin.detail.deleteTitle')}
        message={t('checkin.detail.deleteBody')}
        confirmLabel={t('checkin.detail.deleteConfirm')}
        cancelLabel={t('checkin.detail.deleteCancel')}
        destructive
        loading={remover.deleting}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setConfirmOpen(false)}
      >
        {remover.error ? (
          <Notice
            testID="check-in-delete-error"
            tone="danger"
            title={t('checkin.detail.deleteFailed')}
            body={errorMessage(remover.error)}
          />
        ) : null}
      </Dialog>
    </>
  );
}
