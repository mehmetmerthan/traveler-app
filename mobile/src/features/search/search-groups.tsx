import { router } from 'expo-router';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { CityRow, type CityRowData } from '@/features/city/city-row';
import { PlaceRow, PlaceRowsSkeleton } from '@/features/places/place-row';
import { FollowButton } from '@/features/social/follow-button';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { useOpenProfile } from '@/features/social/use-open-profile';
import { UserRow, UserRowsSkeleton, type UserRowData } from '@/features/social/user-row';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { useIsOffline } from '@/lib/connectivity';
import { routes } from '@/lib/routes';
import { Notice, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import { searchSettings } from './search-settings';
import type { PlaceResult, SearchGroupState } from './use-unified-search';

type GroupKind = 'users' | 'places' | 'cities';

/**
 * One result group: its heading, then a skeleton, a retry notice, a short line for "nothing
 * here", or the rows. Rows are revealed a few at a time ("Show more"); when the group is a
 * connection and the loaded rows run out, the same button asks the server for the next page.
 */
function SearchGroup<T>({
  kind,
  state,
  renderItem,
  skeleton,
}: {
  kind: GroupKind;
  state: SearchGroupState<T>;
  renderItem: (item: T) => ReactNode;
  skeleton: ReactNode;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const errorMessage = useErrorMessage();
  const offlineDevice = useIsOffline();
  const [shown, setShown] = useState<number>(searchSettings.groupStep);
  const { items, hasNextPage, loadMore } = state;

  const reveal = () => {
    const next = shown + searchSettings.groupStep;
    setShown(next);
    if (next > items.length && hasNextPage) void loadMore();
  };

  let body: ReactNode;
  if (state.loading) body = skeleton;
  else if (state.tooShort) {
    body = (
      <Text testID={`search-${kind}-short`} variant="body" color="textSecondary">
        {t('search.groupTooShort')}
      </Text>
    );
  } else if (state.error) {
    // No connection reads as "offline", not as a failure of the search itself.
    const offline = offlineDevice || normalizeError(state.error).code === 'NETWORK_ERROR';
    body = (
      <Notice
        testID={`search-${kind}-error`}
        tone={offline ? 'info' : 'danger'}
        title={offline ? t('ui.offline.title') : t(`search.groups.${kind}.errorTitle`)}
        body={offline && offlineDevice ? t('ui.offline.retryBody') : errorMessage(state.error)}
        actions={[{ label: t('ui.retry'), onPress: state.retry }]}
      />
    );
  } else if (items.length === 0) {
    body = (
      <Text testID={`search-${kind}-empty`} variant="body" color="textSecondary">
        {t(`search.groups.${kind}.empty`)}
      </Text>
    );
  } else {
    body = (
      <>
        {items.slice(0, shown).map((item) => renderItem(item))}
        <LoadMoreFooter
          testID={`search-${kind}-more`}
          hasNextPage={shown < items.length || hasNextPage}
          loadingMore={state.loadingMore}
          moreError={state.moreError}
          onLoadMore={state.moreError ? () => void loadMore() : reveal}
          moreLabel={t(`search.groups.${kind}.more`)}
          errorTitle={t(`search.groups.${kind}.moreErrorTitle`)}
          loading={skeleton}
        />
      </>
    );
  }

  return (
    <View testID={`search-group-${kind}`} style={{ gap: spacing.md }}>
      <Text variant="title3" accessibilityRole="header">
        {t(`search.groups.${kind}.title`)}
      </Text>
      {body}
    </View>
  );
}

type Opened = (text?: undefined) => void;

/** People: a `UserRow` with its follow button, whose state is the server's. */
export function UsersGroup({
  state,
  onOpened,
}: {
  state: SearchGroupState<UserRowData>;
  onOpened: Opened;
}) {
  const { t } = useTranslation();
  const openProfile = useOpenProfile();
  return (
    <SearchGroup
      kind="users"
      state={state}
      skeleton={
        <UserRowsSkeleton testID="search-users-skeleton" label={t('search.loading')} count={2} />
      }
      renderItem={(user) => (
        <UserRow
          key={user.id}
          testID={`search-user-${user.id}`}
          user={user}
          onPress={() => {
            onOpened();
            openProfile(user.id);
          }}
          trailing={<FollowButton testID={`search-user-${user.id}-follow`} user={user} size="sm" />}
        />
      )}
    />
  );
}

/** Places: the bounded list of `searchPlaces`, each opening the place screen. */
export function PlacesGroup({
  state,
  onOpened,
}: {
  state: SearchGroupState<PlaceResult>;
  onOpened: Opened;
}) {
  const { t } = useTranslation();
  return (
    <SearchGroup
      kind="places"
      state={state}
      skeleton={<PlaceRowsSkeleton testID="search-places-skeleton" label={t('search.loading')} />}
      renderItem={(result) => (
        <PlaceRow
          key={result.place.id}
          testID={`search-place-${result.place.id}`}
          place={result.place}
          distanceMeters={result.distanceMeters}
          onPress={() => {
            onOpened();
            router.push(routes.place(result.place.id));
          }}
        />
      )}
    />
  );
}

/** Cities: each opens the city page. */
export function CitiesGroup({
  state,
  onOpened,
}: {
  state: SearchGroupState<CityRowData>;
  onOpened: Opened;
}) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SearchGroup
      kind="cities"
      state={state}
      skeleton={
        <SkeletonGroup
          testID="search-cities-skeleton"
          accessibilityLabel={t('search.loading')}
          style={{ gap: spacing.md }}
        >
          <Skeleton shape="block" height={sizes.avatarLg} />
        </SkeletonGroup>
      }
      renderItem={(city) => (
        <CityRow
          key={city.code}
          testID={`search-city-${city.code}`}
          city={city}
          onPress={() => {
            onOpened();
            router.push(routes.city(city.code));
          }}
        />
      )}
    />
  );
}
