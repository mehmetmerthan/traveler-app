import { useQuery } from '@apollo/client/react';
import { router, Stack } from 'expo-router';
import { useMemo, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { PlaceRow, PlaceRowsSkeleton } from '@/features/places/place-row';
import { NearbyPlacesDocument } from '@/features/places/places-operations';
import { searchDebounceMs } from '@/features/places/search-settings';
import { DataState } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { useLocationService } from '@/lib/location';
import { openAppSettings, usePermission } from '@/lib/permissions';
import { routes } from '@/lib/routes';
import { useDebouncedValue } from '@/lib/use-debounced-value';
import {
  EmptyState,
  PermissionPrompt,
  Screen,
  SearchField,
  Text,
  ThemedRefreshControl,
  useTheme,
} from '@/ui';

import { LocationNotice } from './location-notice';
import { useDevicePosition } from './use-device-position';

function Centered({ children }: { children: ReactNode }) {
  return <View style={{ flex: 1, justifyContent: 'center' }}>{children}</View>;
}

/** Places around the device, nearest first, with a name search (CHK-1 to CHK-4). */
function NearbyPlaces() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const device = useDevicePosition(true);
  const [text, setText] = useState('');
  const [refreshing, setRefreshing] = useState(false);
  const search = useDebouncedValue(text.trim(), searchDebounceMs);

  const position = device.state.status === 'ready' ? device.state.position : null;
  const variables = useMemo(
    () =>
      position
        ? {
            position: { latitude: position.latitude, longitude: position.longitude },
            ...(search ? { query: search } : {}),
          }
        : undefined,
    [position, search],
  );
  const query = useQuery(NearbyPlacesDocument, {
    variables: variables ?? { position: { latitude: 0, longitude: 0 } },
    skip: !variables,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });

  if (device.state.status === 'failed') {
    return (
      <View style={{ paddingTop: spacing.lg }}>
        <LocationNotice
          testID="nearby-location-problem"
          reason={device.state.failure}
          onRetry={() => void device.refresh(false)}
        />
      </View>
    );
  }
  if (device.state.status === 'loading') {
    return (
      <View style={{ paddingTop: spacing.lg }}>
        <PlaceRowsSkeleton testID="nearby-locating" label={t('checkin.nearby.locating')} />
      </View>
    );
  }

  const error = query.error ? normalizeError(query.error) : null;
  // The server needs a few letters before it searches; until then, ask the user to keep typing.
  const tooShort = !!search && error?.code === 'VALIDATION_FAILED';
  const onRefresh = () => {
    setRefreshing(true);
    device
      .refresh(true)
      .then(() => query.refetch())
      .catch(() => undefined)
      .finally(() => setRefreshing(false));
  };

  const places = query.data?.nearbyPlaces;
  return (
    <FlatList
      testID="nearby-list"
      data={tooShort ? [] : (places ?? [])}
      keyExtractor={(item) => item.place.id}
      keyboardShouldPersistTaps="handled"
      keyboardDismissMode="on-drag"
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      contentContainerStyle={{ gap: spacing.md, paddingTop: spacing.md, paddingBottom: spacing.xl }}
      ListHeaderComponent={
        <View style={{ gap: spacing.lg, paddingBottom: spacing.xs }}>
          <SearchField
            testID="nearby-search"
            value={text}
            onChangeText={setText}
            placeholder={t('checkin.nearby.searchPlaceholder')}
          />
          {places && places.length > 0 && !tooShort ? (
            <Text variant="title3" accessibilityRole="header">
              {t('checkin.nearby.listTitle')}
            </Text>
          ) : null}
        </View>
      }
      renderItem={({ item }) => (
        <PlaceRow
          testID={`place-${item.place.id}`}
          place={item.place}
          distanceMeters={item.distanceMeters}
          onPress={() => router.push(routes.compose(item.place.id))}
        />
      )}
      ListEmptyComponent={
        tooShort ? (
          <EmptyState
            testID="nearby-keep-typing"
            tone="neutral"
            icon="keyboard-outline"
            title={t('checkin.nearby.keepTyping.title')}
            body={t('checkin.nearby.keepTyping.body')}
          />
        ) : (
          <DataState
            testID="nearby-state"
            data={places}
            loading={query.loading}
            error={query.error}
            onRetry={() => void query.refetch()}
            skeleton={
              <PlaceRowsSkeleton
                testID="nearby-skeleton"
                label={t('checkin.nearby.loadingPlaces')}
              />
            }
          >
            {() =>
              search ? (
                <EmptyState
                  testID="nearby-no-match"
                  tone="neutral"
                  icon="map-search-outline"
                  title={t('checkin.nearby.noMatch.title', { query: search })}
                  body={t('checkin.nearby.noMatch.body')}
                  action={{
                    label: t('checkin.nearby.noMatch.action'),
                    onPress: () => setText(''),
                    variant: 'secondary',
                  }}
                />
              ) : (
                <EmptyState
                  testID="nearby-empty"
                  icon="map-marker-off-outline"
                  title={t('checkin.nearby.empty.title')}
                  body={t('checkin.nearby.empty.body')}
                  action={{
                    label: t('checkin.nearby.empty.action'),
                    onPress: onRefresh,
                    variant: 'secondary',
                  }}
                />
              )
            }
          </DataState>
        )
      }
    />
  );
}

/**
 * Step 1 of the check-in flow. Foreground location is asked for only here, with a rationale
 * first (PERM-2), and never in the background (MAP-8).
 */
export function NearbyScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const location = useLocationService();
  const permission = usePermission(location.permission);

  let body: ReactNode;
  if (permission.state === null) {
    body = (
      <View style={{ paddingTop: spacing.lg }}>
        <PlaceRowsSkeleton testID="nearby-permission-check" label={t('checkin.nearby.locating')} />
      </View>
    );
  } else if (permission.state !== 'granted') {
    body = (
      <Centered>
        <PermissionPrompt
          testID="nearby-permission"
          kind="location"
          state={permission.state}
          busy={permission.requesting}
          onAllow={() => void permission.request()}
          onOpenSettings={() => void openAppSettings()}
        />
      </Centered>
    );
  } else {
    body = <NearbyPlaces />;
  }

  return (
    <>
      <Stack.Screen options={{ title: t('checkin.nearby.title') }} />
      <Screen testID="screen-nearby" scroll={false} edges={['bottom']}>
        {body}
      </Screen>
    </>
  );
}
