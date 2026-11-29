import { placeFixture } from '@/features/checkin/test-utils';
import { personFixture, peoplePage } from '@/features/social/test-utils';

import {
  SearchCitiesDocument,
  SearchPlacesDocument,
  SearchUsersDocument,
} from './search-operations';

export { renderWithApi } from '@/features/profile/test-utils';
export { graphqlError, personFixture } from '@/features/social/test-utils';
export { placeFixture } from '@/features/checkin/test-utils';

/** A city as search rows select it (`CityRowFields`); override any field. */
export function cityFixture(code = '34', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'City' as const,
    code,
    name: 'Istanbul',
    countryCode: 'TR',
    placesCount: 120,
    ...overrides,
  };
}

export const usersMock = (
  text: string,
  people: ReturnType<typeof personFixture>[],
  next: string | null = null,
  options: { after?: string; response?: Record<string, unknown> } = {},
) => ({
  request: {
    query: SearchUsersDocument,
    variables: { text, ...(options.after ? { after: options.after } : {}) },
  },
  result: { data: { searchUsers: peoplePage(people, next) } },
  ...options.response,
});

export const citiesMock = (
  text: string,
  cities: ReturnType<typeof cityFixture>[],
  next: string | null = null,
  options: { after?: string; response?: Record<string, unknown> } = {},
) => ({
  request: {
    query: SearchCitiesDocument,
    variables: { text, ...(options.after ? { after: options.after } : {}) },
  },
  result: {
    data: {
      searchCities: {
        __typename: 'CityConnection' as const,
        edges: cities.map((node) => ({
          __typename: 'CityEdge' as const,
          cursor: `cursor-${node.code}`,
          node,
        })),
        pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
      },
    },
  },
  ...options.response,
});

export const placesMock = (
  text: string,
  places: ReturnType<typeof placeFixture>[],
  response: Record<string, unknown> = {},
) => ({
  request: { query: SearchPlacesDocument, variables: { text } },
  result: {
    data: {
      searchPlaces: places.map((place) => ({
        __typename: 'PlaceSearchResult' as const,
        distanceMeters: null,
        place,
      })),
    },
  },
  ...response,
});
