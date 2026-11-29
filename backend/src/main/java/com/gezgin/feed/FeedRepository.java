package com.gezgin.feed;

import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.social.VisibilityPolicy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * SQL access to {@code checkin_like} and {@code comment}. Every statement is parameterized. The counters on {@code checkin}
 * are changed through the check-in module, never here. The lists filter with the policy's SQL predicates, so a page is
 * exact whatever lies hidden in between.
 */
@Repository
class FeedRepository {

    /** One like: who and when. */
    record LikeRow(UUID userId, Instant createdAt) {}

    /** One comment as stored. */
    record CommentRow(UUID id, UUID checkInId, UUID authorId, String body, Instant createdAt, Instant deletedAt) {

        boolean deleted() {
            return deletedAt != null;
        }
    }

    /** A live comment with the owner of its check-in. */
    record CommentOwnerRow(CommentRow comment, UUID ownerId) {}

    /** The check-in of an erased comment and whether it was still counted (not soft-deleted). */
    record ErasedComment(UUID checkInId, boolean counted) {}

    private static final String COMMENT_COLUMNS = "m.id, m.checkin_id, m.author_id, m.body, m.created_at, m.deleted_at";

    private static final RowMapper<CommentRow> COMMENT = (rs, n) -> new CommentRow(
            rs.getObject("id", UUID.class),
            rs.getObject("checkin_id", UUID.class),
            rs.getObject("author_id", UUID.class),
            rs.getString("body"),
            instant(rs, "created_at"),
            instant(rs, "deleted_at"));

    private final JdbcClient jdbc;

    FeedRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    // ---- likes ------------------------------------------------------------------------------

    /** Inserts the like; false when it exists already (the primary key decides, BR-14.1). */
    boolean insertLike(UUID userId, UUID checkInId, Instant at) {
        return jdbc.sql("""
                INSERT INTO checkin_like (user_id, checkin_id, created_at) VALUES (:user, :checkin, :at)
                ON CONFLICT DO NOTHING
                """).param("user", userId).param("checkin", checkInId).param("at", utc(at)).update() == 1;
    }

    /** Deletes the like; true when there was one. */
    boolean deleteLike(UUID userId, UUID checkInId) {
        return jdbc.sql("DELETE FROM checkin_like WHERE user_id = :user AND checkin_id = :checkin")
                .param("user", userId).param("checkin", checkInId).update() == 1;
    }

    /**
     * One page of the likers of a check-in, most recent like first ({@code created_at desc, user_id desc}), strictly after
     * the cursor, without the users who do not exist for the viewer (blocked either way, suspended, unverified).
     */
    List<LikeRow> likers(UUID viewerId, UUID checkInId, TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT l.user_id, l.created_at FROM checkin_like l WHERE l.checkin_id = :checkin AND ")
                .append(VisibilityPolicy.foundSql("l.user_id"));
        if (after != null) {
            sql.append(" AND (l.created_at, l.user_id) < (:afterAt, :afterId)");
        }
        sql.append(" ORDER BY l.created_at DESC, l.user_id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("checkin", checkInId).param("viewer", viewerId)
                .param("limit", limit);
        if (after != null) {
            spec = spec.param("afterAt", utc(after.time())).param("afterId", after.id());
        }
        return spec.query((rs, n) -> new LikeRow(rs.getObject("user_id", UUID.class), instant(rs, "created_at"))).list();
    }

    // ---- comments ---------------------------------------------------------------------------

    /** The live comments with these ids and the owners of their check-ins. */
    List<CommentOwnerRow> liveCommentsWithOwner(java.util.Collection<UUID> ids) {
        return jdbc.sql("SELECT " + COMMENT_COLUMNS + ", c.user_id AS owner_id FROM comment m JOIN checkin c ON c.id = m.checkin_id"
                + " WHERE m.id IN (:ids) AND m.deleted_at IS NULL AND c.deleted_at IS NULL").param("ids", ids)
                .query((rs, n) -> new CommentOwnerRow(COMMENT.mapRow(rs, n), rs.getObject("owner_id", UUID.class))).list();
    }

    void insertComment(UUID id, UUID checkInId, UUID authorId, String body, Instant at) {
        jdbc.sql("INSERT INTO comment (id, checkin_id, author_id, body, created_at) VALUES (:id, :checkin, :author, :body, :at)")
                .param("id", id).param("checkin", checkInId).param("author", authorId).param("body", body)
                .param("at", utc(at)).update();
    }

    Optional<CommentRow> findComment(UUID id) {
        return jdbc.sql("SELECT " + COMMENT_COLUMNS + " FROM comment m WHERE m.id = :id").param("id", id)
                .query(COMMENT).optional();
    }

    /** Marks the comment deleted; true when it was live. The caller holds the check-in lock. */
    boolean softDeleteComment(UUID id, Instant at) {
        return jdbc.sql("UPDATE comment SET deleted_at = :at WHERE id = :id AND deleted_at IS NULL")
                .param("at", utc(at)).param("id", id).update() == 1;
    }

    /**
     * One page of the live comments of a check-in, oldest first ({@code created_at, id}), strictly after the cursor, without
     * the authors who do not exist for the viewer.
     */
    List<CommentRow> comments(UUID viewerId, UUID checkInId, TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COMMENT_COLUMNS
                + " FROM comment m WHERE m.checkin_id = :checkin AND m.deleted_at IS NULL AND ")
                .append(VisibilityPolicy.foundSql("m.author_id"));
        if (after != null) {
            sql.append(" AND (m.created_at, m.id) > (:afterAt, :afterId)");
        }
        sql.append(" ORDER BY m.created_at, m.id LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("checkin", checkInId).param("viewer", viewerId)
                .param("limit", limit);
        if (after != null) {
            spec = spec.param("afterAt", utc(after.time())).param("afterId", after.id());
        }
        return spec.query(COMMENT).list();
    }

    /** Creation times of the author's comments (live or deleted: deleting does not reset the limit) after {@code since}, oldest first. */
    List<Instant> commentTimesSince(UUID authorId, Instant since) {
        return jdbc.sql("SELECT created_at FROM comment WHERE author_id = :author AND created_at > :since ORDER BY created_at, id")
                .param("author", authorId).param("since", utc(since)).query((rs, n) -> instant(rs, "created_at")).list();
    }

    /** Whether the author has a live comment with exactly this text on this check-in created after {@code since}. */
    boolean duplicateSince(UUID authorId, UUID checkInId, String body, Instant since) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM comment WHERE author_id = :author AND checkin_id = :checkin AND body = :body
                               AND deleted_at IS NULL AND created_at > :since)
                """).param("author", authorId).param("checkin", checkInId).param("body", body).param("since", utc(since))
                .query(Boolean.class).single();
    }

    // ---- account deletion -------------------------------------------------------------------

    /** The check-ins on which the user has a like or a live comment. */
    List<UUID> checkInsTouchedBy(UUID userId) {
        return jdbc.sql("""
                SELECT checkin_id FROM checkin_like WHERE user_id = :user
                UNION
                SELECT checkin_id FROM comment WHERE author_id = :user AND deleted_at IS NULL
                """).param("user", userId).query(UUID.class).list();
    }

    /** Deletes every like of the user; returns the check-in of each deleted row. */
    List<UUID> deleteLikesOf(UUID userId) {
        return jdbc.sql("DELETE FROM checkin_like WHERE user_id = :user RETURNING checkin_id")
                .param("user", userId).query(UUID.class).list();
    }

    /** Deletes every comment of the user, live or not; returns the check-in of each deleted row and whether it was counted. */
    List<ErasedComment> deleteCommentsOf(UUID userId) {
        return jdbc.sql("DELETE FROM comment WHERE author_id = :user RETURNING checkin_id, deleted_at IS NULL AS counted")
                .param("user", userId)
                .query((rs, n) -> new ErasedComment(rs.getObject("checkin_id", UUID.class), rs.getBoolean("counted")))
                .list();
    }

    /** An exclusive lock among account deletions that touch other users' counters (taken before any row lock). */
    void lockAccountDeletions() {
        jdbc.sql("SELECT pg_advisory_xact_lock(:key)").param("key", ERASE_LOCK).query().singleValue();
    }

    private static final long ERASE_LOCK = 0x47657A67696E5F33L;
}
