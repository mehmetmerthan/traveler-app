import { useQuery } from '@apollo/client/react';
import { router, useLocalSearchParams } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { DataState } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { routes } from '@/lib/routes';
import { IconButton, Screen, Skeleton, useTheme } from '@/ui';

import { CheckInGone, leaveScreen } from './check-in-detail-screen';
import { CheckInDocument } from './checkin-operations';
import { PhotoViewer } from './photo-viewer';

/** Reads the `index` route parameter: a non-negative whole number, otherwise the first photo. */
function startIndex(value: string | undefined): number {
  const parsed = Number.parseInt(value ?? '', 10);
  return Number.isInteger(parsed) && parsed > 0 ? parsed : 0;
}

/**
 * Full-screen photos of a check-in (FEED-6) at `/check-in/[checkInId]/photos?index=`. It reads the
 * check-in from the cache when a list already loaded it, so opening is instant. Without photos (or
 * with a check-in that is gone) it says so instead of showing a black screen.
 */
export function PhotoViewerScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { checkInId, index } = useLocalSearchParams<{ checkInId?: string; index?: string }>();
  const query = useQuery(CheckInDocument, {
    variables: { id: checkInId ?? '' },
    skip: !checkInId,
    notifyOnNetworkStatusChange: true,
  });
  const checkIn = query.data?.checkIn;

  if (checkIn && checkIn.photos.length > 0) {
    return (
      <PhotoViewer
        testID="screen-photoViewer"
        photos={checkIn.photos}
        initialIndex={startIndex(index)}
        onClose={leaveScreen}
        // Reporting is for photos of other people's check-ins; the server says whose (`viewerCanEdit`).
        onReport={
          checkIn.viewerCanEdit
            ? undefined
            : (photoId) => router.push(routes.report('PHOTO', photoId))
        }
      />
    );
  }

  const gone =
    !checkInId ||
    (checkIn !== undefined && checkIn.photos.length === 0) ||
    (!!query.error && normalizeError(query.error).code === 'NOT_FOUND');

  return (
    <Screen testID="screen-photoViewer">
      <View style={{ flexDirection: 'row', justifyContent: 'flex-end', paddingTop: spacing.sm }}>
        <IconButton
          testID="photo-viewer-close"
          icon="close"
          label={t('checkin.viewer.close')}
          onPress={leaveScreen}
        />
      </View>
      {gone ? (
        <CheckInGone
          testID="photo-viewer-gone"
          title={t('checkin.viewer.gone.title')}
          body={t('checkin.viewer.gone.body')}
          action={t('checkin.viewer.gone.action')}
        />
      ) : (
        <DataState
          testID="photo-viewer-state"
          data={undefined}
          loading={query.loading}
          error={query.error}
          onRetry={() => void query.refetch().catch(() => undefined)}
          skeleton={<Skeleton shape="block" testID="photo-viewer-skeleton" />}
        >
          {() => null}
        </DataState>
      )}
    </Screen>
  );
}
