import { useQuery } from '@apollo/client/react';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { LocationNotice } from '@/features/checkin/location-notice';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useOnReconnect } from '@/lib/connectivity';
import { openAppSettings } from '@/lib/permissions';
import { routes } from '@/lib/routes';
import { Screen, ScreenHeader, SearchField, ThemedRefreshControl, useTheme } from '@/ui';

import { ExploreSectionsDocument } from './explore-operations';
import { ExploreSectionBlock, ExploreSkeleton } from './explore-parts';
import { NearbyOptIn } from './nearby-opt-in';
import { useExploreLocation } from './use-explore-position';

/**
 * The Explore tab (EXP-1 to EXP-5): a search field and the sections the server returns, popular
 * places and badge places always, nearby places only with a position. It never asks for
 * location by itself: without access it works and offers a quiet "turn on nearby places".
 */
export function ExploreScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const [text, setText] = useState('');
  const geo = useExploreLocation();
  const waiting = geo.state.status === 'checking' || geo.state.status === 'locating';
  const query = useQuery(ExploreSectionsDocument, {
    variables: geo.state.status === 'ready' ? { position: geo.state.position } : {},
    skip: waiting,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const { refetch } = query;
  const { refreshing, onRefresh } = useRefresh(async () => {
    if (geo.state.status === 'ready') await geo.refresh(true);
    await refetch();
  });
  useOnReconnect(() => {
    if (!query.data) void refetch().catch(() => undefined);
  });

  const submit = (value: string) => {
    const trimmed = value.trim();
    if (trimmed.length > 0) router.push(routes.search(trimmed));
  };

  const sections = query.data?.exploreSections;
  const hasNearby = sections?.some((section) => section.kind === 'NEARBY') ?? false;

  let nearbySlot = null;
  if (geo.state.status === 'off') {
    nearbySlot = (
      <NearbyOptIn
        testID="explore-nearby-opt-in"
        state={geo.state.permission}
        busy={geo.enabling}
        onEnable={() => void geo.enable()}
        onOpenSettings={() => void openAppSettings()}
      />
    );
  } else if (geo.state.status === 'failed') {
    nearbySlot = (
      <LocationNotice
        testID="explore-location-problem"
        reason={geo.state.failure}
        onRetry={geo.retry}
      />
    );
  }

  let body;
  if (sections) {
    body = (
      <>
        {hasNearby ? null : nearbySlot}
        {sections.map((section) => (
          <ExploreSectionBlock
            key={section.kind}
            kind={section.kind}
            places={section.places}
            hasMore={section.hasMore}
          />
        ))}
      </>
    );
  } else if (query.error) {
    body = (
      <>
        {nearbySlot}
        <ApiErrorState
          testID="explore-error"
          error={query.error}
          retrying={query.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      </>
    );
  } else {
    body = <ExploreSkeleton testID="explore-skeleton" />;
  }

  return (
    <Screen
      edges={['top']}
      testID="screen-explore"
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
    >
      <ScreenHeader title={t('nav.explore')} />
      <View style={{ gap: spacing.xl, paddingBottom: spacing.xl }}>
        <SearchField
          testID="explore-search"
          value={text}
          onChangeText={setText}
          onSubmit={submit}
          onClear={() => setText('')}
          placeholder={t('shell.searchPlaceholder')}
        />
        {body}
      </View>
    </Screen>
  );
}
