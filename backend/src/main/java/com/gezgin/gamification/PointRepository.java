package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL access to the ledger, the monthly totals and the point total of {@code user_stats}. Every statement is parameterized. */
@Repository
class PointRepository {

    /** A positive ledger row and whether it has been reversed. */
    record Award(UUID id, PointReason reason, int amount, String month, String sourceId, boolean reversed) {}

    /** A row of the history with what the page needs to label it. */
    record HistoryRow(
            UUID id,
            int amount,
            PointReason reason,
            PointSourceType sourceType,
            String sourceId,
            String month,
            Instant createdAt,
            PointReason reversedReason,
            PointSourceType reversedSourceType,
            String reversedSourceId) {}

    private static final RowMapper<Award> AWARD = (rs, n) -> new Award(
            rs.getObject("id", UUID.class),
            PointReason.valueOf(rs.getString("reason")),
            rs.getInt("amount"),
            rs.getString("month"),
            rs.getString("source_id"),
            rs.getBoolean("reversed"));

    private static final String AWARD_COLUMNS = """
            t.id, t.reason, t.amount, t.month, t.source_id,
            EXISTS (SELECT 1 FROM point_transaction r WHERE r.reverses_id = t.id) AS reversed""";

    private final JdbcClient jdbc;

    PointRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /**
     * Locks the account row ({@code FOR NO KEY UPDATE}, which waits for an account deletion) and then the statistics row
     * ({@code FOR UPDATE}) of the user, the serialization point of everything that changes the
     * points of one user. The check-in pipeline already holds it; a job that awards takes it here before it inserts a ledger
     * row, which keeps the lock order of DATA_MODEL section 10 (account, then statistics; a job that inserted first and
     * locked afterwards could deadlock with an account deletion, which holds the account row and then wants the statistics row).
     *
     * @return false when the account is gone
     */
    boolean lockStats(UUID userId) {
        boolean account = jdbc.sql("SELECT id FROM user_account WHERE id = :id FOR NO KEY UPDATE")
                .param("id", userId).query(UUID.class).optional().isPresent();
        return account && jdbc.sql("SELECT user_id FROM user_stats WHERE user_id = :id FOR UPDATE")
                .param("id", userId).query(UUID.class).optional().isPresent();
    }

    /** Inserts a ledger row; false when the idempotency key (BR-4.3) already exists. */
    boolean insert(UUID id, UUID userId, int amount, PointReason reason, PointSourceType sourceType, String sourceId,
            String month, String affectsMonth, UUID reversesId, Instant createdAt) {
        return jdbc.sql("""
                INSERT INTO point_transaction (id, user_id, amount, reason, source_type, source_id, month, affects_month,
                                               reverses_id, created_at)
                VALUES (:id, :user, :amount, :reason, :type, :sourceId, :month, :affects, :reverses, :at)
                ON CONFLICT ON CONSTRAINT uq_point_transaction_source DO NOTHING
                """)
                .param("id", id).param("user", userId).param("amount", amount).param("reason", reason.name())
                .param("type", sourceType.name()).param("sourceId", sourceId).param("month", month)
                .param("affects", affectsMonth).param("reverses", reversesId).param("at", utc(createdAt))
                .update() == 1;
    }

    /** Adds {@code delta} to the total and stamps the tie-break time (BR-4.7, BR-10.4). */
    void addToTotal(UUID userId, int delta, Instant at) {
        jdbc.sql("""
                UPDATE user_stats SET total_points = total_points + :delta, points_last_changed_at = GREATEST(COALESCE(points_last_changed_at, :at), :at)
                WHERE user_id = :user
                """).param("delta", delta).param("at", utc(at)).param("user", userId).update();
    }

    /** Adds an award to the monthly total of {@code month}, creating the row. */
    void addToMonth(UUID userId, String month, int amount, Instant at) {
        jdbc.sql("""
                INSERT INTO user_monthly_points (user_id, month, points, last_changed_at)
                VALUES (:user, :month, :amount, :at)
                ON CONFLICT (user_id, month) DO UPDATE
                    SET points = user_monthly_points.points + EXCLUDED.points,
                        last_changed_at = GREATEST(user_monthly_points.last_changed_at, EXCLUDED.last_changed_at)
                """).param("user", userId).param("month", month).param("amount", amount).param("at", utc(at)).update();
    }

    /**
     * Locks the monthly row of (user, month) until the end of the transaction. A finalizing close locks the same rows, so
     * after this returns the month's state is settled for this transaction (BR-6.4).
     *
     * @return false when the user has no row for the month
     */
    boolean lockMonth(UUID userId, String month) {
        return jdbc.sql("SELECT 1 FROM user_monthly_points WHERE user_id = :user AND month = :month FOR UPDATE")
                .param("user", userId).param("month", month).query(Integer.class).optional().isPresent();
    }

    /** The first key of the advisory lock that gates the awards of a month against its close (the second is the month's hash). */
    static final int MONTH_GATE = 0x4C42_0001;

    /**
     * Takes the shared month gate: an award for {@code month} holds it until its transaction ends, and the monthly close takes it
     * exclusively, so a close waits for the awards in flight and an award waits for a close in flight (D-076 contract, DATA_MODEL
     * section 10 "Leaderboards and the monthly close"). Taken after the statistics row lock, so it sits in the monthly tier of the lock order.
     */
    void lockMonthGate(String month) {
        jdbc.sql("SELECT pg_advisory_xact_lock_shared(:ns, hashtext(CAST(:month AS text)))").param("ns", MONTH_GATE)
                .param("month", month).query().singleValue();
    }

    /** Whether the month is finalized. A separate statement after {@link #lockMonth} or {@link #lockMonthGate}, so it sees what the close committed. */
    boolean isClosed(String month) {
        return Boolean.TRUE.equals(jdbc.sql("SELECT EXISTS (SELECT 1 FROM monthly_close WHERE month = :month)")
                .param("month", month).query(Boolean.class).single());
    }

    /** Takes {@code amount} off a monthly total whose row {@link #lockMonth} locked and whose month is open. */
    void reduceMonth(UUID userId, String month, int amount, Instant at) {
        jdbc.sql("""
                UPDATE user_monthly_points SET points = points - :amount,
                       last_changed_at = GREATEST(last_changed_at, :at)
                WHERE user_id = :user AND month = :month
                """).param("amount", amount).param("at", utc(at)).param("user", userId).param("month", month).update();
    }

    /** The positive rows whose source is this check-in and that nothing has reversed yet. */
    List<Award> liveAwardsOfCheckIn(UUID userId, UUID checkInId) {
        return jdbc.sql("SELECT " + AWARD_COLUMNS + """

                  FROM point_transaction t
                 WHERE t.user_id = :user AND t.source_type = 'CHECKIN' AND t.source_id = :source AND t.amount > 0
                   AND NOT EXISTS (SELECT 1 FROM point_transaction r WHERE r.reverses_id = t.id)
                """).param("user", userId).param("source", checkInId.toString()).query(AWARD).list();
    }

    /**
     * The latest award of a first-visit pair (the highest generation). A source id is {@code <generation>:<key>}; the key
     * is compared as text after the first colon, so a key that contains colons or digits cannot be confused.
     */
    Optional<Award> latestPairAward(UUID userId, PointReason reason, PointSourceType type, String key) {
        return jdbc.sql("SELECT " + AWARD_COLUMNS + """

                  FROM point_transaction t
                 WHERE t.user_id = :user AND t.reason = :reason AND t.source_type = :type
                   AND substring(t.source_id FROM position(':' IN t.source_id) + 1) = :key
                 ORDER BY split_part(t.source_id, ':', 1)::int DESC
                 LIMIT 1
                """).param("user", userId).param("reason", reason.name()).param("type", type.name()).param("key", key)
                .query(AWARD).optional();
    }

    /** One page of the history, newest first; {@code after} is the position of the last row of the previous page. */
    List<HistoryRow> history(UUID userId, Instant afterTime, UUID afterId, int limit) {
        String cursor = afterTime == null ? "" : " AND (t.created_at, t.id) < (:afterTime, :afterId)";
        JdbcClient.StatementSpec spec = jdbc.sql("""
                SELECT t.id, t.amount, t.reason, t.source_type, t.source_id, t.month, t.created_at,
                       o.reason AS o_reason, o.source_type AS o_source_type, o.source_id AS o_source_id
                  FROM point_transaction t LEFT JOIN point_transaction o ON o.id = t.reverses_id
                 WHERE t.user_id = :user""" + cursor + """

                 ORDER BY t.created_at DESC, t.id DESC
                 LIMIT :limit
                """).param("user", userId).param("limit", limit);
        if (afterTime != null) {
            spec = spec.param("afterTime", utc(afterTime)).param("afterId", afterId);
        }
        return spec.query((rs, n) -> new HistoryRow(
                rs.getObject("id", UUID.class),
                rs.getInt("amount"),
                PointReason.valueOf(rs.getString("reason")),
                PointSourceType.valueOf(rs.getString("source_type")),
                rs.getString("source_id"),
                rs.getString("month"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getString("o_reason") == null ? null : PointReason.valueOf(rs.getString("o_reason")),
                rs.getString("o_source_type") == null ? null : PointSourceType.valueOf(rs.getString("o_source_type")),
                rs.getString("o_source_id"))).list();
    }

    /** The viewer's total points; 0 when the row is missing. */
    long totalPoints(UUID userId) {
        return jdbc.sql("SELECT total_points FROM user_stats WHERE user_id = :user").param("user", userId)
                .query(Long.class).optional().orElse(0L);
    }

    long monthlyPoints(UUID userId, String month) {
        return jdbc.sql("SELECT points FROM user_monthly_points WHERE user_id = :user AND month = :month")
                .param("user", userId).param("month", month).query(Long.class).optional().orElse(0L);
    }

    /** Account deletion: removes the ledger and the monthly totals of the user. */
    void deleteAllOf(UUID userId) {
        lockStats(userId);
        jdbc.sql("DELETE FROM point_transaction WHERE user_id = :user").param("user", userId).update();
        jdbc.sql("DELETE FROM user_monthly_points WHERE user_id = :user").param("user", userId).update();
    }
}
