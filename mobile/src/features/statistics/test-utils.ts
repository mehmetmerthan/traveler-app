import { UserStatisticsDocument } from './statistics-operations';

/** The `userStatistics` answer; `null` is the hidden state. Override any figure. */
export function statisticsData(overrides: Record<string, unknown> | null = {}) {
  if (overrides === null) return { userStatistics: null };
  return {
    userStatistics: {
      __typename: 'UserStatistics' as const,
      totalCheckIns: 58,
      uniquePlaces: 41,
      citiesVisited: 9,
      countriesVisited: 3,
      totalPoints: 12800,
      monthlyPoints: 640,
      month: '2026-11',
      badgesEarned: 12,
      challengesCompleted: 4,
      longestStreakDays: 6,
      mostVisitedPlace: {
        __typename: 'MostVisitedPlace' as const,
        visitCount: 5,
        place: { __typename: 'Place' as const, id: 'place-1', name: 'Galata Tower' },
      },
      mostVisitedCity: {
        __typename: 'MostVisitedCity' as const,
        key: '34',
        name: 'Istanbul',
        provinceCode: '34',
        countryCode: 'TR',
        visitCount: 21,
      },
      categoryDistribution: [
        {
          __typename: 'CategoryCount' as const,
          placesCount: 12,
          category: {
            __typename: 'PlaceCategory' as const,
            code: 'MUSEUM' as const,
            name: 'Museum',
            iconKey: 'museum',
          },
        },
        {
          __typename: 'CategoryCount' as const,
          placesCount: 6,
          category: {
            __typename: 'PlaceCategory' as const,
            code: 'CAFE' as const,
            name: 'Cafe',
            iconKey: 'cafe',
          },
        },
      ],
      provinces: {
        __typename: 'ProvinceProgress' as const,
        visited: 3,
        total: 81,
        visitedCodes: ['06', '34', '35'],
      },
      ...overrides,
    },
  };
}

export function statisticsMock(userId: string, overrides: Record<string, unknown> | null = {}) {
  return {
    request: { query: UserStatisticsDocument, variables: { userId } },
    result: { data: statisticsData(overrides) },
  };
}
