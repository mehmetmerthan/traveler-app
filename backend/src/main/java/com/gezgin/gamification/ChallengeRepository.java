package com.gezgin.gamification;

import com.gezgin.gamification.GamificationViews.ChallengeRuleType;
import com.gezgin.place.PlaceCategoryCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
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
 * SQL access to {@code challenge_template}, {@code challenge}, {@code user_challenge}, the challenge counter of
 * {@code user_stats} and the counts the rule types need (BR-9.3: scoring-eligible, non-deleted check-ins created inside the
 * window). Every statement is parameterized. A definition whose parameters cannot be read is logged by code and left out, so one
 * bad row written by an admin can never stop every check-in.
 */
@Repository
class ChallengeRepository {

    private static final Logger LOG = LoggerFactory.getLogger(ChallengeRepository.class);

    /** A row of {@code challenge_template}. */
    record TemplateRow(UUID id, String code, ChallengeRule rule, int rewardPoints, UUID rewardBadgeId, String nameTr,
            String nameEn) {}

    /** A row of {@code user_challenge}. */
    record UserRow(UUID challengeId, int progress, int target, boolean completed, Instant completedAt) {}

    /** An instance with the user's row (null when the user has none yet). */
    record Listed(ChallengeDefinition challenge, UserRow row) {}

    private static final String COLUMNS = """
            c.id, c.template_id, c.period_key, c.title_tr, c.title_en, c.rule_type, c.target, c.rule_params::text AS rule_params,
            c.reward_points, c.reward_badge_id, c.starts_at, c.ends_at""";

    private static final String WITH_USER_COLUMNS = COLUMNS + ", u.progress AS u_progress, u.target AS u_target,"
            + " u.status AS u_status, u.completed_at AS u_completed_at";

    /** The BR-1.3 city of a place row aliased {@code alias}: the province in Turkey, otherwise the country and the first-level area. */
    private static String city(String alias) {
        return "CASE WHEN " + alias + ".country_code = 'TR' THEN " + alias + ".province_code"
                + " WHEN btrim(coalesce(" + alias + ".admin_area, '')) <> '' THEN " + alias + ".country_code || ':' || lower(btrim("
                + alias + ".admin_area)) END";
    }

    /** Scoring-eligible check-ins of the user that still exist and were created in the window (BR-9.3). */
    private static final String IN_WINDOW = " c.user_id = :user AND c.deleted_at IS NULL AND c.scoring_eligible"
            + " AND c.created_at >= :from AND c.created_at < :to";

    private final JdbcClient jdbc;

    ChallengeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    // ---- templates and instances -----------------------------------------------------------------

    private static ChallengeDefinition definition(ResultSet rs) throws SQLException {
        String id = rs.getString("id");
        ChallengeRule rule;
        try {
            rule = ChallengeRule.parse(ChallengeRuleType.valueOf(rs.getString("rule_type")), rs.getInt("target"),
                    rs.getString("rule_params"));
        } catch (IllegalArgumentException e) {
            LOG.warn("Challenge {} is ignored: {}", id, e.getMessage());
            return null;
        }
        return new ChallengeDefinition(rs.getObject("id", UUID.class), rs.getObject("template_id", UUID.class),
                rs.getString("period_key"), rs.getString("title_tr"), rs.getString("title_en"), rule,
                rs.getInt("reward_points"), rs.getObject("reward_badge_id", UUID.class), instant(rs, "starts_at"),
                instant(rs, "ends_at"));
    }

    private static UserRow userRow(ResultSet rs, UUID challengeId) throws SQLException {
        String status = rs.getString("u_status");
        if (status == null) {
            return null;
        }
        return new UserRow(challengeId, rs.getInt("u_progress"), rs.getInt("u_target"), "COMPLETED".equals(status),
                instant(rs, "u_completed_at"));
    }

    private static Listed listed(ResultSet rs, int n) throws SQLException {
        ChallengeDefinition definition = definition(rs);
        return definition == null ? null : new Listed(definition, userRow(rs, definition.id()));
    }

    /** The active templates that recur monthly, in code order (BR-9.1). */
    List<TemplateRow> activeMonthlyTemplates() {
        return jdbc.sql("""
                SELECT id, code, rule_type, target, rule_params::text AS rule_params, reward_points, reward_badge_id, name_tr,
                       name_en
                  FROM challenge_template WHERE active AND recurrence = 'MONTHLY' ORDER BY code""")
                .query((rs, n) -> {
                    try {
                        ChallengeRule rule = ChallengeRule.parse(ChallengeRuleType.valueOf(rs.getString("rule_type")),
                                rs.getInt("target"), rs.getString("rule_params"));
                        return new TemplateRow(rs.getObject("id", UUID.class), rs.getString("code"), rule,
                                rs.getInt("reward_points"), rs.getObject("reward_badge_id", UUID.class),
                                rs.getString("name_tr"), rs.getString("name_en"));
                    } catch (IllegalArgumentException e) {
                        LOG.warn("Challenge template {} is ignored: {}", rs.getString("code"), e.getMessage());
                        return null;
                    }
                }).list().stream().filter(Objects::nonNull).toList();
    }

    /** Whether an active monthly template has no instance whose window contains {@code at} (the job has not run yet). */
    boolean hasTemplateWithoutRunningInstance(Instant at) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM challenge_template t
                                WHERE t.active AND t.recurrence = 'MONTHLY'
                                  AND NOT EXISTS (SELECT 1 FROM challenge c WHERE c.template_id = t.id
                                                   AND c.starts_at <= :at AND c.ends_at > :at))""")
                .param("at", utc(at)).query(Boolean.class).single();
    }

    /** The latest month {@code YYYY-MM} the template has an instance for, if any. */
    Optional<String> latestPeriod(UUID templateId) {
        return jdbc.sql("SELECT max(period_key) FROM challenge WHERE template_id = :template")
                .param("template", templateId).query(String.class).optional();
    }

    /**
     * Inserts the instance of a template and month; false when it already exists (BR-9.1, BR-22.5: the unique key
     * {@code (template, period)} makes the generation idempotent and safe when two jobs race).
     */
    boolean insertInstance(UUID id, TemplateRow template, String periodKey, String titleTr, String titleEn,
            Instant startsAt, Instant endsAt, Instant createdAt) {
        return jdbc.sql("""
                INSERT INTO challenge (id, template_id, period_key, title_tr, title_en, rule_type, target, rule_params,
                                       reward_points, reward_badge_id, starts_at, ends_at, created_at)
                SELECT :id, t.id, :period, :titleTr, :titleEn, t.rule_type, t.target, t.rule_params, t.reward_points,
                       t.reward_badge_id, :starts, :ends, :created
                  FROM challenge_template t WHERE t.id = :template
                ON CONFLICT ON CONSTRAINT uq_challenge_template_period DO NOTHING
                """).param("id", id).param("template", template.id()).param("period", periodKey)
                .param("titleTr", titleTr).param("titleEn", titleEn).param("starts", utc(startsAt))
                .param("ends", utc(endsAt)).param("created", utc(createdAt)).update() == 1;
    }

    /** The instances whose window contains {@code at}, soonest end first (the check-in path). */
    List<ChallengeDefinition> running(Instant at) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM challenge c WHERE c.starts_at <= :at AND c.ends_at > :at"
                + " ORDER BY c.ends_at, c.id").param("at", utc(at)).query((rs, n) -> definition(rs)).list().stream()
                .filter(Objects::nonNull).toList();
    }

    /** The instances with these ids, running or not (a result or notification still names its challenge). */
    Map<UUID, ChallengeDefinition> findAll(Collection<UUID> ids) {
        Map<UUID, ChallengeDefinition> result = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            jdbc.sql("SELECT " + COLUMNS + " FROM challenge c WHERE c.id IN (:ids)").param("ids", new ArrayList<>(ids))
                    .query((rs, n) -> definition(rs)).list().stream().filter(Objects::nonNull)
                    .forEach(d -> result.put(d.id(), d));
        }
        return result;
    }

    // ---- the admin API (P6-01) -----------------------------------------------------------------

    /** A template as the admin API shows it; the parameters are the stored JSON text. */
    record AdminTemplate(UUID id, String code, String ruleType, int target, String ruleParams, int rewardPoints,
            UUID rewardBadgeId, String recurrence, boolean active, String nameTr, String nameEn, Instant createdAt) {}

    /** An instance as the admin API shows it, with the number of users who have progress and of those who completed it. */
    record AdminInstance(UUID id, UUID templateId, String templateCode, String periodKey, String titleTr, String titleEn,
            String ruleType, int target, String ruleParams, int rewardPoints, UUID rewardBadgeId, Instant startsAt,
            Instant endsAt, Instant createdAt, long participants, long completions) {}

    private static final String TEMPLATE_COLUMNS = """
            t.id, t.code, t.rule_type, t.target, t.rule_params::text AS rule_params, t.reward_points, t.reward_badge_id,
            t.recurrence, t.active, t.name_tr, t.name_en, t.created_at""";

    private static AdminTemplate adminTemplate(ResultSet rs, int n) throws SQLException {
        return new AdminTemplate(rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("rule_type"),
                rs.getInt("target"), rs.getString("rule_params"), rs.getInt("reward_points"),
                rs.getObject("reward_badge_id", UUID.class), rs.getString("recurrence"), rs.getBoolean("active"),
                rs.getString("name_tr"), rs.getString("name_en"), instant(rs, "created_at"));
    }

    List<AdminTemplate> adminTemplates() {
        return jdbc.sql("SELECT " + TEMPLATE_COLUMNS + " FROM challenge_template t ORDER BY t.code")
                .query(ChallengeRepository::adminTemplate).list();
    }

    Optional<AdminTemplate> adminTemplate(UUID id) {
        return jdbc.sql("SELECT " + TEMPLATE_COLUMNS + " FROM challenge_template t WHERE t.id = :id").param("id", id)
                .query(ChallengeRepository::adminTemplate).optional();
    }

    /** Locks the template row, so two edits of one template and the generation for it run one after the other. */
    Optional<AdminTemplate> lockTemplate(UUID id) {
        return jdbc.sql("SELECT " + TEMPLATE_COLUMNS + " FROM challenge_template t WHERE t.id = :id FOR UPDATE")
                .param("id", id).query(ChallengeRepository::adminTemplate).optional();
    }

    boolean templateCodeExists(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM challenge_template WHERE code = :code)").param("code", code)
                .query(Boolean.class).single();
    }

    void insertTemplate(UUID id, String code, ChallengeRuleType type, int target, String ruleParams, int rewardPoints,
            UUID rewardBadgeId, String recurrence, boolean active, String nameTr, String nameEn, Instant at) {
        jdbc.sql("""
                INSERT INTO challenge_template (id, code, rule_type, target, rule_params, reward_points, reward_badge_id,
                                                recurrence, active, name_tr, name_en, created_at)
                VALUES (:id, :code, :type, :target, CAST(:params AS jsonb), :reward, :badge, :recurrence, :active, :nameTr,
                        :nameEn, :at)""")
                .param("id", id).param("code", code).param("type", type.name()).param("target", target)
                .param("params", ruleParams).param("reward", rewardPoints).param("badge", rewardBadgeId)
                .param("recurrence", recurrence).param("active", active).param("nameTr", nameTr).param("nameEn", nameEn)
                .param("at", utc(at)).update();
    }

    void updateTemplate(UUID id, ChallengeRuleType type, int target, String ruleParams, int rewardPoints,
            UUID rewardBadgeId, String recurrence, boolean active, String nameTr, String nameEn) {
        jdbc.sql("""
                UPDATE challenge_template SET rule_type = :type, target = :target, rule_params = CAST(:params AS jsonb),
                       reward_points = :reward, reward_badge_id = :badge, recurrence = :recurrence, active = :active,
                       name_tr = :nameTr, name_en = :nameEn
                 WHERE id = :id""")
                .param("id", id).param("type", type.name()).param("target", target).param("params", ruleParams)
                .param("reward", rewardPoints).param("badge", rewardBadgeId).param("recurrence", recurrence)
                .param("active", active).param("nameTr", nameTr).param("nameEn", nameEn).update();
    }

    /** Whether the badge is an ordinary active badge, the only kind a challenge can reward (BadgeEngine.grantReward). */
    boolean isGrantableBadge(UUID badgeId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM badge WHERE id = :id AND active AND badge_group <> 'MONTHLY')")
                .param("id", badgeId).query(Boolean.class).single();
    }

    /**
     * Inserts a one-off instance of a template: no period key, the window given, and the same snapshot of the rule and the
     * reward that a monthly instance takes (BR-9.1). Nothing guards it by the unique key (a null period never conflicts).
     */
    boolean insertOneOff(UUID id, UUID templateId, String titleTr, String titleEn, Instant startsAt, Instant endsAt,
            Instant createdAt) {
        return jdbc.sql("""
                INSERT INTO challenge (id, template_id, period_key, title_tr, title_en, rule_type, target, rule_params,
                                       reward_points, reward_badge_id, starts_at, ends_at, created_at)
                SELECT :id, t.id, NULL, :titleTr, :titleEn, t.rule_type, t.target, t.rule_params, t.reward_points,
                       t.reward_badge_id, :starts, :ends, :created
                  FROM challenge_template t WHERE t.id = :template""")
                .param("id", id).param("template", templateId).param("titleTr", titleTr).param("titleEn", titleEn)
                .param("starts", utc(startsAt)).param("ends", utc(endsAt)).param("created", utc(createdAt)).update() == 1;
    }

    private static final String INSTANCE_SELECT = """
            SELECT c.id, c.template_id, t.code AS template_code, c.period_key, c.title_tr, c.title_en, c.rule_type, c.target,
                   c.rule_params::text AS rule_params, c.reward_points, c.reward_badge_id, c.starts_at, c.ends_at,
                   c.created_at,
                   (SELECT count(*) FROM user_challenge u WHERE u.challenge_id = c.id) AS participants,
                   (SELECT count(*) FROM user_challenge u WHERE u.challenge_id = c.id AND u.status = 'COMPLETED') AS completions
              FROM challenge c JOIN challenge_template t ON t.id = c.template_id""";

    private static AdminInstance adminInstance(ResultSet rs, int n) throws SQLException {
        return new AdminInstance(rs.getObject("id", UUID.class), rs.getObject("template_id", UUID.class),
                rs.getString("template_code"), rs.getString("period_key"), rs.getString("title_tr"),
                rs.getString("title_en"), rs.getString("rule_type"), rs.getInt("target"), rs.getString("rule_params"),
                rs.getInt("reward_points"), rs.getObject("reward_badge_id", UUID.class), instant(rs, "starts_at"),
                instant(rs, "ends_at"), instant(rs, "created_at"), rs.getLong("participants"),
                rs.getLong("completions"));
    }

    Optional<AdminInstance> adminInstance(UUID id) {
        return jdbc.sql(INSTANCE_SELECT + " WHERE c.id = :id").param("id", id)
                .query(ChallengeRepository::adminInstance).optional();
    }

    /** The instances, latest start first, of one template when given; keyset on (start, id). */
    List<AdminInstance> adminInstances(UUID templateId, Instant afterTime, UUID afterId, int limit) {
        StringBuilder sql = new StringBuilder(INSTANCE_SELECT).append(" WHERE TRUE");
        if (templateId != null) {
            sql.append(" AND c.template_id = :template");
        }
        if (afterTime != null) {
            sql.append(" AND (c.starts_at, c.id) < (:afterTime, :afterId)");
        }
        sql.append(" ORDER BY c.starts_at DESC, c.id DESC LIMIT :limit");
        JdbcClient.StatementSpec spec = jdbc.sql(sql.toString()).param("limit", limit);
        if (templateId != null) {
            spec = spec.param("template", templateId);
        }
        if (afterTime != null) {
            spec = spec.param("afterTime", utc(afterTime)).param("afterId", afterId);
        }
        return spec.query(ChallengeRepository::adminInstance).list();
    }

    // ---- the progress of a user ----------------------------------------------------------------

    /** The user's rows for these instances by instance id. */
    Map<UUID, UserRow> userRows(UUID userId, Collection<UUID> challengeIds) {
        Map<UUID, UserRow> result = new LinkedHashMap<>();
        if (!challengeIds.isEmpty()) {
            jdbc.sql("""
                    SELECT challenge_id, progress AS u_progress, target AS u_target, status AS u_status,
                           completed_at AS u_completed_at
                      FROM user_challenge WHERE user_id = :user AND challenge_id IN (:ids)""")
                    .param("user", userId).param("ids", new ArrayList<>(challengeIds))
                    .query((rs, n) -> userRow(rs, rs.getObject("challenge_id", UUID.class))).list()
                    .forEach(row -> result.put(row.challengeId(), row));
        }
        return result;
    }

    /** The user's uncompleted rows of the instances running at {@code at}, with their instances (BR-6.6). */
    List<Listed> incompleteRunning(UUID userId, Instant at) {
        return jdbc.sql("SELECT " + WITH_USER_COLUMNS + """

                  FROM user_challenge u JOIN challenge c ON c.id = u.challenge_id
                 WHERE u.user_id = :user AND u.status = 'ACTIVE' AND c.starts_at <= :at AND c.ends_at > :at
                 ORDER BY c.ends_at, c.id""").param("user", userId).param("at", utc(at))
                .query(ChallengeRepository::listed).list().stream().filter(Objects::nonNull).toList();
    }

    /** Creates or updates the progress of an uncompleted row; a completed row is never touched (BR-9.4). */
    void saveProgress(UUID userId, UUID challengeId, int progress, int target, Instant at) {
        jdbc.sql("""
                INSERT INTO user_challenge (user_id, challenge_id, progress, target, status, created_at, updated_at)
                VALUES (:user, :challenge, :progress, :target, 'ACTIVE', :at, :at)
                ON CONFLICT (user_id, challenge_id) DO UPDATE
                   SET progress = EXCLUDED.progress, target = EXCLUDED.target, updated_at = EXCLUDED.updated_at
                 WHERE user_challenge.status = 'ACTIVE'
                """).param("user", userId).param("challenge", challengeId).param("progress", progress)
                .param("target", target).param("at", utc(at)).update();
    }

    /**
     * Completes the row, creating it when the user has none: the one transition ACTIVE to COMPLETED (BR-9.4). Exactly one
     * caller gets {@code true}; a row that is already completed is left alone and answers {@code false}.
     */
    boolean complete(UUID userId, UUID challengeId, int target, Instant at) {
        return jdbc.sql("""
                INSERT INTO user_challenge (user_id, challenge_id, progress, target, status, completed_at, created_at, updated_at)
                VALUES (:user, :challenge, :target, :target, 'COMPLETED', :at, :at, :at)
                ON CONFLICT (user_id, challenge_id) DO UPDATE
                   SET progress = EXCLUDED.progress, target = EXCLUDED.target, status = 'COMPLETED', completed_at = EXCLUDED.completed_at,
                       updated_at = EXCLUDED.updated_at
                 WHERE user_challenge.status = 'ACTIVE'
                """).param("user", userId).param("challenge", challengeId).param("target", target)
                .param("at", utc(at)).update() == 1;
    }

    /** Counts a completed challenge in {@code user_stats} ({@code challenge_completed_count}); the caller holds the statistics lock. */
    void incrementCompleted(UUID userId) {
        jdbc.sql("UPDATE user_stats SET challenge_completed_count = challenge_completed_count + 1 WHERE user_id = :user")
                .param("user", userId).update();
    }

    /** Account deletion: the user's progress rows. */
    void deleteOf(UUID userId) {
        jdbc.sql("DELETE FROM user_challenge WHERE user_id = :user").param("user", userId).update();
    }

    // ---- the lists (BR-9.6) ----------------------------------------------------------------------

    /** The account join gives the creation time: a user did not take part in an instance that ended before the account existed. */
    private static final String JOIN_USER = " FROM challenge c LEFT JOIN user_challenge u ON u.challenge_id = c.id"
            + " AND u.user_id = :user JOIN user_account a ON a.id = :user ";

    /** Running and not completed by the user; soonest end first, then id descending. */
    List<Listed> active(UUID userId, Instant now, Instant afterTime, UUID afterId, int limit) {
        return page(userId, now, "c.starts_at <= :now AND c.ends_at > :now AND u.status IS DISTINCT FROM 'COMPLETED'",
                afterTime == null ? "" : " AND (c.ends_at > :t OR (c.ends_at = :t AND c.id < :id))",
                "c.ends_at ASC, c.id DESC", afterTime, afterId, limit);
    }

    /** Completed by the user, most recent completion first, then id descending. */
    List<Listed> completed(UUID userId, Instant now, Instant afterTime, UUID afterId, int limit) {
        return page(userId, now, "u.status = 'COMPLETED'",
                afterTime == null ? "" : " AND (u.completed_at < :t OR (u.completed_at = :t AND c.id < :id))",
                "u.completed_at DESC, c.id DESC", afterTime, afterId, limit);
    }

    /** Ended, not completed and ended after the account was created; most recent end first, then id descending. */
    List<Listed> past(UUID userId, Instant now, Instant afterTime, UUID afterId, int limit) {
        return page(userId, now, "c.ends_at <= :now AND c.ends_at > a.created_at AND u.status IS DISTINCT FROM 'COMPLETED'",
                afterTime == null ? "" : " AND (c.ends_at < :t OR (c.ends_at = :t AND c.id < :id))",
                "c.ends_at DESC, c.id DESC", afterTime, afterId, limit);
    }

    private List<Listed> page(UUID userId, Instant now, String where, String cursor, String order, Instant afterTime,
            UUID afterId, int limit) {
        JdbcClient.StatementSpec spec = jdbc.sql("SELECT " + WITH_USER_COLUMNS + JOIN_USER + " WHERE " + where + cursor
                + " ORDER BY " + order + " LIMIT :limit").param("user", userId).param("now", utc(now))
                .param("limit", limit);
        if (afterTime != null) {
            spec = spec.param("t", utc(afterTime)).param("id", afterId);
        }
        return spec.query(ChallengeRepository::listed).list().stream().filter(Objects::nonNull).toList();
    }

    // ---- the counts of the rule types (BR-9.3) -----------------------------------------------------

    private JdbcClient.StatementSpec window(String sql, UUID userId, Instant from, Instant to) {
        return jdbc.sql(sql).param("user", userId).param("from", utc(from)).param("to", utc(to));
    }

    int totalCheckIns(UUID userId, Instant from, Instant to) {
        return window("SELECT count(*) FROM checkin c WHERE" + IN_WINDOW, userId, from, to).query(Integer.class).single();
    }

    /** Check-ins that had a photo when they were created (BR-4.8). */
    int photoCheckIns(UUID userId, Instant from, Instant to) {
        return window("SELECT count(*) FROM checkin c WHERE c.photo_count >= 1 AND" + IN_WINDOW, userId, from, to)
                .query(Integer.class).single();
    }

    /** Check-ins in the hours [fromHour, toHour) of the app time zone; the window wraps midnight when fromHour is after toHour. */
    int hourWindowCheckIns(UUID userId, Instant from, Instant to, int fromHour, int toHour, String zone) {
        String hour = "extract(hour FROM c.created_at AT TIME ZONE :zone)";
        String condition = fromHour < toHour
                ? hour + " >= :fromHour AND " + hour + " < :toHour"
                : "(" + hour + " >= :fromHour OR " + hour + " < :toHour)";
        return window("SELECT count(*) FROM checkin c WHERE " + condition + " AND" + IN_WINDOW, userId, from, to)
                .param("zone", zone).param("fromHour", fromHour).param("toHour", toHour).query(Integer.class).single();
    }

    /** Check-ins on a Saturday or Sunday of the app time zone. */
    int weekendCheckIns(UUID userId, Instant from, Instant to, String zone) {
        return window("SELECT count(*) FROM checkin c WHERE extract(isodow FROM c.created_at AT TIME ZONE :zone) IN (6, 7)"
                + " AND" + IN_WINDOW, userId, from, to).param("zone", zone).query(Integer.class).single();
    }

    /** The distinct calendar days of the app time zone with at least one check-in, ascending. */
    List<LocalDate> checkInDays(UUID userId, Instant from, Instant to, String zone) {
        return window("SELECT DISTINCT (c.created_at AT TIME ZONE :zone)::date AS day FROM checkin c WHERE" + IN_WINDOW
                + " ORDER BY day", userId, from, to).param("zone", zone)
                .query((rs, n) -> rs.getObject("day", LocalDate.class)).list();
    }

    int categoryPlaces(UUID userId, Instant from, Instant to, Collection<PlaceCategoryCode> categories) {
        return window("SELECT count(DISTINCT c.place_id) FROM checkin c JOIN place p ON p.id = c.place_id"
                + " WHERE p.category_code IN (:categories) AND" + IN_WINDOW, userId, from, to)
                .param("categories", categories.stream().map(Enum::name).toList()).query(Integer.class).single();
    }

    /** Collection badges the user earned in the window (monthly winner badges are outside the collection, BR-7.2). */
    int collectionBadges(UUID userId, Instant from, Instant to) {
        return jdbc.sql("""
                SELECT count(*) FROM earned_badge e JOIN badge b ON b.id = e.badge_id
                 WHERE e.user_id = :user AND e.month IS NULL AND b.in_collection
                   AND e.earned_at >= :from AND e.earned_at < :to""")
                .param("user", userId).param("from", utc(from)).param("to", utc(to)).query(Integer.class).single();
    }

    /**
     * Cities with a scoring-eligible check-in in the window where the user had no check-in at all (deleted ones included, so
     * deleting an old check-in never makes a city new again, BR-6.2) before the window began.
     */
    int newCities(UUID userId, Instant from, Instant to) {
        return window("SELECT count(DISTINCT k.city) FROM (SELECT " + city("p")
                + " AS city FROM checkin c JOIN place p ON p.id = c.place_id WHERE" + IN_WINDOW + ") k"
                + " WHERE k.city IS NOT NULL AND NOT EXISTS (SELECT 1 FROM checkin o JOIN place q ON q.id = o.place_id"
                + " WHERE o.user_id = :user AND o.created_at < :from AND " + city("q") + " = k.city)",
                userId, from, to).query(Integer.class).single();
    }
}
