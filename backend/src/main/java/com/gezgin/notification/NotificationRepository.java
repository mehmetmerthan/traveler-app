package com.gezgin.notification;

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
 * SQL access to {@code notification}, {@code checkin_like_notice} and {@code push_token}. Every statement is parameterized.
 * What a viewer may see is decided in one place, {@link #VISIBLE}, which the list, the single read, the unread count and
 * mark-as-read all share, so they cannot disagree (BR-15.7, D-064).
 */
@Repository
class NotificationRepository {

    /** One stored notification. */
    record NotificationRow(
            UUID id,
            UUID recipientId,
            NotificationType type,
            UUID actorId,
            UUID checkInId,
            UUID commentId,
            UUID badgeId,
            UUID challengeId,
            String month,
            Instant createdAt,
            Instant readAt) {}

    /** One stored push token. */
    record TokenRow(String token, UUID userId) {}

    private static final String COLUMNS = "n.id, n.recipient_id, n.type, n.actor_id, n.checkin_id, n.comment_id, n.badge_id,"
            + " n.challenge_id, n.month, n.created_at, n.read_at";

    /**
     * The notifications of {@code :viewer} that are shown: the actor exists for the viewer (not blocked either way, not
     * suspended), the check-in is not deleted, the comment is not deleted.
     */
    private static final String VISIBLE = "n.recipient_id = :viewer AND (n.actor_id IS NULL OR "
            + VisibilityPolicy.foundSql("n.actor_id") + ")"
            + " AND (n.checkin_id IS NULL OR EXISTS (SELECT 1 FROM checkin vc WHERE vc.id = n.checkin_id AND vc.deleted_at IS NULL))"
            + " AND (n.comment_id IS NULL OR EXISTS (SELECT 1 FROM comment vm WHERE vm.id = n.comment_id AND vm.deleted_at IS NULL))";

    private static final RowMapper<NotificationRow> ROW = (rs, n) -> new NotificationRow(
            rs.getObject("id", UUID.class),
            rs.getObject("recipient_id", UUID.class),
            NotificationType.valueOf(rs.getString("type")),
            rs.getObject("actor_id", UUID.class),
            rs.getObject("checkin_id", UUID.class),
            rs.getObject("comment_id", UUID.class),
            rs.getObject("badge_id", UUID.class),
            rs.getObject("challenge_id", UUID.class),
            rs.getString("month"),
            instant(rs, "created_at"),
            instant(rs, "read_at"));

    private final JdbcClient jdbc;

    NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    // ---- notifications ----------------------------------------------------------------------

    void insert(NotificationRow row) {
        jdbc.sql("""
                INSERT INTO notification (id, recipient_id, type, actor_id, checkin_id, comment_id, badge_id, challenge_id,
                                          month, created_at)
                VALUES (:id, :recipient, :type, :actor, :checkin, :comment, :badge, :challenge, :month, :at)
                """)
                .param("id", row.id()).param("recipient", row.recipientId()).param("type", row.type().name())
                .param("actor", row.actorId()).param("checkin", row.checkInId()).param("comment", row.commentId())
                .param("badge", row.badgeId()).param("challenge", row.challengeId()).param("month", row.month())
                .param("at", utc(row.createdAt())).update();
    }

    /** The notification whatever its visibility; for push delivery. */
    Optional<NotificationRow> find(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM notification n WHERE n.id = :id").param("id", id).query(ROW).optional();
    }

    /** The notification when it belongs to the viewer and is shown. */
    Optional<NotificationRow> findVisible(UUID viewerId, UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM notification n WHERE n.id = :id AND " + VISIBLE)
                .param("id", id).param("viewer", viewerId).query(ROW).optional();
    }

    /** One page, newest first ({@code created_at desc, id desc}), strictly after the cursor, only shown notifications. */
    List<NotificationRow> list(UUID viewerId, TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM notification n WHERE " + VISIBLE);
        if (after != null) {
            sql.append(" AND (n.created_at, n.id) < (:afterAt, :afterId)");
        }
        sql.append(" ORDER BY n.created_at DESC, n.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("viewer", viewerId).param("limit", limit);
        if (after != null) {
            spec = spec.param("afterAt", utc(after.time())).param("afterId", after.id());
        }
        return spec.query(ROW).list();
    }

    /** The unread notifications that {@link #list} would show. */
    int countUnread(UUID viewerId) {
        return jdbc.sql("SELECT count(*) FROM notification n WHERE n.read_at IS NULL AND " + VISIBLE)
                .param("viewer", viewerId).query(Integer.class).single();
    }

    /** Sets {@code read_at} once; an already read notification keeps its time. */
    void markRead(UUID id, Instant at) {
        jdbc.sql("UPDATE notification SET read_at = :at WHERE id = :id AND read_at IS NULL")
                .param("at", utc(at)).param("id", id).update();
    }

    void markAllRead(UUID recipientId, Instant at) {
        jdbc.sql("UPDATE notification SET read_at = :at WHERE recipient_id = :recipient AND read_at IS NULL")
                .param("at", utc(at)).param("recipient", recipientId).update();
    }

    /** Whether the recipient already has an unread notification of this type from this actor about no check-in. */
    boolean hasUnreadFromActor(UUID recipientId, NotificationType type, UUID actorId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM notification
                               WHERE recipient_id = :recipient AND type = :type AND actor_id = :actor AND read_at IS NULL)
                """).param("recipient", recipientId).param("type", type.name()).param("actor", actorId)
                .query(Boolean.class).single();
    }

    /** BR-14.2: removes the unread like notification of this liker on this check-in. */
    int deleteUnreadLike(UUID recipientId, UUID actorId, UUID checkInId) {
        return jdbc.sql("""
                DELETE FROM notification
                WHERE recipient_id = :recipient AND type = 'CHECKIN_LIKED' AND actor_id = :actor AND checkin_id = :checkin
                  AND read_at IS NULL
                """).param("recipient", recipientId).param("actor", actorId).param("checkin", checkInId).update();
    }

    /**
     * BR-14.2: records that the like of this user on this check-in notifies now, unless it already did at or after
     * {@code notNewerThan}. One atomic statement: true when the caller may create the notification.
     */
    boolean claimLikeNotice(UUID checkInId, UUID likerId, Instant at, Instant notNewerThan) {
        return jdbc.sql("""
                INSERT INTO checkin_like_notice (checkin_id, liker_id, notified_at) VALUES (:checkin, :liker, :at)
                ON CONFLICT (checkin_id, liker_id) DO UPDATE SET notified_at = EXCLUDED.notified_at
                WHERE checkin_like_notice.notified_at <= :cutoff
                """).param("checkin", checkInId).param("liker", likerId).param("at", utc(at))
                .param("cutoff", utc(notNewerThan)).update() == 1;
    }

    /** Account deletion: every notification the user received or caused, and the like memory of the user. */
    void eraseUser(UUID userId) {
        jdbc.sql("DELETE FROM notification WHERE recipient_id = :user OR actor_id = :user").param("user", userId).update();
        jdbc.sql("DELETE FROM checkin_like_notice WHERE liker_id = :user").param("user", userId).update();
        jdbc.sql("DELETE FROM push_token WHERE user_id = :user").param("user", userId).update();
    }

    private static final String SAVEPOINT = "notification_event";

    /** Starts a savepoint in the caller's transaction: what follows can be undone alone (the listeners of the events). */
    void savepoint() {
        jdbc.sql("SAVEPOINT " + SAVEPOINT).update();
    }

    void releaseSavepoint() {
        jdbc.sql("RELEASE SAVEPOINT " + SAVEPOINT).update();
    }

    /** Undoes everything since {@link #savepoint}, also after a failed statement aborted the transaction. */
    void rollbackToSavepoint() {
        jdbc.sql("ROLLBACK TO SAVEPOINT " + SAVEPOINT).update();
        jdbc.sql("RELEASE SAVEPOINT " + SAVEPOINT).update();
    }

    // ---- push tokens ------------------------------------------------------------------------

    /** Stores the token for the user; a token held by another account moves (the token is the key). */
    void upsertToken(String token, UUID userId, String platform, UUID familyId, Instant now) {
        jdbc.sql("""
                INSERT INTO push_token (token, user_id, platform, session_family_id, created_at, updated_at)
                VALUES (:token, :user, :platform, :family, :now, :now)
                ON CONFLICT (token) DO UPDATE SET user_id = EXCLUDED.user_id, platform = EXCLUDED.platform,
                    session_family_id = EXCLUDED.session_family_id, updated_at = EXCLUDED.updated_at
                """).param("token", token).param("user", userId).param("platform", platform).param("family", familyId)
                .param("now", utc(now)).update();
    }

    /** Removes the token when it is the user's; another user's token and an unknown one are left alone. */
    void deleteToken(String token, UUID userId) {
        jdbc.sql("DELETE FROM push_token WHERE token = :token AND user_id = :user").param("token", token)
                .param("user", userId).update();
    }

    List<String> tokensOf(UUID userId) {
        return jdbc.sql("SELECT token FROM push_token WHERE user_id = :user ORDER BY created_at, token")
                .param("user", userId).query(String.class).list();
    }

    void deleteTokensOfFamily(UUID familyId) {
        jdbc.sql("DELETE FROM push_token WHERE session_family_id = :family").param("family", familyId).update();
    }

    /** Removes the tokens of the user's sessions except the family that stays signed in (all of them when it is null). */
    void deleteTokensOfUserExcept(UUID userId, UUID keepFamily) {
        if (keepFamily == null) {
            jdbc.sql("DELETE FROM push_token WHERE user_id = :user").param("user", userId).update();
            return;
        }
        jdbc.sql("DELETE FROM push_token WHERE user_id = :user AND (session_family_id IS NULL OR session_family_id <> :keep)")
                .param("user", userId).param("keep", keepFamily).update();
    }
}
