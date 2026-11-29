import { useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { placeWhere, type PlaceCardData } from '@/features/places/place-row';
import { PlaceCardDocument } from '@/features/places/places-operations';
import { DataState } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import {
  Button,
  Card,
  EmptyState,
  Icon,
  Screen,
  Skeleton,
  SkeletonGroup,
  Text,
  TextArea,
  categoryIcon,
  useTheme,
} from '@/ui';

import { CheckInRulesDocument } from './checkin-operations';
import { ComposePhotos } from './compose-photos';
import { useComposeStore, type ComposeSession } from './compose-store';
import { SubmitProblemNotice } from './submit-problem';
import { useComposePhotos } from './use-compose-photos';
import { useSubmitCheckIn } from './use-submit-check-in';

type Rules = { maxPhotos: number; captionMaxLength: number; maxUploadBytes: number };

function PlaceSummary({ place }: { place: PlaceCardData }) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  const where = placeWhere(place);
  return (
    <Card
      testID="compose-place"
      accessibilityLabel={t('checkin.compose.placeLabel', {
        name: place.name,
        category: place.category.name,
      })}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarLg,
            height: sizes.avatarLg,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: colors.primarySoft,
          }}
        >
          <Icon name={categoryIcon(place.category.code)} size="lg" color="onPrimarySoft" />
        </View>
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text variant="title2">{place.name}</Text>
          <Text variant="body" color="textSecondary">
            {place.category.name}
          </Text>
          {where ? (
            <Text variant="caption" color="textSecondary">
              {where}
            </Text>
          ) : null}
        </View>
      </View>
      <Button
        testID="compose-change-place"
        label={t('checkin.compose.changePlace')}
        variant="ghost"
        size="sm"
        icon="swap-horizontal"
        onPress={() => router.back()}
        style={{ marginTop: spacing.sm }}
      />
    </Card>
  );
}

function ComposeSkeleton() {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID="compose-skeleton"
      accessibilityLabel={t('checkin.compose.loading')}
      style={{ gap: spacing.lg, paddingTop: spacing.lg }}
    >
      <Skeleton shape="block" height={sizes.avatarXl} />
      <Skeleton shape="block" height={sizes.avatarXl} />
      <Skeleton shape="block" height={sizes.buttonHeightLg} />
    </SkeletonGroup>
  );
}

function ComposeForm({
  place,
  rules,
  session,
}: {
  place: PlaceCardData;
  rules: Rules;
  session: ComposeSession;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const photos = useComposePhotos(session.clientRequestId, rules);
  const submit = useSubmitCheckIn();

  const uploading = session.photos.some((photo) => photo.status === 'uploading');
  const failed = session.photos.some((photo) => photo.status === 'failed');
  const overLimit = session.caption.trim().length > rules.captionMaxLength;
  const blocked = uploading
    ? t('checkin.compose.blocked.uploading')
    : failed
      ? t('checkin.compose.blocked.failed')
      : overLimit
        ? t('checkin.compose.blocked.overLimit')
        : null;

  const { problem, clearProblem } = submit;
  const clearValidation = () => {
    if (problem?.kind === 'error' && problem.error.code === 'VALIDATION_FAILED') clearProblem();
  };

  return (
    <View style={{ gap: spacing.xl, paddingTop: spacing.lg }}>
      <PlaceSummary place={place} />

      <TextArea
        testID="compose-caption"
        label={t('checkin.compose.caption.label')}
        placeholder={t('checkin.compose.caption.placeholder')}
        helper={t('checkin.compose.caption.helper')}
        value={session.caption}
        limit={rules.captionMaxLength}
        onChangeText={(text) => {
          useComposeStore.getState().setCaption(session.clientRequestId, text);
          clearValidation();
        }}
      />

      <ComposePhotos
        photos={session.photos}
        maxPhotos={rules.maxPhotos}
        actions={{
          ...photos,
          remove: (key) => {
            photos.remove(key);
            clearValidation();
          },
        }}
      />

      {problem ? (
        <SubmitProblemNotice
          problem={problem}
          retrying={submit.submitting}
          onRetry={() => void submit.submit()}
          onChoosePlace={() => router.back()}
        />
      ) : null}

      <View style={{ gap: spacing.sm }}>
        <Button
          testID="compose-submit"
          label={t('checkin.compose.submit')}
          size="lg"
          fullWidth
          loading={submit.submitting}
          disabled={blocked !== null}
          onPress={() => void submit.submit()}
        />
        {blocked ? (
          <Text variant="caption" color="textSecondary" align="center" testID="compose-blocked">
            {blocked}
          </Text>
        ) : null}
      </View>
    </View>
  );
}

/**
 * Step 2: caption, photos and sharing. Every limit comes from `checkInRules`, so the screen
 * waits for the rules instead of assuming a number. The session (request id, caption, photos)
 * lives in the compose store: leaving and coming back to the same place keeps the draft.
 */
export function ComposeScreen() {
  const { t } = useTranslation();
  const { placeId } = useLocalSearchParams<{ placeId?: string }>();
  const session = useComposeStore((state) => state.session);

  useEffect(() => {
    if (placeId) useComposeStore.getState().begin(placeId);
  }, [placeId]);

  const placeQuery = useQuery(PlaceCardDocument, {
    variables: { id: placeId ?? '' },
    skip: !placeId,
    notifyOnNetworkStatusChange: true,
  });
  const rulesQuery = useQuery(CheckInRulesDocument, {
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });

  const place = placeQuery.data?.place;
  const rules = rulesQuery.data?.checkInRules;
  const ready = !!place && !!rules && session !== null && session.placeId === placeId;
  const placeGone = placeQuery.error && normalizeError(placeQuery.error).code === 'PLACE_NOT_FOUND';

  let body;
  if (!placeId || placeGone) {
    body = (
      <View style={{ flex: 1, justifyContent: 'center' }}>
        <EmptyState
          testID="compose-place-gone"
          tone="danger"
          icon="map-marker-off-outline"
          title={t('checkin.compose.placeGone.title')}
          body={t('checkin.compose.placeGone.body')}
          action={{
            label: t('checkin.compose.placeGone.action'),
            onPress: () => router.back(),
            variant: 'secondary',
          }}
        />
      </View>
    );
  } else {
    body = (
      <DataState
        testID="compose-state"
        data={ready ? { place, rules, session } : undefined}
        loading={placeQuery.loading || rulesQuery.loading || !ready}
        error={placeQuery.error ?? rulesQuery.error}
        onRetry={() => {
          void placeQuery.refetch();
          void rulesQuery.refetch();
        }}
        skeleton={<ComposeSkeleton />}
      >
        {(data) => <ComposeForm place={data.place} rules={data.rules} session={data.session} />}
      </DataState>
    );
  }

  return (
    <>
      <Stack.Screen options={{ title: t('checkin.compose.title') }} />
      <Screen testID="screen-compose" edges={['bottom']} keyboardAvoiding>
        {body}
      </Screen>
    </>
  );
}
