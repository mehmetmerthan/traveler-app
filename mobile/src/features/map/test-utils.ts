import { UserPlaceCheckInsDocument, VisitMapDocument } from './visit-map-operations';

/** A visited place as `visitedPlaces` answers; override any field. */
export function visitedPlace(placeId: string, overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'VisitedPlace' as const,
    placeId,
    name: `Place ${placeId}`,
    category: 'MONUMENT' as const,
    latitude: 41.0256,
    longitude: 28.9744,
    visitCount: 1,
    firstVisitAt: '2026-10-01T10:00:00.000Z',
    lastVisitAt: '2026-10-01T10:00:00.000Z',
    ...overrides,
  };
}

export function visitedCity(key: string, name: string, overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'VisitedCity' as const,
    key,
    name,
    provinceCode: key.length === 2 ? key : null,
    countryCode: 'TR',
    placesCount: 1,
    lastVisitAt: '2026-10-01T10:00:00.000Z',
    ...overrides,
  };
}

export function visitedCountry(
  countryCode: string,
  name: string,
  overrides: Record<string, unknown> = {},
) {
  return {
    __typename: 'VisitedCountry' as const,
    countryCode,
    name,
    placesCount: 1,
    lastVisitAt: '2026-10-01T10:00:00.000Z',
    ...overrides,
  };
}

/** The `VisitMap` data of a user; defaults to an empty, visible map. */
export function visitMapData(
  userId: string,
  options: {
    places?: ReturnType<typeof visitedPlace>[];
    cities?: ReturnType<typeof visitedCity>[];
    countries?: ReturnType<typeof visitedCountry>[];
    hidden?: boolean;
  } = {},
) {
  return {
    user: { __typename: 'User' as const, id: userId, isContentHidden: options.hidden ?? false },
    visitedPlaces: options.places ?? [],
    visitedRegions: {
      __typename: 'VisitedRegions' as const,
      cities: options.cities ?? [],
      countries: options.countries ?? [],
    },
  };
}

export function visitMapMock(userId: string, options: Parameters<typeof visitMapData>[1] = {}) {
  return {
    request: { query: VisitMapDocument, variables: { userId } },
    result: { data: visitMapData(userId, options) },
  };
}

/** The visits of a user at a place: a page of check-ins (see `connectionFixture`). */
export function placeVisitsMock(
  userId: string,
  placeId: string,
  connection: object,
  variables: Record<string, unknown> = {},
) {
  return {
    request: { query: UserPlaceCheckInsDocument, variables: { userId, placeId, ...variables } },
    result: { data: { userCheckIns: connection } },
  };
}
