package com.gezgin.moderation;

import com.gezgin.moderation.ReportTypes.ReportReason;
import com.gezgin.moderation.ReportTypes.ReportTargetType;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL access to {@code report}. The rules (who may report what, the limit) are in {@link ReportService}. */
@Repository
class ReportRepository {

    private final JdbcClient jdbc;

    ReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /**
     * Locks the reporter's account row ({@code FOR NO KEY UPDATE}, DATA_MODEL section 10 step 3) so one reporter's reports run
     * one after the other: the limit and the one-open-report rule then see every earlier report. False when the account is gone.
     */
    boolean lockReporter(UUID reporterId) {
        return jdbc.sql("SELECT id FROM user_account WHERE id = :id FOR NO KEY UPDATE").param("id", reporterId)
                .query(UUID.class).optional().isPresent();
    }

    /** The id of the OPEN report of the reporter on the target. */
    Optional<UUID> findOpen(UUID reporterId, ReportTargetType type, UUID targetId) {
        return jdbc.sql("""
                SELECT id FROM report WHERE reporter_id = :reporter AND target_type = :type AND target_id = :target
                  AND status = 'OPEN'""")
                .param("reporter", reporterId).param("type", type.name()).param("target", targetId)
                .query(UUID.class).optional();
    }

    /** Inserts an OPEN report; empty when the unique index found one already (a concurrent request won). */
    Optional<UUID> insert(UUID reporterId, UUID subjectUserId, ReportTargetType type, UUID targetId, ReportReason reason,
            String note, Instant at) {
        UUID id = UUID.randomUUID();
        return jdbc.sql("""
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, note, status, created_at)
                VALUES (:id, :reporter, :subject, :type, :target, :reason, :note, 'OPEN', :at)
                ON CONFLICT (reporter_id, target_type, target_id) WHERE status = 'OPEN' DO NOTHING
                RETURNING id""")
                .param("id", id).param("reporter", reporterId).param("subject", subjectUserId).param("type", type.name())
                .param("target", targetId).param("reason", reason.name()).param("note", note).param("at", utc(at))
                .query(UUID.class).optional();
    }

    /** How many reports the reporter filed since the instant. */
    int countSince(UUID reporterId, Instant since) {
        return jdbc.sql("SELECT count(*) FROM report WHERE reporter_id = :reporter AND created_at > :since")
                .param("reporter", reporterId).param("since", utc(since)).query(Integer.class).single();
    }

    /** The time of the report that, once it leaves the window, brings the count below the limit: the {@code skip}-th oldest. */
    Optional<Instant> nthOldestSince(UUID reporterId, Instant since, int skip) {
        return jdbc.sql("""
                SELECT created_at FROM report WHERE reporter_id = :reporter AND created_at > :since
                ORDER BY created_at, id OFFSET :skip LIMIT 1""")
                .param("reporter", reporterId).param("since", utc(since)).param("skip", skip)
                .query((rs, n) -> rs.getObject("created_at", OffsetDateTime.class).toInstant()).optional();
    }

    /** Account deletion: the reports the user filed and the reports about the user's content (DATA_MODEL section 9). */
    void eraseOf(UUID userId) {
        jdbc.sql("DELETE FROM report WHERE reporter_id = :id OR subject_user_id = :id").param("id", userId).update();
    }
}
