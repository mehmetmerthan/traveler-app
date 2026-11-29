package com.gezgin.gamification;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL of the monthly close (BR-11) and of the archive it writes. Every statement is parameterized. The order in which the close
 * calls the locking methods is the contract of DATA_MODEL section 10 "Leaderboards and the monthly close"; this class only
 * executes the statements.
 */
@Repository
class MonthlyCloseRepository {

    /** First key of the advisory lock that lets one close run at a time (the second key is 0). */
    private static final int CLOSE_RUNS = 0x4C42_0002;

    /** A user the close treats as ranked: not suspended and verified (BR-10.7); the same accounts {@code VisibilityPolicy} shows. */
    private static final String RANKED_ACCOUNT = "EXISTS (SELECT 1 FROM user_account a WHERE a.id = m.user_id"
            + " AND a.suspended_at IS NULL AND a.email_verified_at IS NOT NULL)";

    /** One frozen row of the archive. */
    record ArchiveRow(int rank, UUID userId, int points, Instant lastChangedAt) {}

    private final JdbcClient jdbc;

    MonthlyCloseRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    // ---- the close ----------------------------------------------------------------------------

    /** Exclusive among close runs, so months are closed one after the other whatever the number of instances. */
    void lockCloseRuns() {
        jdbc.sql("SELECT pg_advisory_xact_lock(:ns, 0)").param("ns", CLOSE_RUNS).query().singleValue();
    }

    /** Exclusive month gate: waits for the awards of the month in flight and keeps new ones out until commit (see PointRepository). */
    void lockMonthGateExclusive(String month) {
        jdbc.sql("SELECT pg_advisory_xact_lock(:ns, hashtext(CAST(:month AS text)))").param("ns", PointRepository.MONTH_GATE)
                .param("month", month).query().singleValue();
    }

    boolean isClosed(String month) {
        return Boolean.TRUE.equals(jdbc.sql("SELECT EXISTS (SELECT 1 FROM monthly_close WHERE month = CAST(:month AS CHAR(7)))")
                .param("month", month).query(Boolean.class).single());
    }

    /** The earliest month that has monthly points, or empty when nothing was ever scored. */
    Optional<String> earliestMonth() {
        return jdbc.sql("SELECT min(month) FROM user_monthly_points").query(String.class).optional()
                .filter(m -> m != null && !m.isBlank()).map(String::strip);
    }

    /** The first {@code n} ranked users of the month in ranking order (BR-10.4): who will win, as far as is known before the locks. */
    List<UUID> topRanked(String month, int n) {
        return jdbc.sql("SELECT m.user_id FROM user_monthly_points m WHERE m.month = CAST(:month AS CHAR(7)) AND m.points > 0 AND "
                + RANKED_ACCOUNT + " ORDER BY m.points DESC, m.last_changed_at, m.user_id LIMIT :n")
                .param("month", month).param("n", n).query(UUID.class).list();
    }

    /**
     * Locks the account rows ({@code FOR NO KEY UPDATE}) and then the statistics rows ({@code FOR UPDATE}) of these users, each in
     * ascending id order within one statement: the order of DATA_MODEL section 10 "Lock order" (what a grant, a check-in and an
     * account deletion take). A winner badge grant takes them anyway; taking them first keeps the close from needing a statistics
     * row while it holds the month's locks.
     *
     * @return the users that still exist
     */
    List<UUID> lockAccountsAndStats(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = new ArrayList<>(userIds);
        List<UUID> accounts = jdbc.sql("SELECT id FROM user_account WHERE id IN (:ids) ORDER BY id FOR NO KEY UPDATE")
                .param("ids", ids).query(UUID.class).list();
        if (accounts.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT user_id FROM user_stats WHERE user_id IN (:ids) ORDER BY user_id FOR UPDATE")
                .param("ids", accounts).query(UUID.class).list();
    }

    /** Inserts the marker of the month; false when the month is already closed (the close does nothing, BR-11.3). */
    boolean insertMarker(String month, Instant finalizedAt) {
        return jdbc.sql("INSERT INTO monthly_close (month, finalized_at) VALUES (:month, :at) ON CONFLICT (month) DO NOTHING")
                .param("month", month).param("at", utc(finalizedAt)).update() == 1;
    }

    /**
     * Locks every monthly row with points, ascending by user id, with {@code FOR SHARE}: a reversal ({@code FOR UPDATE}) or an award
     * ({@code FOR NO KEY UPDATE}) of such a row waits for the end of this transaction, and then sees the marker. The locks are taken
     * after the sort ({@code LockRows} sits above the sort node), so in ascending order.
     *
     * @return the number of rows locked
     */
    long lockMonthRows(String month) {
        return jdbc.sql("SELECT count(*) FROM (SELECT 1 FROM user_monthly_points WHERE month = CAST(:month AS CHAR(7))"
                + " AND points > 0 ORDER BY user_id FOR SHARE) locked").param("month", month).query(Long.class).single();
    }

    /** Freezes the ranking (BR-11.2) in one statement: dense ranks 1..n in the order of BR-10.4 over the ranked users. @return n */
    int freeze(String month) {
        return jdbc.sql("""
                INSERT INTO monthly_leaderboard_entry (month, rank, user_id, points, last_changed_at)
                SELECT m.month, CAST(row_number() OVER (ORDER BY m.points DESC, m.last_changed_at, m.user_id) AS INTEGER),
                       m.user_id, m.points, m.last_changed_at
                  FROM user_monthly_points m
                 WHERE m.month = CAST(:month AS CHAR(7)) AND m.points > 0 AND\s""" + RANKED_ACCOUNT)
                .param("month", month).update();
    }

    /** The frozen rows of ranks 1 to {@code n}. */
    List<ArchiveRow> topEntries(String month, int n) {
        return jdbc.sql("SELECT rank, user_id, points, last_changed_at FROM monthly_leaderboard_entry"
                + " WHERE month = CAST(:month AS CHAR(7)) AND rank <= :n ORDER BY rank")
                .param("month", month).param("n", n).query(MonthlyCloseRepository::archiveRow).list();
    }

    /** The badge definition of an earned-badge record. */
    Optional<UUID> badgeOfEarned(UUID earnedId) {
        return jdbc.sql("SELECT badge_id FROM earned_badge WHERE id = :id").param("id", earnedId).query(UUID.class).optional();
    }

    // ---- the archive --------------------------------------------------------------------------

    /** The closed months, newest first, with the time they were finalized and their number of frozen rows. */
    record ClosedMonthRow(String month, Instant finalizedAt, int entries) {}

    List<ClosedMonthRow> closedMonths() {
        return jdbc.sql("""
                SELECT c.month, c.finalized_at, (SELECT count(*) FROM monthly_leaderboard_entry e WHERE e.month = c.month) AS entries
                  FROM monthly_close c ORDER BY c.month DESC""")
                .query((rs, n) -> new ClosedMonthRow(rs.getString("month").strip(),
                        rs.getObject("finalized_at", OffsetDateTime.class).toInstant(), rs.getInt("entries"))).list();
    }

    Optional<ClosedMonthRow> closedMonth(String month) {
        return jdbc.sql("""
                SELECT c.month, c.finalized_at, (SELECT count(*) FROM monthly_leaderboard_entry e WHERE e.month = c.month) AS entries
                  FROM monthly_close c WHERE c.month = CAST(:month AS CHAR(7))""").param("month", month)
                .query((rs, n) -> new ClosedMonthRow(rs.getString("month").strip(),
                        rs.getObject("finalized_at", OffsetDateTime.class).toInstant(), rs.getInt("entries")))
                .optional();
    }

    /** A page of frozen rows with rank greater than {@code afterRank}. */
    List<ArchiveRow> entries(String month, int afterRank, int limit) {
        return jdbc.sql("SELECT rank, user_id, points, last_changed_at FROM monthly_leaderboard_entry"
                + " WHERE month = CAST(:month AS CHAR(7)) AND rank > :after ORDER BY rank LIMIT :limit")
                .param("month", month).param("after", afterRank).param("limit", limit)
                .query(MonthlyCloseRepository::archiveRow).list();
    }

    private static ArchiveRow archiveRow(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new ArchiveRow(rs.getInt("rank"), rs.getObject("user_id", UUID.class), rs.getInt("points"),
                rs.getObject("last_changed_at", OffsetDateTime.class).toInstant());
    }

    // ---- account deletion ---------------------------------------------------------------------

    /** BR-16.11: the finalized rows of the user stay with rank and points; only the reference is cleared. */
    void clearUser(UUID userId) {
        jdbc.sql("UPDATE monthly_leaderboard_entry SET user_id = NULL WHERE user_id = :user").param("user", userId).update();
    }
}
