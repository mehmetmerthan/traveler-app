package com.gezgin.checkin;

import com.gezgin.common.graphql.TimeIdCursor;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of check-ins (ADM-6, ADM-8): the removal of a check-in or a photo, the list of flagged check-ins and the
 * check-in counts of the usage statistics. Removal is not a second implementation: it runs the owner's delete and the owner's
 * photo removal ({@code CheckInService}), so every effect of BR-6 (the visit and the counters, the reversal of points, the
 * challenge recount, badges kept, files deleted after the commit) is the same. The caller (the admin module) checks the role and
 * writes the audit row.
 */
@Service
public class CheckInModeration {

    /** A flagged check-in (BR-3.9, BR-3.10) as the moderator sees it. */
    public record FlaggedCheckIn(UUID id, UUID userId, String username, UUID placeId, String placeName, String caption,
            String flag, boolean scoringEligible, Instant createdAt) {}

    /** A page of flagged check-ins. */
    public record FlaggedPage(List<FlaggedCheckIn> rows, boolean hasNext) {}

    /** The check-in figures of the usage statistics. */
    public record CheckInCounts(long total, long inPeriod) {}

    private final CheckInService service;
    private final JdbcClient jdbc;

    CheckInModeration(CheckInService service, JdbcClient jdbc) {
        this.service = service;
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Deletes the check-in as its owner's delete would; false when it was already deleted. */
    @Transactional
    public boolean removeCheckIn(UUID checkInId) {
        return service.removeAsModerator(checkInId);
    }

    /** Removes a photo (its media id) from its check-in; false when it was already gone. */
    @Transactional
    public boolean removePhoto(UUID photoId) {
        return service.removePhotoAsModerator(photoId);
    }

    /**
     * The check-ins with a moderation flag that still exist, newest first, through {@code ix_checkin_flagged}. The flag is set
     * by the check-in pipeline (implausible travel, mocked location) and never read by a user.
     */
    @Transactional(readOnly = true)
    public FlaggedPage flagged(TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT c.id, c.user_id, a.username, c.place_id, p.name AS place_name, c.caption, c.moderation_flag,
                       c.scoring_eligible, c.created_at
                  FROM checkin c JOIN user_account a ON a.id = c.user_id JOIN place p ON p.id = c.place_id
                 WHERE c.moderation_flag IS NOT NULL AND c.deleted_at IS NULL""");
        if (after != null) {
            sql.append(" AND (c.created_at, c.id) < (:afterTime, :afterId)");
        }
        sql.append(" ORDER BY c.created_at DESC, c.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("limit", limit + 1);
        if (after != null) {
            spec = spec.param("afterTime", utc(after.time())).param("afterId", after.id());
        }
        List<FlaggedCheckIn> rows = new ArrayList<>(spec.query((rs, n) -> new FlaggedCheckIn(
                rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("username"),
                rs.getObject("place_id", UUID.class), rs.getString("place_name"), rs.getString("caption"),
                rs.getString("moderation_flag"), rs.getBoolean("scoring_eligible"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant())).list());
        boolean hasNext = rows.size() > limit;
        return new FlaggedPage(hasNext ? rows.subList(0, limit) : rows, hasNext);
    }

    /** The check-ins that exist, in total and created in {@code [from, to)} (both through {@code ix_checkin_created}). */
    @Transactional(readOnly = true)
    public CheckInCounts counts(Instant from, Instant to) {
        return jdbc.sql("""
                SELECT count(*) AS total, count(*) FILTER (WHERE created_at >= :from AND created_at < :to) AS in_period
                  FROM checkin WHERE deleted_at IS NULL""")
                .param("from", utc(from)).param("to", utc(to))
                .query((rs, n) -> new CheckInCounts(rs.getLong("total"), rs.getLong("in_period"))).single();
    }
}
