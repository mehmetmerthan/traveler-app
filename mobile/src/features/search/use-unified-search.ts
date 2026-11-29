import { useQuery } from '@apollo/client/react';
import { useCallback } from 'react';

import type { CityRowData } from '@/features/city/city-row';
import type { PlaceCardData } from '@/features/places/place-row';
import type { UserRowData } from '@/features/social/user-row';
import { useLoadMore } from '@/features/system/use-load-more';
import { normalizeError } from '@/lib/api';
import { useOnReconnect } from '@/lib/connectivity';

import {
  SearchCitiesDocument,
  SearchPlacesDocument,
  SearchUsersDocument,
} from './search-operations';

/** One result group as the screen draws it. */
export type SearchGroupState<T> = {
  items: readonly T[];
  /** The first answer is still on its way. */
  loading: boolean;
  /** The error of the first answer while nothing is loaded; later failures keep the list. */
  error: unknown;
  /** The server said the text is too short (`VALIDATION_FAILED`): not a failure, a request to type more. */
  tooShort: boolean;
  hasNextPage: boolean;
  loadMore: () => Promise<void>;
  loadingMore: boolean;
  moreError: unknown;
  retry: () => void;
};

export type PlaceResult = { place: PlaceCardData; distanceMeters?: number | null };

type Connection<T> = {
  edges: { node: T }[];
  pageInfo: { hasNextPage: boolean; endCursor?: string | null };
};

/** A first answer that was refused for its text: the server's way of saying "keep typing". */
function isTooShort(error: unknown): boolean {
  return !!error && normalizeError(error).code === 'VALIDATION_FAILED';
}

/**
 * The three searches behind one input (EXP-3): users and cities are cursor connections, places
 * one bounded list. `text` is what the user typed after the pause; the server decides what is too
 * short, and the app only reads the answer (D-058). Each group fails, loads and empties on its
 * own, so one failing search never hides the other two.
 */
export function useUnifiedSearch(text: string) {
  const skip = text.length === 0;
  const options = {
    variables: { text },
    skip,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  } as const;

  const usersQuery = useQuery(SearchUsersDocument, options);
  const citiesQuery = useQuery(SearchCitiesDocument, options);
  const placesQuery = useQuery(SearchPlacesDocument, options);

  const users = usersQuery.data?.searchUsers as Connection<UserRowData> | undefined;
  const cities = citiesQuery.data?.searchCities as Connection<CityRowData> | undefined;
  const places = placesQuery.data?.searchPlaces as PlaceResult[] | undefined;

  const usersMore = useLoadMore(
    usersQuery.fetchMore as never,
    users?.pageInfo.hasNextPage ?? false,
    users?.pageInfo.endCursor,
  );
  const citiesMore = useLoadMore(
    citiesQuery.fetchMore as never,
    cities?.pageInfo.hasNextPage ?? false,
    cities?.pageInfo.endCursor,
  );

  const { refetch: refetchUsers } = usersQuery;
  const { refetch: refetchCities } = citiesQuery;
  const { refetch: refetchPlaces } = placesQuery;
  const retryUsers = useCallback(() => void refetchUsers().catch(() => undefined), [refetchUsers]);
  const retryCities = useCallback(
    () => void refetchCities().catch(() => undefined),
    [refetchCities],
  );
  const retryPlaces = useCallback(
    () => void refetchPlaces().catch(() => undefined),
    [refetchPlaces],
  );

  // A group that failed offline asks again when the connection returns.
  useOnReconnect(() => {
    if (skip) return;
    if (!users && usersQuery.error) retryUsers();
    if (!cities && citiesQuery.error) retryCities();
    if (!places && placesQuery.error) retryPlaces();
  });

  const none = () => Promise.resolve();
  const usersState: SearchGroupState<UserRowData> = {
    items: users?.edges.map((edge) => edge.node) ?? [],
    loading: !skip && !users && !usersQuery.error,
    error: users ? null : (usersQuery.error ?? null),
    tooShort: !users && isTooShort(usersQuery.error),
    hasNextPage: users?.pageInfo.hasNextPage ?? false,
    loadMore: usersMore.loadMore,
    loadingMore: usersMore.loadingMore,
    moreError: usersMore.moreError,
    retry: retryUsers,
  };
  const citiesState: SearchGroupState<CityRowData> = {
    items: cities?.edges.map((edge) => edge.node) ?? [],
    loading: !skip && !cities && !citiesQuery.error,
    error: cities ? null : (citiesQuery.error ?? null),
    tooShort: !cities && isTooShort(citiesQuery.error),
    hasNextPage: cities?.pageInfo.hasNextPage ?? false,
    loadMore: citiesMore.loadMore,
    loadingMore: citiesMore.loadingMore,
    moreError: citiesMore.moreError,
    retry: retryCities,
  };
  const placesState: SearchGroupState<PlaceResult> = {
    items: places ?? [],
    loading: !skip && !places && !placesQuery.error,
    error: places ? null : (placesQuery.error ?? null),
    tooShort: !places && isTooShort(placesQuery.error),
    hasNextPage: false,
    loadMore: none,
    loadingMore: false,
    moreError: null,
    retry: retryPlaces,
  };

  const groups = [usersState, placesState, citiesState];
  return {
    users: usersState,
    places: placesState,
    cities: citiesState,
    /** Every group was refused for its length: ask for more letters instead of showing errors. */
    tooShort: !skip && groups.every((group) => group.tooShort),
    /** Every group answered and none has a result. */
    noResults:
      !skip &&
      groups.every(
        (group) => !group.loading && !group.error && !group.tooShort && group.items.length === 0,
      ),
  };
}
