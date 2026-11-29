package com.gezgin.gamification;

import com.gezgin.gamification.GamificationViews.LeaderboardAudience;
import com.gezgin.gamification.GamificationViews.LeaderboardPeriod;
import com.gezgin.social.VisibilityPolicy;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * The ranking queries of the live leaderboards (BR-10). Every ranking is the same statement over one of two sources, ordered by
 * the one rule of BR-10.4 (points descending, the earlier time the score was reached, the lower user id) and restricted to the
 * users the viewer can see through the SQL predicate of the single visibility policy ({@link VisibilityPolicy#foundSql}, BR-12.8):
 * suspended, unverified and blocked users (either direction) never match, so ranks are dense over what the viewer can see.
 *
 * <p>Index use (DATA_MODEL section 10 "Leaderboards and the monthly close"): the global page walks
 * {@code ix_user_monthly_points_rank} or {@code ix_user_stats_rank} in ranking order from the cursor and stops after the page; the
 * viewer's rank is a count of the rows ahead of the viewer's own position on the same index; the friends views drive from the
 * viewer's follow rows (primary key of the follow table) and look each friend up by primary key.
 */
@Repository
class LeaderboardRepository {

    /** A ranked user: the points in the period and the time they were reached (the tie-break). */
    record Row(UUID userId, int points, Instant changedAt) {}

    /** The keyset position of a row. */
    record Position(int points, Instant changedAt, UUID userId) {}

    /** The table a period reads, and its three ranking columns. */
    private enum Source {
        MONTH("user_monthly_points s", "s.points", "s.last_changed_at",
                "s.month = CAST(:month AS CHAR(7)) AND s.points > 0"),
        ALL_TIME("user_stats s", "s.total_points", "COALESCE(s.points_last_changed_at, to_timestamp(0))",
                "s.total_points > 0");

        final String table;
        final String points;
        final String changedAt;
        final String where;

        Source(String table, String points, String changedAt, String where) {
            this.table = table;
            this.points = points;
            this.changedAt = changedAt;
            this.where = where;
        }

        static Source of(LeaderboardPeriod period) {
            return period == LeaderboardPeriod.THIS_MONTH ? MONTH : ALL_TIME;
        }
    }

    private final JdbcClient jdbc;

    LeaderboardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** The rows in play: everything, or the viewer's friends (the approved followees and the viewer, BR-10.2) joined by primary key. */
    private static String from(Source source, LeaderboardAudience audience) {
        if (audience == LeaderboardAudience.GLOBAL) {
            return source.table;
        }
        return "(SELECT CAST(:viewer AS uuid) AS uid UNION SELECT f.followee_id FROM user_follow f WHERE f.follower_id = :viewer) fr"
                + " JOIN " + source.table + " ON s.user_id = fr.uid";
    }

    private static String visibleAndRanked(Source source) {
        return source.where + " AND " + VisibilityPolicy.foundSql("s.user_id");
    }

    private static StatementSpec bind(StatementSpec spec, UUID viewerId, String month) {
        StatementSpec bound = spec.param("viewer", viewerId);
        return month == null ? bound : bound.param("month", month);
    }

    /** The statement of {@link #page}; named parameters: viewer, month (THIS_MONTH), limit, and cp, ct, cid with a cursor. Also read by the plan test. */
    static String pageSql(LeaderboardAudience audience, LeaderboardPeriod period, boolean withCursor) {
        Source source = Source.of(period);
        // Points descending, then (time, id) ascending: a row comes after the cursor with fewer points, or with the same points
        // and a later (time, id). "points <= :cp" is redundant and lets the planner start the index scan at the cursor.
        String keyset = !withCursor ? "" : " AND " + source.points + " <= :cp AND (" + source.points + " < :cp OR ("
                + source.points + " = :cp AND (" + source.changedAt + ", s.user_id) > (:ct, :cid)))";
        return "SELECT s.user_id AS user_id, " + source.points + " AS pts, " + source.changedAt + " AS changed_at FROM "
                + from(source, audience) + " WHERE " + visibleAndRanked(source) + keyset + " ORDER BY " + source.points
                + " DESC, " + source.changedAt + ", s.user_id LIMIT :limit";
    }

    /** The statement of {@link #countAhead}; named parameters: viewer, month (THIS_MONTH), p, t, id. Also read by the plan test. */
    static String countAheadSql(LeaderboardAudience audience, LeaderboardPeriod period) {
        Source source = Source.of(period);
        return "SELECT count(*) FROM " + from(source, audience) + " WHERE " + visibleAndRanked(source) + " AND (" + source.points
                + " > :p OR (" + source.points + " = :p AND (" + source.changedAt + ", s.user_id) < (:t, :id)))";
    }

    /**
     * The next {@code limit} rows after {@code after} (the first rows when null) in ranking order.
     *
     * @param month {@code YYYY-MM} for {@code THIS_MONTH}, ignored otherwise
     */
    List<Row> page(UUID viewerId, LeaderboardAudience audience, LeaderboardPeriod period, String month, Position after,
            int limit) {
        StatementSpec spec = bind(jdbc.sql(pageSql(audience, period, after != null)), viewerId,
                period == LeaderboardPeriod.THIS_MONTH ? month : null).param("limit", limit);
        if (after != null) {
            spec = spec.param("cp", after.points()).param("ct", utc(after.changedAt())).param("cid", after.userId());
        }
        return spec.query((rs, n) -> new Row(rs.getObject("user_id", UUID.class), rs.getInt("pts"),
                rs.getObject("changed_at", OffsetDateTime.class).toInstant())).list();
    }

    /** The viewer's own points and time in the period; empty when the viewer has no points (unranked, BR-10.3). */
    Optional<Row> own(UUID viewerId, LeaderboardPeriod period, String month) {
        Source source = Source.of(period);
        return bind(jdbc.sql("SELECT s.user_id AS user_id, " + source.points + " AS pts, " + source.changedAt
                + " AS changed_at FROM " + source.table + " WHERE s.user_id = :viewer AND " + source.where), viewerId, month)
                .query((rs, n) -> new Row(rs.getObject("user_id", UUID.class), rs.getInt("pts"),
                        rs.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    /** How many users the viewer can see rank ahead of {@code position}: the viewer's rank is this plus one (BR-10.5). */
    long countAhead(UUID viewerId, LeaderboardAudience audience, LeaderboardPeriod period, String month, Position position) {
        return bind(jdbc.sql(countAheadSql(audience, period)), viewerId, period == LeaderboardPeriod.THIS_MONTH ? month : null)
                .param("p", position.points()).param("t", utc(position.changedAt())).param("id", position.userId())
                .query(Long.class).single();
    }
}
