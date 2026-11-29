import type { ExploreSectionKind } from '@/graphql/graphql';
import { placeFixture } from '@/features/checkin/test-utils';

import { ExploreSectionDocument, ExploreSectionsDocument } from './explore-operations';

export {
  createFakeLocation,
  defaultPosition,
  graphqlError,
  placeFixture,
  renderCheckIn,
} from '@/features/checkin/test-utils';

/** The coordinates the fake location reports, as the API input. */
export const here = { latitude: 41.0082, longitude: 28.9784 };

/** One explore entry (`ExplorePlaceFields`); override the place or the numbers. */
export function exploreEntry(
  id: string,
  overrides: {
    place?: Record<string, unknown>;
    distanceMeters?: number | null;
    recent?: number;
  } = {},
) {
  return {
    __typename: 'ExplorePlace' as const,
    distanceMeters: overrides.distanceMeters ?? null,
    recentCheckInCount: overrides.recent ?? 0,
    place: placeFixture(id, { name: `Place ${id}`, ...overrides.place }),
  };
}

export function sectionFixture(
  kind: ExploreSectionKind,
  places: ReturnType<typeof exploreEntry>[],
  hasMore = false,
) {
  return { __typename: 'ExploreSection' as const, kind, hasMore, places };
}

/** The answer of `exploreSections`; pass the position the request is expected to carry. */
export const sectionsMock = (
  sections: ReturnType<typeof sectionFixture>[],
  position?: { latitude: number; longitude: number },
  response: Record<string, unknown> = {},
) => ({
  request: {
    query: ExploreSectionsDocument,
    variables: position ? { position } : {},
  },
  result: { data: { exploreSections: sections } },
  ...response,
});

/** One page of an explore list; `next` is the cursor of the following page, or null. */
export const sectionPageMock = (
  kind: ExploreSectionKind,
  entries: ReturnType<typeof exploreEntry>[],
  next: string | null,
  options: {
    position?: { latitude: number; longitude: number };
    after?: string;
    response?: Record<string, unknown>;
  } = {},
) => ({
  request: {
    query: ExploreSectionDocument,
    variables: {
      kind,
      ...(options.position ? { position: options.position } : {}),
      ...(options.after ? { after: options.after } : {}),
    },
  },
  result: {
    data: {
      exploreSection: {
        __typename: 'ExplorePlaceConnection' as const,
        edges: entries.map((node) => ({
          __typename: 'ExplorePlaceEdge' as const,
          cursor: `cursor-${node.place.id}`,
          node,
        })),
        pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
      },
    },
  },
  ...options.response,
});
