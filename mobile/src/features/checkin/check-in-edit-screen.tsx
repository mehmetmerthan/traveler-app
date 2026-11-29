import { useMutation, useQuery } from '@apollo/client/react';
import { Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { DataState } from '@/features/system/data-state';
import { useLeaveGuard } from '@/features/system/use-leave-guard';
import { normalizeError, useErrorMessage } from '@/lib/api';
import {
  Button,
  Dialog,
  Notice,
  Screen,
  Skeleton,
  SkeletonGroup,
  Text,
  TextArea,
  useTheme,
  useToast,
  type NoticeAction,
} from '@/ui';

import { CheckInGone, leaveScreen } from './check-in-detail-screen';
import { CheckInRulesDocument, CheckInDocument, UpdateCheckInDocument } from './checkin-operations';
import { ComposePhotos } from './compose-photos';
import type { CheckInCardData } from './check-in-card';
import { mediaIdsOf, useEditPhotos } from './use-edit-photos';

type Rules = { maxPhotos: number; captionMaxLength: number; maxUploadBytes: number };

function EditSkeleton() {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID="check-in-edit-skeleton"
      accessibilityLabel={t('checkin.edit.loading')}
      style={{ gap: spacing.lg, paddingTop: spacing.lg }}
    >
      <Skeleton shape="block" height={sizes.avatarXl} />
      <Skeleton shape="block" height={sizes.avatarXl} />
      <Skeleton shape="block" height={sizes.buttonHeightLg} />
    </SkeletonGroup>
  );
}

/** What stopped a save, as a notice above the button; the form and everything typed stay. */
function SaveProblem({
  error,
  retrying,
  onRetry,
}: {
  error: unknown;
  retrying: boolean;
  onRetry: () => void;
}) {
  const { t } = useTranslation();
  const message = useErrorMessage();
  const failure = normalizeError(error);
  const retry: NoticeAction = {
    label: t('checkin.edit.problem.retry'),
    onPress: onRetry,
    variant: 'primary',
    loading: retrying,
  };

  if (failure.code === 'VALIDATION_FAILED') {
    return (
      <Notice
        testID="check-in-edit-problem"
        tone="danger"
        title={t('checkin.edit.problem.validationTitle')}
        body={t('checkin.edit.problem.validationBody')}
      />
    );
  }
  if (failure.code === 'FORBIDDEN') {
    return (
      <Notice
        testID="check-in-edit-problem"
        tone="danger"
        title={t('checkin.edit.problem.forbiddenTitle')}
        body={t('checkin.edit.problem.forbiddenBody')}
      />
    );
  }
  if (failure.code === 'NETWORK_ERROR') {
    return (
      <Notice
        testID="check-in-edit-problem"
        tone="info"
        icon="wifi-off"
        title={t('checkin.edit.problem.networkTitle')}
        body={t('checkin.edit.problem.networkBody')}
        actions={[retry]}
      />
    );
  }
  return (
    <Notice
      testID="check-in-edit-problem"
      tone="danger"
      title={t('checkin.edit.problem.genericTitle')}
      body={message(error)}
      actions={failure.retryable ? [retry] : []}
    />
  );
}

function EditForm({
  checkIn,
  rules,
  onGone,
}: {
  checkIn: CheckInCardData;
  rules: Rules;
  onGone: () => void;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const toast = useToast();
  const [caption, setCaption] = useState(checkIn.caption ?? '');
  const { photos, picker } = useEditPhotos(checkIn.photos, rules);
  const [update, { loading: saving }] = useMutation(UpdateCheckInDocument);
  const [problem, setProblem] = useState<unknown>(null);

  const originalIds = checkIn.photos.map((photo) => photo.id);
  const ids = mediaIdsOf(photos);
  const captionChanged = caption.trim() !== (checkIn.caption ?? '').trim();
  const photosChanged =
    ids.length !== originalIds.length || ids.some((id, i) => id !== originalIds[i]);
  const dirty = captionChanged || photosChanged;
  const leaveGuard = useLeaveGuard(dirty && !saving);

  const uploading = photos.some((photo) => photo.status === 'uploading');
  const failed = photos.some((photo) => photo.status === 'failed');
  const overLimit = caption.trim().length > rules.captionMaxLength;
  const blocked = uploading
    ? t('checkin.compose.blocked.uploading')
    : failed
      ? t('checkin.compose.blocked.failed')
      : overLimit
        ? t('checkin.compose.blocked.overLimit')
        : !dirty
          ? t('checkin.edit.noChanges')
          : null;

  const clearValidation = () => {
    if (problem && normalizeError(problem).code === 'VALIDATION_FAILED') setProblem(null);
  };

  const save = async () => {
    if (blocked !== null || saving) return;
    setProblem(null);
    try {
      // Only what changed is sent; when the photos changed, the complete new ordered list is.
      await update({
        variables: {
          input: {
            checkInId: checkIn.id,
            ...(captionChanged ? { caption: caption.trim() } : {}),
            ...(photosChanged ? { mediaIds: ids } : {}),
          },
        },
      });
      leaveGuard.allowLeave();
      toast.show({ message: t('checkin.edit.saved'), tone: 'success' });
      leaveScreen();
    } catch (error) {
      if (normalizeError(error).code === 'NOT_FOUND') onGone();
      else setProblem(error ?? new Error('updateCheckIn failed'));
    }
  };

  return (
    <View style={{ gap: spacing.xl, paddingTop: spacing.lg }}>
      <TextArea
        testID="check-in-edit-caption"
        label={t('checkin.compose.caption.label')}
        placeholder={t('checkin.compose.caption.placeholder')}
        helper={t('checkin.compose.caption.helper')}
        value={caption}
        limit={rules.captionMaxLength}
        onChangeText={(text) => {
          setCaption(text);
          clearValidation();
        }}
      />

      <ComposePhotos
        photos={photos}
        maxPhotos={rules.maxPhotos}
        actions={{
          ...picker,
          remove: (key) => {
            picker.remove(key);
            clearValidation();
          },
        }}
      />

      {problem ? (
        <SaveProblem error={problem} retrying={saving} onRetry={() => void save()} />
      ) : null}

      <View style={{ gap: spacing.sm }}>
        <Button
          testID="check-in-edit-save"
          label={t('checkin.edit.save')}
          size="lg"
          fullWidth
          loading={saving}
          disabled={blocked !== null}
          onPress={() => void save()}
        />
        {blocked ? (
          <Text
            variant="caption"
            color="textSecondary"
            align="center"
            testID="check-in-edit-blocked"
          >
            {blocked}
          </Text>
        ) : null}
      </View>

      <Dialog
        testID="check-in-edit-discard"
        visible={leaveGuard.confirmOpen}
        title={t('checkin.edit.discardTitle')}
        message={t('checkin.edit.discardBody')}
        confirmLabel={t('checkin.edit.discard')}
        cancelLabel={t('checkin.edit.keepEditing')}
        destructive
        onConfirm={leaveGuard.discard}
        onCancel={leaveGuard.stay}
      />
    </View>
  );
}

/**
 * Edit check-in (CHK-14): the caption with its counter and the photos (keep, remove, add, replace;
 * the order is kept). Limits come from `checkInRules`. Only the owner may edit, and the server says
 * who that is (`viewerCanEdit`). The answer of `updateCheckIn` updates the cached check-in, so the
 * detail, the journal and the place list show the new content without another request.
 */
export function CheckInEditScreen() {
  const { t } = useTranslation();
  const { checkInId } = useLocalSearchParams<{ checkInId?: string }>();
  const [gone, setGone] = useState(false);
  const query = useQuery(CheckInDocument, {
    variables: { id: checkInId ?? '' },
    skip: !checkInId,
    notifyOnNetworkStatusChange: true,
  });
  const rulesQuery = useQuery(CheckInRulesDocument, {
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });

  const checkIn = query.data?.checkIn;
  const rules = rulesQuery.data?.checkInRules;
  const missing =
    gone || !checkInId || (!!query.error && normalizeError(query.error).code === 'NOT_FOUND');
  const notOwner = !!checkIn && !checkIn.viewerCanEdit;

  let body;
  if (missing) {
    body = (
      <CheckInGone
        testID="check-in-edit-gone"
        title={t('checkin.edit.gone.title')}
        body={t('checkin.edit.gone.body')}
        action={t('checkin.edit.gone.action')}
      />
    );
  } else if (notOwner) {
    body = (
      <CheckInGone
        testID="check-in-edit-forbidden"
        title={t('checkin.edit.problem.forbiddenTitle')}
        body={t('checkin.edit.problem.forbiddenBody')}
        action={t('checkin.edit.gone.action')}
      />
    );
  } else {
    body = (
      <DataState
        testID="check-in-edit-state"
        data={checkIn && rules ? { checkIn, rules } : undefined}
        loading={query.loading || rulesQuery.loading}
        error={query.error ?? rulesQuery.error}
        onRetry={() => {
          void query.refetch().catch(() => undefined);
          void rulesQuery.refetch().catch(() => undefined);
        }}
        skeleton={<EditSkeleton />}
      >
        {(data) => (
          <EditForm
            key={data.checkIn.id}
            checkIn={data.checkIn}
            rules={data.rules}
            onGone={() => setGone(true)}
          />
        )}
      </DataState>
    );
  }

  return (
    <>
      <Stack.Screen options={{ title: t('checkin.edit.title') }} />
      <Screen testID="screen-checkInEdit" edges={['bottom']} keyboardAvoiding>
        {body}
      </Screen>
    </>
  );
}
