package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.place.ExploreViews.CityView;
import com.gezgin.place.PlaceViews.CategoryView;
import com.gezgin.place.PlaceViews.PlaceView;
import com.gezgin.profile.ProfileViews.ProvinceView;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * GraphQL output types and enums of the gamification contract (API_CONTRACT section 10, "Gamification"; schema files
 * {@code gamification}, {@code badge}, {@code challenge}, {@code leaderboard}, {@code statistics}, {@code points}). Since
 * P5-01 they are the shapes the stub resolvers return; P5-02 to P5-06 fill them without changing a field. The enum names
 * are the values of the GraphQL enums of the same name.
 */
public final class GamificationViews {

    private GamificationViews() {}

    // ---- enums ----------------------------------------------------------------------------------

    /** {@code BadgeGroup} (BR-7.1). */
    public enum BadgeGroup { LANDMARK, CITY, ACHIEVEMENT, MONTHLY }

    /** {@code BadgeTier} (BR-7.1). */
    public enum BadgeTier { STANDARD, SPECIAL }

    /** {@code BadgeRuleType} (BR-7.3). */
    public enum BadgeRuleType {
        LANDMARK_ZONE, CITY_VISIT, FIRST_CHECKIN, DISTINCT_PLACES, DISTINCT_CITIES, DISTINCT_COUNTRIES,
        ALL_TR_PROVINCES, NIGHT_CHECKINS, PHOTO_CHECKINS, CATEGORY_DISTINCT_PLACES, MONTHLY_RANK
    }

    /** {@code ChallengeStatus} (BR-9.4, BR-9.5). */
    public enum ChallengeStatus { ACTIVE, COMPLETED, EXPIRED }

    /** {@code ChallengeRuleType} (BR-9.3). */
    public enum ChallengeRuleType {
        CHECKINS_IN_HOURS, PHOTO_CHECKINS, CONSECUTIVE_DAYS, BADGES_EARNED, WEEKEND_CHECKINS,
        CATEGORY_DISTINCT_PLACES, NEW_CITIES, TOTAL_CHECKINS
    }

    /** {@code ChallengeUnit}. */
    public enum ChallengeUnit { CHECKINS, DAYS, BADGES, PLACES, CITIES }

    /** {@code ChallengeSection} (BR-9.6). */
    public enum ChallengeSection { ACTIVE, COMPLETED, PAST }

    /** {@code LeaderboardAudience} (BR-10.1). */
    public enum LeaderboardAudience { GLOBAL, FRIENDS }

    /** {@code LeaderboardPeriod} (BR-10.1). */
    public enum LeaderboardPeriod { THIS_MONTH, ALL_TIME }

    // ---- badges ---------------------------------------------------------------------------------

    /** {@code BadgeSummary}. */
    public record BadgeView(
            UUID id,
            String code,
            String name,
            BadgeGroup group,
            BadgeTier tier,
            String artworkKey,
            int rewardPoints,
            String description,
            boolean inCollection) {}

    /** {@code BadgeProgress} (BR-7.6). */
    public record BadgeProgressView(int current, int target) {}

    /** {@code BadgeCondition}. */
    public record BadgeConditionView(
            BadgeRuleType rule,
            Integer target,
            Integer fromHour,
            Integer toHour,
            List<CategoryView> categories,
            String text) {}

    /** {@code UserBadge}. */
    public record UserBadgeView(
            BadgeView badge, boolean isEarned, Instant earnedAt, String month, BadgeProgressView progress) {}

    /** {@code BadgeCollection}. */
    public record BadgeCollectionView(
            List<UserBadgeView> badges,
            int earnedCount,
            int totalCount,
            ProvinceView hometown,
            List<UserBadgeView> monthlyBadges,
            boolean isContentHidden) {}

    /** {@code BadgeDetail}. */
    public record BadgeDetailView(
            BadgeView badge,
            boolean isEarned,
            Instant earnedAt,
            String month,
            BadgeProgressView progress,
            BadgeConditionView condition,
            PlaceView relatedPlace,
            CityView relatedCity,
            boolean isContentHidden) {}

    // ---- challenges -----------------------------------------------------------------------------

    /** {@code ChallengeSummary}. */
    public record ChallengeView(
            UUID id,
            String title,
            int current,
            int target,
            ChallengeStatus status,
            int rewardPoints,
            BadgeView rewardBadge,
            Instant endsAt,
            String description,
            ChallengeRuleType ruleType,
            ChallengeUnit unit,
            Instant startsAt,
            Instant completedAt,
            int remainingSeconds,
            String periodMonth) {}

    /** {@code ChallengeEdge}. */
    public record ChallengeEdgeView(String cursor, ChallengeView node) {}

    /** {@code ChallengeConnection}. */
    public record ChallengeConnectionView(List<ChallengeEdgeView> edges, PageInfoView pageInfo) {}

    // ---- leaderboards ---------------------------------------------------------------------------

    /** {@code LeaderboardEntry}. */
    public record LeaderboardEntryView(int rank, UserView user, int points, UserBadgeView specialBadge) {}

    /** {@code LeaderboardEdge}. */
    public record LeaderboardEdgeView(String cursor, LeaderboardEntryView node) {}

    /** {@code LeaderboardViewer}. */
    public record LeaderboardViewerView(boolean isRanked, Integer rank, int points, UserBadgeView specialBadge) {}

    /** {@code LeaderboardConnection}. */
    public record LeaderboardConnectionView(
            LeaderboardAudience audience,
            LeaderboardPeriod period,
            String month,
            List<LeaderboardEdgeView> edges,
            PageInfoView pageInfo,
            LeaderboardViewerView viewer) {}

    // ---- statistics -----------------------------------------------------------------------------

    /** {@code MostVisitedPlace}. */
    public record MostVisitedPlaceView(PlaceView place, int visitCount) {}

    /** {@code MostVisitedCity}. */
    public record MostVisitedCityView(String key, String name, String provinceCode, String countryCode, int visitCount) {}

    /** {@code CategoryCount}. */
    public record CategoryCountView(CategoryView category, int placesCount) {}

    /** {@code ProvinceProgress}. */
    public record ProvinceProgressView(int visited, int total, List<String> visitedCodes) {}

    /** {@code UserStatistics}. */
    public record UserStatisticsView(
            int totalCheckIns,
            int uniquePlaces,
            int citiesVisited,
            int countriesVisited,
            int totalPoints,
            int monthlyPoints,
            String month,
            int badgesEarned,
            int challengesCompleted,
            MostVisitedPlaceView mostVisitedPlace,
            MostVisitedCityView mostVisitedCity,
            int longestStreakDays,
            List<CategoryCountView> categoryDistribution,
            ProvinceProgressView provinces) {}

    // ---- point history --------------------------------------------------------------------------

    /**
     * {@code PointTransaction}. {@code sourceType} and {@code sourceId} are not schema fields: they name what the row is about
     * (for a reversal, the source of the award it takes back), so the badge and challenge engines can resolve {@code badge}
     * and {@code challengeTitle} with a schema mapping when they exist (P5-03, P5-04).
     */
    public record PointTransactionView(
            UUID id,
            int amount,
            PointReason reason,
            PointReason reversedReason,
            Instant createdAt,
            String month,
            String placeName,
            BadgeView badge,
            String challengeTitle,
            PointSourceType sourceType,
            String sourceId) {}

    /** {@code PointTransactionEdge}. */
    public record PointTransactionEdgeView(String cursor, PointTransactionView node) {}

    /** {@code PointTransactionConnection}. */
    public record PointTransactionConnectionView(
            List<PointTransactionEdgeView> edges, PageInfoView pageInfo, int totalPoints, int monthlyPoints) {}
}
