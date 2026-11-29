package com.gezgin.gamification;

import com.gezgin.place.PlaceCategoryCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The read-only statements of the statistics query (BR-21.1, DATA_MODEL section 10 "Statistics (P5-06)"). Every statement is driven by
 * the key of the user: {@code user_stats_pkey}, {@code user_monthly_points_pkey}, {@code user_place_visit_pkey} and
 * {@code ix_checkin_user_created}. All of them count what the check-in pipeline counts: every non-deleted check-in. The statements are
 * constants so that {@code StatisticsIndexIT} reads the plans of exactly what runs.
 */
@Repository
class StatisticsRepository {

    /** The stored counters of a user. */
    record Counters(int checkIns, int uniquePlaces, int cities, int countries, int totalPoints, int badges, int challenges) {}

    /** The most visited place: its id and the user's check-ins there. */
    record PlaceVisits(UUID placeId, int visitCount) {}

    /** A category and the distinct visited places in it. */
    record CategoryPlaces(PlaceCategoryCode category, int placesCount) {}

    /** Primary key {@code user_stats_pkey}. */
    static final String COUNTERS = """
            SELECT checkin_count, unique_place_count, city_count, country_count, total_points, badge_count,
                   challenge_completed_count
            FROM user_stats WHERE user_id = :user""";

    /** Primary key {@code user_monthly_points_pkey}. */
    static final String MONTHLY_POINTS =
            "SELECT points FROM user_monthly_points WHERE user_id = :user AND month = CAST(:month AS CHAR(7))";

    /**
     * Ties go to the later last visit, then to the lower place id in PostgreSQL's order of {@code uuid} (unsigned bytes from the first,
     * the order of the lower-case canonical text), which is not {@code UUID.compareTo} (signed halves). The visited places of the user
     * are a {@code user_place_visit_pkey} range, then a top-1 sort.
     */
    static final String MOST_VISITED_PLACE = """
            SELECT place_id, visit_count FROM user_place_visit
            WHERE user_id = :user AND visit_count > 0
            ORDER BY visit_count DESC, last_visit_at DESC, place_id ASC
            LIMIT 1""";

    /**
     * The distinct local days with a non-deleted check-in, numbered; the date minus its number is constant inside a run (gaps and
     * islands). The longest run is the largest island, 0 without check-ins. An {@code ix_checkin_user_created} range.
     */
    static final String LONGEST_STREAK = """
            WITH days AS (
                SELECT DISTINCT CAST(created_at AT TIME ZONE :zone AS date) AS day
                FROM checkin WHERE user_id = :user AND deleted_at IS NULL),
            runs AS (
                SELECT day - CAST(row_number() OVER (ORDER BY day) AS integer) AS island FROM days)
            SELECT COALESCE(max(length), 0) FROM (SELECT count(*) AS length FROM runs GROUP BY island) r""";

    /** Distinct visited places per category, largest first, then the category code in byte order. A {@code user_place_visit_pkey} range. */
    static final String CATEGORIES = """
            SELECT p.category_code, count(*) AS places
            FROM user_place_visit v JOIN place p ON p.id = v.place_id
            WHERE v.user_id = :user AND v.visit_count > 0
            GROUP BY p.category_code
            ORDER BY places DESC, p.category_code COLLATE "C"
            """;

    /** The plate codes of the Turkish provinces with a visited place, ascending. A place outside Turkey has no province. */
    static final String PROVINCES = """
            SELECT DISTINCT p.province_code
            FROM user_place_visit v JOIN place p ON p.id = v.place_id
            WHERE v.user_id = :user AND v.visit_count > 0 AND p.country_code = 'TR' AND p.province_code IS NOT NULL
            ORDER BY p.province_code""";

    private final JdbcClient jdbc;

    StatisticsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The counters row (all zeros when the user has none). */
    Counters counters(UUID userId) {
        return jdbc.sql(COUNTERS)
                .param("user", userId)
                .query((rs, n) -> new Counters(rs.getInt("checkin_count"), rs.getInt("unique_place_count"),
                        rs.getInt("city_count"), rs.getInt("country_count"),
                        (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, rs.getLong("total_points"))),
                        rs.getInt("badge_count"), rs.getInt("challenge_completed_count")))
                .optional().orElse(new Counters(0, 0, 0, 0, 0, 0, 0));
    }

    /** The points of the month, 0 without a row. */
    int monthlyPoints(UUID userId, String month) {
        return jdbc.sql(MONTHLY_POINTS)
                .param("user", userId).param("month", month)
                .query(Integer.class).optional().orElse(0);
    }

    Optional<PlaceVisits> mostVisitedPlace(UUID userId) {
        return jdbc.sql(MOST_VISITED_PLACE)
                .param("user", userId)
                .query((rs, n) -> new PlaceVisits(rs.getObject("place_id", UUID.class), rs.getInt("visit_count")))
                .optional();
    }

    /** The longest run of consecutive calendar days (in {@code zone}) with a non-deleted check-in, 0 without any. */
    int longestStreak(UUID userId, String zone) {
        return jdbc.sql(LONGEST_STREAK)
                .param("user", userId).param("zone", zone)
                .query(Integer.class).single();
    }

    List<CategoryPlaces> categories(UUID userId) {
        return jdbc.sql(CATEGORIES)
                .param("user", userId)
                .query((rs, n) -> new CategoryPlaces(PlaceCategoryCode.valueOf(rs.getString("category_code")), rs.getInt("places")))
                .list();
    }

    List<String> visitedProvinceCodes(UUID userId) {
        return jdbc.sql(PROVINCES)
                .param("user", userId)
                .query((rs, n) -> rs.getString(1).strip())
                .list();
    }
}
