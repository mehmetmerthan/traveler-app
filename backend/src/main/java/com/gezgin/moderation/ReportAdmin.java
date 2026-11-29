package com.gezgin.moderation;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.moderation.ReportTypes.ReportReason;
import com.gezgin.moderation.ReportTypes.ReportStatus;
import com.gezgin.moderation.ReportTypes.ReportTargetType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of reports and feedback (BR-20.2, BR-20.3, BR-20.5, ADM-6). The list is read through
 * {@code ix_report_status_created} (a status, newest first). A resolution sets {@code status}, {@code resolved_by} and
 * {@code resolved_at} in one statement, as {@code ck_report_resolution} requires. The caller (the admin module) checks the role and
 * writes the audit row.
 */
@Service
public class ReportAdmin {

    /** What a report points at, as an administrator sees it. */
    public record TargetSummary(boolean exists, boolean deleted, String description) {}

    /** A report as the admin API shows it. */
    public record ReportRow(UUID id, UUID reporterId, String reporterUsername, UUID subjectUserId, String subjectUsername,
            ReportTargetType targetType, UUID targetId, ReportReason reason, String note, ReportStatus status,
            UUID resolvedBy, Instant resolvedAt, String resolutionNote, Instant createdAt, TargetSummary target) {}

    /** A page of reports. */
    public record ReportPage(List<ReportRow> rows, boolean hasNext) {}

    /** A feedback message (BR-20.5). */
    public record FeedbackRow(UUID id, UUID userId, String username, String body, String appVersion, Instant createdAt) {}

    /** A page of feedback. */
    public record FeedbackPage(List<FeedbackRow> rows, boolean hasNext) {}

    /** The longest resolution note. */
    public static final int MAX_NOTE = 500;
    private static final int EXCERPT = 160;

    private static final String SELECT = """
            SELECT r.id, r.reporter_id, ru.username AS reporter_username, r.subject_user_id, su.username AS subject_username,
                   r.target_type, r.target_id, r.reason, r.note, r.status, r.resolved_by, r.resolved_at, r.resolution_note,
                   r.created_at,
                   CASE r.target_type
                       WHEN 'USER' THEN tu.id IS NOT NULL
                       WHEN 'CHECKIN' THEN tc.id IS NOT NULL
                       WHEN 'COMMENT' THEN tm.id IS NOT NULL
                       ELSE tpc.id IS NOT NULL END AS target_exists,
                   CASE r.target_type
                       WHEN 'CHECKIN' THEN tc.deleted_at IS NOT NULL
                       WHEN 'COMMENT' THEN tm.deleted_at IS NOT NULL OR tmc.deleted_at IS NOT NULL
                       WHEN 'PHOTO' THEN tpc.deleted_at IS NOT NULL
                       ELSE FALSE END AS target_deleted,
                   CASE r.target_type
                       WHEN 'USER' THEN tu.username
                       WHEN 'CHECKIN' THEN concat_ws(': ', tcp.name, left(tc.caption, %1$d))
                       WHEN 'COMMENT' THEN left(tm.body, %1$d)
                       ELSE tpcp.name END AS target_text
              FROM report r
              JOIN user_account ru ON ru.id = r.reporter_id
              JOIN user_account su ON su.id = r.subject_user_id
              LEFT JOIN user_account tu ON r.target_type = 'USER' AND tu.id = r.target_id
              LEFT JOIN checkin tc ON r.target_type = 'CHECKIN' AND tc.id = r.target_id
              LEFT JOIN place tcp ON tcp.id = tc.place_id
              LEFT JOIN comment tm ON r.target_type = 'COMMENT' AND tm.id = r.target_id
              LEFT JOIN checkin tmc ON tmc.id = tm.checkin_id
              LEFT JOIN checkin_photo tph ON r.target_type = 'PHOTO' AND tph.media_id = r.target_id
              LEFT JOIN checkin tpc ON tpc.id = tph.checkin_id
              LEFT JOIN place tpcp ON tpcp.id = tpc.place_id
            """.formatted(EXCERPT);

    private final JdbcClient jdbc;
    private final Clock clock;

    ReportAdmin(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static ReportRow row(ResultSet rs, int n) throws SQLException {
        return new ReportRow(rs.getObject("id", UUID.class), rs.getObject("reporter_id", UUID.class),
                rs.getString("reporter_username"), rs.getObject("subject_user_id", UUID.class),
                rs.getString("subject_username"), ReportTargetType.valueOf(rs.getString("target_type")),
                rs.getObject("target_id", UUID.class), ReportReason.valueOf(rs.getString("reason")), rs.getString("note"),
                ReportStatus.valueOf(rs.getString("status")), rs.getObject("resolved_by", UUID.class),
                instant(rs, "resolved_at"), rs.getString("resolution_note"), instant(rs, "created_at"),
                new TargetSummary(rs.getBoolean("target_exists"), rs.getBoolean("target_deleted"),
                        rs.getString("target_text")));
    }

    /**
     * The reports in a state, newest first, optionally of one target type: {@code status = ? ORDER BY created_at DESC, id DESC},
     * which is {@code ix_report_status_created}.
     */
    @Transactional(readOnly = true)
    public ReportPage list(ReportStatus status, ReportTargetType targetType, TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE r.status = :status");
        if (targetType != null) {
            sql.append(" AND r.target_type = :type");
        }
        if (after != null) {
            sql.append(" AND (r.created_at, r.id) < (:afterTime, :afterId)");
        }
        sql.append(" ORDER BY r.created_at DESC, r.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("status", status.name()).param("limit", limit + 1);
        if (targetType != null) {
            spec = spec.param("type", targetType.name());
        }
        if (after != null) {
            spec = spec.param("afterTime", utc(after.time())).param("afterId", after.id());
        }
        List<ReportRow> rows = new ArrayList<>(spec.query(ReportAdmin::row).list());
        boolean hasNext = rows.size() > limit;
        return new ReportPage(hasNext ? rows.subList(0, limit) : rows, hasNext);
    }

    /**
     * Resolves an open report as {@code ACTIONED} or {@code DISMISSED}.
     *
     * @param alsoSameTarget true resolves every open report on the same target in the same way, in one statement
     * @throws NotFoundException for an unknown report
     * @throws ValidationFailedException {@code status/NotAllowed} for OPEN, {@code note/Size}, {@code reportId/AlreadyResolved}
     */
    @Transactional
    public AdminChange<ReportRow> resolve(UUID reportId, ReportStatus status, String note, boolean alsoSameTarget,
            UUID adminId) {
        if (status == null || status == ReportStatus.OPEN) {
            throw new ValidationFailedException("status", "NotAllowed");
        }
        String text = note == null ? null : note.strip();
        if (text != null && text.codePointCount(0, text.length()) > MAX_NOTE) {
            throw new ValidationFailedException("note", "Size");
        }
        if (text != null && text.isEmpty()) {
            text = null;
        }
        ReportRow current = find(reportId).orElseThrow(() -> new NotFoundException("No such report"));
        if (current.status() != ReportStatus.OPEN) {
            throw new ValidationFailedException("reportId", "AlreadyResolved");
        }
        Instant at = clock.instant().truncatedTo(ChronoUnit.MICROS);
        int resolved;
        if (alsoSameTarget) {
            resolved = resolveOpenOn(current.targetType(), current.targetId(), status, text, adminId, at);
        } else {
            resolved = jdbc.sql("""
                    UPDATE report SET status = :status, resolved_by = :admin, resolved_at = :at, resolution_note = :note
                     WHERE id = :id AND status = 'OPEN'""")
                    .param("status", status.name()).param("admin", adminId).param("at", utc(at)).param("note", text)
                    .param("id", reportId).update();
        }
        if (resolved == 0) {
            // Another administrator resolved it between the read and the update.
            throw new ValidationFailedException("reportId", "AlreadyResolved");
        }
        ReportRow after = find(reportId).orElseThrow();
        Map<String, Object> was = new LinkedHashMap<>();
        was.put("status", ReportStatus.OPEN.name());
        Map<String, Object> now = new LinkedHashMap<>();
        now.put("status", status.name());
        now.put("hasNote", text != null);
        now.put("resolvedCount", resolved);
        return new AdminChange<>(reportId, null, was, now, after);
    }

    /**
     * Resolves every open report on a target with one statement (the target type and id through {@code ix_report_target}).
     *
     * @return the number of reports resolved
     */
    @Transactional
    public int resolveOpenOn(ReportTargetType type, UUID targetId, ReportStatus status, String note, UUID adminId,
            Instant at) {
        return jdbc.sql("""
                UPDATE report SET status = :status, resolved_by = :admin, resolved_at = :at, resolution_note = :note
                 WHERE target_type = :type AND target_id = :target AND status = 'OPEN'""")
                .param("status", status.name()).param("admin", adminId).param("at", utc(at)).param("note", note)
                .param("type", type.name()).param("target", targetId).update();
    }

    private Optional<ReportRow> find(UUID id) {
        return jdbc.sql(SELECT + " WHERE r.id = :id").param("id", id).query(ReportAdmin::row).optional();
    }

    /** The feedback messages, newest first (BR-20.5), through {@code ix_feedback_created}. */
    @Transactional(readOnly = true)
    public FeedbackPage feedback(TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT f.id, f.user_id, a.username, f.body, f.app_version, f.created_at
                  FROM feedback f JOIN user_account a ON a.id = f.user_id WHERE TRUE""");
        if (after != null) {
            sql.append(" AND (f.created_at, f.id) < (:afterTime, :afterId)");
        }
        sql.append(" ORDER BY f.created_at DESC, f.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("limit", limit + 1);
        if (after != null) {
            spec = spec.param("afterTime", utc(after.time())).param("afterId", after.id());
        }
        List<FeedbackRow> rows = new ArrayList<>(spec.query((rs, n) -> new FeedbackRow(rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class), rs.getString("username"), rs.getString("body"),
                rs.getString("app_version"), instant(rs, "created_at"))).list());
        boolean hasNext = rows.size() > limit;
        return new FeedbackPage(hasNext ? rows.subList(0, limit) : rows, hasNext);
    }
}
