import { graphql } from '@/graphql';

/**
 * Every figure of the statistics screen (PRD 24, BR-21.1). The answer is null when the user's
 * content is hidden from the viewer (BR-12.7); unknown, blocked or suspended users answer
 * `NOT_FOUND`.
 */
export const UserStatisticsDocument = graphql(`
  query UserStatistics($userId: ID!) {
    userStatistics(userId: $userId) {
      totalCheckIns
      uniquePlaces
      citiesVisited
      countriesVisited
      totalPoints
      monthlyPoints
      month
      badgesEarned
      challengesCompleted
      longestStreakDays
      mostVisitedPlace {
        visitCount
        place {
          id
          name
        }
      }
      mostVisitedCity {
        key
        name
        provinceCode
        countryCode
        visitCount
      }
      categoryDistribution {
        placesCount
        category {
          code
          name
          iconKey
        }
      }
      provinces {
        visited
        total
        visitedCodes
      }
    }
  }
`);
