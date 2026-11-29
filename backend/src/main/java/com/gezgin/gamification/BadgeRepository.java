package com.gezgin.gamification;

import com.gezgin.gamification.GamificationViews.BadgeGroup;
import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.gamification.GamificationViews.BadgeTier;
import com.gezgin.place.PlaceCategoryCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL access to {@code badge}, {@code earned_badge}, the badge counter of {@code user_stats} and the counts the
 * count-based rules need (BR-7.3, BR-7.4: scoring-eligible, non-deleted check-ins). Every statement is parameterized.
 * A definition whose parameters cannot be read is logged by code and left out, so one bad row written by an admin can
 * never stop every check-in.
 */
@Repository
class BadgeRepository {

    private static final Logger LOG = LoggerFactory.getLogger(BadgeRepository.class);

    /** A row of {@code earned_badge}. */
    record EarnedRow(UUID id, UUID badgeId, String month, Instant earnedAt) {}

    private static final String COLUMNS = """
            b.id, b.code, b.badge_group, b.tier, b.rule_type, b.rule_params::text AS rule_params, b.reward_points,
            b.artwork_key, b.in_collection, b.active, b.sort_order, b.name_tr, b.name_en, b.month_name_tr,
            b.month_name_en, b.description_tr, b.description_en""";

    /** Scoring-eligible check-ins of the user that still exist (BR-7.4, BR-1.6). */
    private static final String SCORING = " c.user_id = :user AND c.deleted_at IS NULL AND c.scoring_eligible ";

    private final JdbcClient jdbc;

    BadgeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static List<BadgeDefinition> definitions(JdbcClient.StatementSpec spec) {
        return spec.query((rs, n) -> read(rs)).list().stream().filter(Objects::nonNull).toList();
    }

    private static BadgeDefinition read(ResultSet rs) throws SQLException {
        String code = rs.getString("code");
        BadgeRuleType type = BadgeRuleType.valueOf(rs.getString("rule_type"));
        BadgeRule rule;
        try {
            rule = BadgeRule.parse(type, rs.getString("rule_params"));
        } catch (IllegalArgumentException e) {
            LOG.warn("Badge {} is ignored: {}", code, e.getMessage());
            return null;
        }
        int reward = rs.getInt("reward_points");
        Integer override = rs.wasNull() ? null : reward;
        return new BadgeDefinition(rs.getObject("id", UUID.class), code, BadgeGroup.valueOf(rs.getString("badge_group")),
                BadgeTier.valueOf(rs.getString("tier")), rule, override, rs.getString("artwork_key"),
                rs.getBoolean("in_collection"), rs.getBoolean("active"), rs.getInt("sort_order"),
                rs.getString("name_tr"), rs.getString("name_en"), rs.getString("month_name_tr"),
                rs.getString("month_name_en"), rs.getString("description_tr"), rs.getString("description_en"));
    }

    // ---- the catalog ------------------------------------------------------------------------

    /** Every active badge in catalog order. */
    List<BadgeDefinition> active() {
        return definitions(jdbc.sql("SELECT " + COLUMNS + " FROM badge b WHERE b.active ORDER BY b.sort_order"));
    }

    /** Every badge, active or not, in catalog order: what a request needs to name the badges of past results. */
    List<BadgeDefinition> all() {
        return definitions(jdbc.sql("SELECT " + COLUMNS + " FROM badge b ORDER BY b.sort_order"));
    }

    /** The active badges of the collection in catalog order (BR-7.2). */
    List<BadgeDefinition> activeCollection() {
        return definitions(jdbc.sql("SELECT " + COLUMNS
                + " FROM badge b WHERE b.active AND b.in_collection ORDER BY b.sort_order"));
    }

    Optional<BadgeDefinition> find(UUID id) {
        return definitions(jdbc.sql("SELECT " + COLUMNS + " FROM badge b WHERE b.id = :id").param("id", id))
                .stream().findFirst();
    }

    Optional<BadgeDefinition> findByCode(String code) {
        return definitions(jdbc.sql("SELECT " + COLUMNS + " FROM badge b WHERE b.code = :code").param("code", code))
                .stream().findFirst();
    }

    /** The badges with these ids, active or not (a past result or notification still names its badge). */
    Map<UUID, BadgeDefinition> findAll(Collection<UUID> ids) {
        Map<UUID, BadgeDefinition> result = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            definitions(jdbc.sql("SELECT " + COLUMNS + " FROM badge b WHERE b.id IN (:ids) ORDER BY b.sort_order")
                    .param("ids", new ArrayList<>(ids))).forEach(d -> result.put(d.id(), d));
        }
        return result;
    }

    /**
     * The active badges decided by check-ins that the user does not hold yet, in catalog order: the candidates of an
     * evaluation (BR-7.7). Monthly winner badges are granted by the monthly close and never evaluated.
     */
    List<BadgeDefinition> unearnedRuleBadges(UUID userId) {
        return definitions(jdbc.sql("SELECT " + COLUMNS + """

                  FROM badge b
                 WHERE b.active AND b.rule_type <> 'MONTHLY_RANK'
                   AND NOT EXISTS (SELECT 1 FROM earned_badge e WHERE e.user_id = :user AND e.badge_id = b.id)
                 ORDER BY b.sort_order""").param("user", userId));
    }

    // ---- earned badges ----------------------------------------------------------------------

    /** Records the badge for the user; false when the user already holds it (BR-7.5, BR-22.2). */
    boolean insertEarned(UUID id, UUID userId, UUID badgeId, String month, Instant at, UUID sourceCheckInId) {
        return jdbc.sql("""
                INSERT INTO earned_badge (id, user_id, badge_id, month, earned_at, source_checkin_id)
                VALUES (:id, :user, :badge, :month, :at, :checkin)
                ON CONFLICT ON CONSTRAINT uq_earned_badge DO NOTHING
                """).param("id", id).param("user", userId).param("badge", badgeId).param("month", month)
                .param("at", utc(at)).param("checkin", sourceCheckInId).update() == 1;
    }

    /** The user's ordinary earned badges (no month) by badge id. */
    Map<UUID, EarnedRow> earnedPlain(UUID userId) {
        Map<UUID, EarnedRow> result = new LinkedHashMap<>();
        jdbc.sql("SELECT id, badge_id, month, earned_at FROM earned_badge WHERE user_id = :user AND month IS NULL")
                .param("user", userId).query(BadgeRepository::earned).list().forEach(e -> result.put(e.badgeId(), e));
        return result;
    }

    /** The monthly winner badges of the user, most recent month first, then catalog order. */
    List<EarnedRow> earnedMonthly(UUID userId) {
        return jdbc.sql("""
                SELECT e.id, e.badge_id, e.month, e.earned_at
                  FROM earned_badge e JOIN badge b ON b.id = e.badge_id
                 WHERE e.user_id = :user AND e.month IS NOT NULL
                 ORDER BY e.month DESC, b.sort_order""").param("user", userId).query(BadgeRepository::earned).list();
    }

    /**
     * The most recent monthly winner badge of each of these users (BR-10.9): the latest month, and within a month the best rank
     * (catalog order). A user without one is absent. One statement for the page of a leaderboard.
     */
    Map<UUID, EarnedRow> latestMonthlyOf(Collection<UUID> userIds) {
        Map<UUID, EarnedRow> result = new LinkedHashMap<>();
        if (userIds.isEmpty()) {
            return result;
        }
        jdbc.sql("""
                SELECT DISTINCT ON (e.user_id) e.user_id, e.id, e.badge_id, e.month, e.earned_at
                  FROM earned_badge e JOIN badge b ON b.id = e.badge_id
                 WHERE e.user_id IN (:ids) AND e.month IS NOT NULL AND b.active
                 ORDER BY e.user_id, e.month DESC, b.sort_order""").param("ids", new ArrayList<>(userIds))
                .query((rs, n) -> Map.entry(rs.getObject("user_id", UUID.class), earned(rs, n))).list()
                .forEach(e -> result.put(e.getKey(), e.getValue()));
        return result;
    }

    /** The earned-badge records of the user with these ids (the sources of the ledger rows of badge awards). */
    Map<UUID, EarnedRow> earnedByIds(UUID userId, Collection<UUID> earnedIds) {
        Map<UUID, EarnedRow> result = new LinkedHashMap<>();
        if (!earnedIds.isEmpty()) {
            jdbc.sql("SELECT id, badge_id, month, earned_at FROM earned_badge WHERE user_id = :user AND id IN (:ids)")
                    .param("user", userId).param("ids", new ArrayList<>(earnedIds)).query(BadgeRepository::earned)
                    .list().forEach(e -> result.put(e.id(), e));
        }
        return result;
    }

    Optional<EarnedRow> earned(UUID userId, UUID badgeId, String month) {
        return jdbc.sql("""
                SELECT id, badge_id, month, earned_at FROM earned_badge
                 WHERE user_id = :user AND badge_id = :badge AND month IS NOT DISTINCT FROM CAST(:month AS CHAR(7))""")
                .param("user", userId).param("badge", badgeId).param("month", month)
                .query(BadgeRepository::earned).optional();
    }

    Optional<EarnedRow> latestMonthly(UUID userId, UUID badgeId) {
        return jdbc.sql("""
                SELECT id, badge_id, month, earned_at FROM earned_badge
                 WHERE user_id = :user AND badge_id = :badge AND month IS NOT NULL
                 ORDER BY month DESC LIMIT 1""").param("user", userId).param("badge", badgeId)
                .query(BadgeRepository::earned).optional();
    }

    private static EarnedRow earned(ResultSet rs, int n) throws SQLException {
        return new EarnedRow(rs.getObject("id", UUID.class), rs.getObject("badge_id", UUID.class), rs.getString("month"),
                rs.getObject("earned_at", OffsetDateTime.class).toInstant());
    }

    /** Counts a collection badge in {@code user_stats.badge_count} (D-074); the caller holds the statistics row lock. */
    void incrementBadgeCount(UUID userId) {
        jdbc.sql("UPDATE user_stats SET badge_count = badge_count + 1 WHERE user_id = :user").param("user", userId)
                .update();
    }

    /** Account deletion: the earned badges of the user. */
    void deleteEarnedOf(UUID userId) {
        jdbc.sql("DELETE FROM earned_badge WHERE user_id = :user").param("user", userId).update();
    }

    // ---- the counts of the count-based rules (BR-7.4: scoring-eligible, not deleted) --------------

    int scoringCheckIns(UUID userId) {
        return count("SELECT count(*) FROM checkin c WHERE" + SCORING, userId);
    }

    int distinctPlaces(UUID userId) {
        return count("SELECT count(DISTINCT c.place_id) FROM checkin c WHERE" + SCORING, userId);
    }

    /** Cities as BR-1.3 defines them: the province in Turkey, otherwise the country and the first-level area. */
    int distinctCities(UUID userId) {
        return count("""
                SELECT count(DISTINCT CASE WHEN p.country_code = 'TR' THEN p.province_code
                                           WHEN btrim(coalesce(p.admin_area, '')) <> ''
                                               THEN p.country_code || ':' || lower(btrim(p.admin_area)) END)
                  FROM checkin c JOIN place p ON p.id = c.place_id WHERE""" + SCORING, userId);
    }

    int distinctCountries(UUID userId) {
        return count("SELECT count(DISTINCT p.country_code) FROM checkin c JOIN place p ON p.id = c.place_id WHERE"
                + SCORING, userId);
    }

    int distinctProvinces(UUID userId) {
        return count("""
                SELECT count(DISTINCT p.province_code) FROM checkin c JOIN place p ON p.id = c.place_id
                 WHERE p.country_code = 'TR' AND p.province_code IS NOT NULL AND""" + SCORING, userId);
    }

    /** The number of provinces the provinces badge needs: the rows of {@code province} (81, SEED_CATALOG section 4). */
    int provinceCount() {
        return jdbc.sql("SELECT count(*) FROM province").query(Integer.class).single();
    }

    /** Check-ins that had a photo when they were created (BR-4.8). */
    int photoCheckIns(UUID userId) {
        return count("SELECT count(*) FROM checkin c WHERE c.photo_count >= 1 AND" + SCORING, userId);
    }

    /** Check-ins created in the hours [from, to) of the app time zone; the window wraps midnight when from is after to. */
    int hourWindowCheckIns(UUID userId, int fromHour, int toHour, String zone) {
        return jdbc.sql("""
                SELECT count(*) FROM checkin c
                 WHERE c.user_id = :user AND c.deleted_at IS NULL AND c.scoring_eligible
                   AND CASE WHEN :from < :to
                            THEN extract(hour FROM c.created_at AT TIME ZONE :zone) >= :from
                             AND extract(hour FROM c.created_at AT TIME ZONE :zone) < :to
                            ELSE extract(hour FROM c.created_at AT TIME ZONE :zone) >= :from
                              OR extract(hour FROM c.created_at AT TIME ZONE :zone) < :to END""")
                .param("user", userId).param("from", fromHour).param("to", toHour).param("zone", zone)
                .query(Integer.class).single();
    }

    int categoryPlaces(UUID userId, Collection<PlaceCategoryCode> categories) {
        return jdbc.sql("""
                SELECT count(DISTINCT c.place_id) FROM checkin c JOIN place p ON p.id = c.place_id
                 WHERE p.category_code IN (:categories) AND""" + SCORING)
                .param("categories", categories.stream().map(Enum::name).toList()).param("user", userId)
                .query(Integer.class).single();
    }

    private int count(String sql, UUID userId) {
        return jdbc.sql(sql).param("user", userId).query(Integer.class).single();
    }
}
