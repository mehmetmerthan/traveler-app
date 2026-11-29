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

    /**
     * The badge row locked {@code FOR NO KEY UPDATE}: what an administrator's update takes first, so two updates and the evaluation
     * of a check-in see one state (see "Lock order" in DATA_MODEL: the badge row comes before the statistics rows it changes).
     */
    Optional<BadgeDefinition> lockForUpdate(UUID id) {
        return definitions(jdbc.sql("SELECT " + COLUMNS + " FROM badge b WHERE b.id = :id FOR NO KEY UPDATE OF b").param("id", id))
                .stream().findFirst();
    }

    /**
     * What the engine reads after it recorded an earned row, with the row locked {@code FOR SHARE} (it conflicts with an
     * administrator's update, so the answer is the committed state and cannot change before this transaction ends): whether the
     * badge is still active and still in the collection. Empty when the row is gone.
     */
    Optional<boolean[]> lockLiveState(UUID badgeId) {
        return jdbc.sql("SELECT active, in_collection FROM badge WHERE id = :id FOR SHARE").param("id", badgeId)
                .query((rs, n) -> new boolean[] {rs.getBoolean("active"), rs.getBoolean("in_collection")}).optional();
    }

    /** Removes one earned row (the engine found the badge switched off after recording it, in the same transaction). */
    void deleteEarned(UUID earnedId) {
        jdbc.sql("DELETE FROM earned_badge WHERE id = :id").param("id", earnedId).update();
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

    // ---- the admin API (P6-01) ----------------------------------------------------------------

    /** The number of earned rows of every badge that has any (ordinary rows and monthly winner rows alike). */
    Map<UUID, Long> earnedCounts() {
        Map<UUID, Long> counts = new LinkedHashMap<>();
        jdbc.sql("SELECT badge_id, count(*) AS n FROM earned_badge GROUP BY badge_id").query((rs, n) -> {
            counts.put(rs.getObject("badge_id", UUID.class), rs.getLong("n"));
            return null;
        }).list();
        return counts;
    }

    /** The next catalog position; the caller holds {@link #lockCatalogOrder}. */
    int nextSortOrder() {
        return jdbc.sql("SELECT coalesce(max(sort_order), 0) + 1 FROM badge").query(Integer.class).single();
    }

    /** Serializes the administrators that add a badge, so the catalog positions stay unique without a retry. */
    void lockCatalogOrder() {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('gezgin-badge-catalog-order'))").query().singleValue();
    }

    boolean codeExists(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM badge WHERE code = :code)").param("code", code)
                .query(Boolean.class).single();
    }

    boolean sortOrderExists(int sortOrder) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM badge WHERE sort_order = :o)").param("o", sortOrder)
                .query(Boolean.class).single();
    }

    /** Inserts a definition; {@code ruleParams} is the validated JSON of the rule. */
    void insertDefinition(UUID id, String code, BadgeGroup group, BadgeTier tier, BadgeRuleType ruleType, String ruleParams,
            Integer rewardPoints, String artworkKey, boolean inCollection, boolean active, int sortOrder, String nameTr,
            String nameEn, String descriptionTr, String descriptionEn, Instant at) {
        jdbc.sql("""
                INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, reward_points, artwork_key,
                                   in_collection, active, sort_order, name_tr, name_en, description_tr, description_en,
                                   created_at)
                VALUES (:id, :code, :group, :tier, :type, CAST(:params AS jsonb), :reward, :artwork, :collection, :active,
                        :sort, :nameTr, :nameEn, :descTr, :descEn, :at)""")
                .param("id", id).param("code", code).param("group", group.name()).param("tier", tier.name())
                .param("type", ruleType.name()).param("params", ruleParams).param("reward", rewardPoints)
                .param("artwork", artworkKey).param("collection", inCollection).param("active", active)
                .param("sort", sortOrder).param("nameTr", nameTr).param("nameEn", nameEn).param("descTr", descriptionTr)
                .param("descEn", descriptionEn).param("at", utc(at)).update();
    }

    /** Replaces the editable columns of a definition (the code, the group and the catalog position never change). */
    void updateDefinition(UUID id, BadgeTier tier, BadgeRuleType ruleType, String ruleParams, Integer rewardPoints,
            String artworkKey, boolean inCollection, boolean active, String nameTr, String nameEn, String descriptionTr,
            String descriptionEn) {
        jdbc.sql("""
                UPDATE badge SET tier = :tier, rule_type = :type, rule_params = CAST(:params AS jsonb),
                       reward_points = :reward, artwork_key = :artwork, in_collection = :collection, active = :active,
                       name_tr = :nameTr, name_en = :nameEn, description_tr = :descTr, description_en = :descEn
                 WHERE id = :id""")
                .param("id", id).param("tier", tier.name()).param("type", ruleType.name()).param("params", ruleParams)
                .param("reward", rewardPoints).param("artwork", artworkKey).param("collection", inCollection)
                .param("active", active).param("nameTr", nameTr).param("nameEn", nameEn).param("descTr", descriptionTr)
                .param("descEn", descriptionEn).update();
    }

    /**
     * Adds {@code delta} to the badge counter of every user who holds the ordinary badge: what a switch of the badge in or out of
     * the active collection does (P6-01; earned badges are never revoked, the counter follows what the collection shows). The
     * rows are locked in ascending id order by one statement, the order of DATA_MODEL section 10 ("Lock order", step 4).
     */
    int adjustHolderCounts(UUID badgeId, int delta) {
        return jdbc.sql("""
                WITH holders AS (
                    SELECT s.user_id FROM user_stats s
                     WHERE s.user_id IN (SELECT e.user_id FROM earned_badge e WHERE e.badge_id = :badge AND e.month IS NULL)
                     ORDER BY s.user_id FOR UPDATE)
                UPDATE user_stats u SET badge_count = GREATEST(0, u.badge_count + :delta)
                  FROM holders WHERE u.user_id = holders.user_id""")
                .param("badge", badgeId).param("delta", delta).update();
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
