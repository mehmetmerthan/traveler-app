import { GraphQLError } from 'graphql';
import type { ReactElement } from 'react';

import {
  LocationError,
  LocationServiceProvider,
  type DevicePosition,
  type LocationFailure,
  type LocationService,
} from '@/lib/location';
import type { PermissionState } from '@/lib/permissions';
import { CelebrationProvider } from '@/ui';
import { renderWithApi, type RenderApiOptions } from '@/features/profile/test-utils';

import { CheckInRulesDocument, CreateCheckInDocument } from './checkin-operations';
import type { CheckInResultData } from './compose-store';
import { PlaceCardDocument } from '@/features/places/places-operations';

export { photo } from '@/features/profile/test-utils';

export const defaultPosition: DevicePosition = {
  latitude: 41.0082,
  longitude: 28.9784,
  accuracyMeters: 8,
  isMocked: false,
};

export type FakeLocation = LocationService & {
  getPosition: jest.Mock<Promise<DevicePosition>, []>;
  request: jest.Mock<Promise<PermissionState>, []>;
  /** The next reads (and every one after) answer with this position. */
  setPosition: (position: DevicePosition) => void;
  /** The next reads (and every one after) fail with this reason. */
  failWith: (reason: LocationFailure | null) => void;
  setPermission: (state: PermissionState) => void;
};

/** A location service whose permission and position the test controls. */
export function createFakeLocation(
  options: { permission?: PermissionState; afterRequest?: PermissionState } = {},
): FakeLocation {
  let permission: PermissionState = options.permission ?? 'granted';
  let position = defaultPosition;
  let failure: LocationFailure | null = null;
  const request = jest.fn(async () => {
    permission = options.afterRequest ?? 'granted';
    return permission;
  });
  const getPosition = jest.fn(async () => {
    if (failure) throw new LocationError(failure);
    return position;
  });
  return {
    permission: { kind: 'location', get: async () => permission, request },
    getPosition,
    request,
    setPosition: (next) => {
      position = next;
    },
    failWith: (reason) => {
      failure = reason;
    },
    setPermission: (state) => {
      permission = state;
    },
  };
}

/** `renderWithApi` plus a location service. */
export async function renderCheckIn(
  ui: ReactElement,
  options: RenderApiOptions & { location?: FakeLocation },
) {
  const location = options.location ?? createFakeLocation();
  const view = await renderWithApi(
    <LocationServiceProvider service={location}>
      <CelebrationProvider>{ui}</CelebrationProvider>
    </LocationServiceProvider>,
    options,
  );
  return { ...view, location };
}

export function placeFixture(id = 'place-1', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'Place' as const,
    id,
    name: 'Galata Tower',
    address: 'Bereketzade, Galata Kulesi',
    locality: 'Beyoğlu',
    adminArea: 'Istanbul',
    countryCode: 'TR',
    latitude: 41.0256,
    longitude: 28.9744,
    category: {
      __typename: 'PlaceCategory' as const,
      code: 'MONUMENT' as const,
      name: 'Monument',
      iconKey: 'monument',
    },
    ...overrides,
  };
}

export const rulesFixture = {
  __typename: 'CheckInRules' as const,
  maxPhotos: 3,
  captionMaxLength: 120,
  maxUploadBytes: 2_000_000,
};

export const rulesMock = {
  request: { query: CheckInRulesDocument },
  result: { data: { checkInRules: rulesFixture } },
};

export const placeMock = (id = 'place-1', overrides: Record<string, unknown> = {}) => ({
  request: { query: PlaceCardDocument, variables: { id } },
  result: { data: { place: placeFixture(id, overrides) } },
});

export function graphqlError(code: string, details: Record<string, unknown> = {}) {
  return { errors: [new GraphQLError(code, { extensions: { code, ...details } })] };
}

export const userFixture = {
  __typename: 'User' as const,
  id: 'user-1',
  username: 'ada',
  firstName: 'Ada',
  lastName: 'Lovelace',
  bio: null,
  avatar: null,
  cover: null,
  isPrivate: false,
  hometown: null,
  followersCount: 12,
  followingCount: 7,
  uniquePlacesCount: 42,
  checkInsCount: 59,
  earnedBadgesCount: 0,
  totalPoints: 1280,
  socialLinks: [],
  viewerRelationship: 'SELF' as const,
  isContentHidden: false,
};

/** What `createCheckIn` answers; override any part. */
export function resultFixture(
  overrides: Partial<Record<keyof CheckInResultData, unknown>> = {},
): CheckInResultData {
  return {
    __typename: 'CheckInResult',
    isReplay: false,
    scoringEligible: true,
    nonScoringReason: null,
    points: { __typename: 'PointsBreakdown', total: 0, lines: [] },
    checkIn: {
      __typename: 'CheckIn',
      id: 'checkin-1',
      caption: null,
      createdAt: '2026-11-29T10:00:00Z',
      place: placeFixture(),
      photos: [],
    },
    newBadges: [],
    completedChallenges: [],
    challengeProgress: [],
    user: userFixture,
    ...overrides,
  } as CheckInResultData;
}

export const createRequest = (input: Record<string, unknown>) => ({
  query: CreateCheckInDocument,
  variables: { input },
});

export const createMock = (
  input: Record<string, unknown>,
  response: { result: object } | { error: Error },
) => ({ request: createRequest(input), ...response });

/** A check-in as every list and the detail select it (`CheckInFields`); override any field. */
export function checkInFixture(id = 'c1', overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'CheckIn' as const,
    id,
    caption: `Caption of ${id}`,
    createdAt: '2026-11-20T10:00:00Z',
    editedAt: null,
    viewerCanEdit: true,
    viewerCanDelete: true,
    likeCount: 0,
    commentCount: 0,
    viewerHasLiked: false,
    author: {
      __typename: 'User' as const,
      id: userFixture.id,
      username: userFixture.username,
      firstName: userFixture.firstName,
      lastName: userFixture.lastName,
      avatar: null,
    },
    place: placeFixture(),
    photos: [] as ReturnType<typeof import('@/features/profile/test-utils').photo>[],
    ...overrides,
  };
}

/** A page of check-ins; `next` is the cursor of the following page, or null for the last one. */
export function connectionFixture(nodes: ReturnType<typeof checkInFixture>[], next: string | null) {
  return {
    __typename: 'CheckInConnection' as const,
    edges: nodes.map((node) => ({
      __typename: 'CheckInEdge' as const,
      cursor: `cursor-${node.id}`,
      node,
    })),
    pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
  };
}
