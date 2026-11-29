package com.gezgin.social;

import com.gezgin.common.graphql.TimeIdCursor;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * SQL access to {@code user_follow}, {@code follow_request}, {@code user_block} and the two follow counters of
 * {@code user_stats}. It stores and removes rows; which rows may exist and who may see them is decided by
 * {@link SocialGraph} and the {@link VisibilityPolicy}.
 *
 * <p>Locking, in this order everywhere (a deadlock needs two paths that disagree): the shared or exclusive advisory
 * lock of the social graph, then {@code user_account} rows {@code FOR NO KEY UPDATE} in ascending id order, then
 * {@code user_stats} rows in ascending id order. Check-ins take the account row and then their own stats row, which fits.
 */
@Repository
class SocialRepository {

    /** The key of the advisory lock that makes a privacy switch to public exclusive against every pair operation. */
    private static final long GRAPH_LOCK = 0x47657A67696E5F31L;

    /** The key of the advisory lock that lets one account deletion at a time correct the counters of other users. */
    private static final long ERASE_LOCK = 0x47657A67696E5F32L;

    /** One row of a people list: the other user and the time of the follow or request. */
    record Entry(UUID userId, Instant at) {}

    private final JdbcClient jdbc;

    SocialRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    // ---- locks ----------------------------------------------------------------------------

    /** Shared: pair operations run together and wait only for a switch to public. */
    void lockGraphShared() {
        jdbc.sql("SELECT pg_advisory_xact_lock_shared(:key)").param("key", GRAPH_LOCK).query().singleValue();
    }

    /** Exclusive: waits for every running pair operation and keeps new ones out until commit. */
    void lockGraphExclusive() {
        jdbc.sql("SELECT pg_advisory_xact_lock(:key)").param("key", GRAPH_LOCK).query().singleValue();
    }

    /**
     * Exclusive among account deletions only: two deletions of users who follow each other touch the same follow rows
     * and the same counters, and PostgreSQL does not guarantee one lock order across their several statements, so they
     * run one after the other. Taken before the deleting account's own row lock (the first thing a deletion does), so a
     * deletion that waits for it holds nothing.
     */
    void lockAccountDeletions() {
        jdbc.sql("SELECT pg_advisory_xact_lock(:key)").param("key", ERASE_LOCK).query().singleValue();
    }

    /** Locks the accounts in ascending id order and returns the ids that still exist (a deleted one is missing). */
    List<UUID> lockAccounts(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT id FROM user_account WHERE id IN (:ids) ORDER BY id FOR NO KEY UPDATE")
                .param("ids", ids).query(UUID.class).list();
    }

    /** Locks the stats rows in ascending id order. */
    void lockStats(Collection<UUID> ids) {
        if (!ids.isEmpty()) {
            jdbc.sql("SELECT user_id FROM user_stats WHERE user_id IN (:ids) ORDER BY user_id FOR UPDATE")
                    .param("ids", ids).query(UUID.class).list();
        }
    }

    /** Adds the deltas to the two counters of one user. The caller locked the row (or accepts the row lock of the update). */
    void adjustCounters(UUID userId, int followersDelta, int followingDelta) {
        jdbc.sql("""
                UPDATE user_stats SET follower_count = follower_count + :followers,
                                      following_count = following_count + :following
                WHERE user_id = :id
                """).param("id", userId).param("followers", followersDelta).param("following", followingDelta).update();
    }

    // ---- follows --------------------------------------------------------------------------

    /** Inserts the follow; false when it exists already (the primary key decides, BR-22.2). */
    boolean insertFollow(UUID followerId, UUID followeeId, Instant at) {
        return jdbc.sql("""
                INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (:follower, :followee, :at)
                ON CONFLICT DO NOTHING
                """).param("follower", followerId).param("followee", followeeId).param("at", utc(at)).update() == 1;
    }

    /** Deletes the follow; true when there was one. */
    boolean deleteFollow(UUID followerId, UUID followeeId) {
        return jdbc.sql("DELETE FROM user_follow WHERE follower_id = :follower AND followee_id = :followee")
                .param("follower", followerId).param("followee", followeeId).update() == 1;
    }

    boolean followExists(UUID followerId, UUID followeeId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM user_follow WHERE follower_id = :follower AND followee_id = :followee)")
                .param("follower", followerId).param("followee", followeeId).query(Boolean.class).single();
    }

    /** Deletes every follow between two users in both directions and returns the removed (follower, followee) pairs. */
    List<UUID[]> deleteFollowsBetween(UUID a, UUID b) {
        List<UUID[]> removed = new ArrayList<>();
        jdbc.sql("""
                DELETE FROM user_follow
                WHERE (follower_id = :a AND followee_id = :b) OR (follower_id = :b AND followee_id = :a)
                RETURNING follower_id, followee_id
                """).param("a", a).param("b", b)
                .query((rs, n) -> removed.add(new UUID[] {rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)}))
                .list();
        return removed;
    }

    // ---- requests -------------------------------------------------------------------------

    boolean insertRequest(UUID requesterId, UUID targetId, Instant at) {
        return jdbc.sql("""
                INSERT INTO follow_request (requester_id, target_id, created_at) VALUES (:requester, :target, :at)
                ON CONFLICT DO NOTHING
                """).param("requester", requesterId).param("target", targetId).param("at", utc(at)).update() == 1;
    }

    boolean deleteRequest(UUID requesterId, UUID targetId) {
        return jdbc.sql("DELETE FROM follow_request WHERE requester_id = :requester AND target_id = :target")
                .param("requester", requesterId).param("target", targetId).update() == 1;
    }

    /** Deletes the requests between two users in both directions. */
    int deleteRequestsBetween(UUID a, UUID b) {
        return jdbc.sql("""
                DELETE FROM follow_request
                WHERE (requester_id = :a AND target_id = :b) OR (requester_id = :b AND target_id = :a)
                """).param("a", a).param("b", b).update();
    }

    /** The requesters of the pending requests to a user, in ascending id order. */
    List<UUID> requesters(UUID targetId) {
        return jdbc.sql("SELECT requester_id FROM follow_request WHERE target_id = :target ORDER BY requester_id")
                .param("target", targetId).query(UUID.class).list();
    }

    /** Deletes all pending requests to a user and returns the requesters in ascending id order. */
    List<UUID> deleteRequestsTo(UUID targetId) {
        List<UUID> removed = new ArrayList<>(jdbc.sql("DELETE FROM follow_request WHERE target_id = :target RETURNING requester_id")
                .param("target", targetId).query(UUID.class).list());
        removed.sort(UUID::compareTo);
        return removed;
    }

    // ---- blocks ---------------------------------------------------------------------------

    boolean insertBlock(UUID blockerId, UUID blockedId, Instant at) {
        return jdbc.sql("""
                INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (:blocker, :blocked, :at)
                ON CONFLICT DO NOTHING
                """).param("blocker", blockerId).param("blocked", blockedId).param("at", utc(at)).update() == 1;
    }

    boolean deleteBlock(UUID blockerId, UUID blockedId) {
        return jdbc.sql("DELETE FROM user_block WHERE blocker_id = :blocker AND blocked_id = :blocked")
                .param("blocker", blockerId).param("blocked", blockedId).update() == 1;
    }

    // ---- lists ----------------------------------------------------------------------------

    /**
     * One page of the followers of {@code userId} (when {@code followers}) or of the users {@code userId} follows,
     * newest follow first, leaving out the users the viewer must not see (BR-12.9, BR-12.10) with the policy's predicate.
     */
    List<Entry> followList(UUID viewerId, UUID userId, boolean followers, TimeIdCursor after, int limit) {
        String other = followers ? "follower_id" : "followee_id";
        String own = followers ? "followee_id" : "follower_id";
        return entries(viewerId, "user_follow", other, own, userId, after, limit);
    }

    /** One page of the pending requests addressed to {@code targetId}, newest first. */
    List<Entry> requestList(UUID viewerId, UUID targetId, TimeIdCursor after, int limit) {
        return entries(viewerId, "follow_request", "requester_id", "target_id", targetId, after, limit);
    }

    /** How many requests {@link #requestList} lists in all. */
    int requestCount(UUID viewerId, UUID targetId) {
        return jdbc.sql("SELECT count(*) FROM follow_request r WHERE r.target_id = :user AND "
                        + VisibilityPolicy.foundSql("r.requester_id"))
                .param("user", targetId).param("viewer", viewerId).query(Integer.class).single();
    }

    /** One page of the users {@code blockerId} blocked, newest block first, without those who blocked the blocker. */
    List<Entry> blockList(UUID blockerId, TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT b.blocked_id AS other, b.created_at FROM user_block b WHERE b.blocker_id = :viewer AND ")
                .append(VisibilityPolicy.blockListSql("b.blocked_id"));
        if (after != null) {
            sql.append(" AND (b.created_at, b.blocked_id) < (:afterAt, :afterId)");
        }
        sql.append(" ORDER BY b.created_at DESC, b.blocked_id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("viewer", blockerId).param("limit", limit);
        if (after != null) {
            spec = spec.param("afterAt", utc(after.time())).param("afterId", after.id());
        }
        return spec.query((rs, n) -> new Entry(rs.getObject("other", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant())).list();
    }

    /** Basic identity of a user for the blocked list. */
    record Identity(UUID id, String username, String firstName, String lastName, UUID avatarMediaId) {}

    /** Basic identity of the users of one blocked-list page, which the caller already took from {@link #blockList}. */
    List<Identity> identities(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT a.id, a.username, p.first_name, p.last_name, p.avatar_media_id
                FROM user_account a JOIN user_profile p ON p.user_id = a.id
                WHERE a.id IN (:ids)
                """).param("ids", userIds)
                .query((rs, n) -> new Identity(rs.getObject("id", UUID.class), rs.getString("username"),
                        rs.getString("first_name"), rs.getString("last_name"), rs.getObject("avatar_media_id", UUID.class)))
                .list();
    }

    private List<Entry> entries(UUID viewerId, String table, String otherColumn, String ownColumn, UUID ownId,
            TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT t.%1$s AS other, t.created_at FROM %2$s t WHERE t.%3$s = :user AND "
                .formatted(otherColumn, table, ownColumn)).append(VisibilityPolicy.foundSql("t." + otherColumn));
        if (after != null) {
            sql.append(" AND (t.created_at, t.%s) < (:afterAt, :afterId)".formatted(otherColumn));
        }
        sql.append(" ORDER BY t.created_at DESC, t.%s DESC LIMIT :limit".formatted(otherColumn));
        StatementSpec spec = jdbc.sql(sql.toString()).param("user", ownId).param("viewer", viewerId).param("limit", limit);
        if (after != null) {
            spec = spec.param("afterAt", utc(after.time())).param("afterId", after.id());
        }
        return spec.query((rs, n) -> new Entry(rs.getObject("other", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant())).list();
    }

    // ---- account deletion -----------------------------------------------------------------

    /** The users who follow {@code userId} and the users {@code userId} follows, for counter correction. */
    List<UUID> followersOf(UUID userId) {
        return jdbc.sql("SELECT follower_id FROM user_follow WHERE followee_id = :id ORDER BY follower_id")
                .param("id", userId).query(UUID.class).list();
    }

    List<UUID> followeesOf(UUID userId) {
        return jdbc.sql("SELECT followee_id FROM user_follow WHERE follower_id = :id ORDER BY followee_id")
                .param("id", userId).query(UUID.class).list();
    }

    /** Deletes every follow, request and block that involves the user. */
    void deleteAllOf(UUID userId) {
        jdbc.sql("DELETE FROM user_follow WHERE follower_id = :id OR followee_id = :id").param("id", userId).update();
        jdbc.sql("DELETE FROM follow_request WHERE requester_id = :id OR target_id = :id").param("id", userId).update();
        jdbc.sql("DELETE FROM user_block WHERE blocker_id = :id OR blocked_id = :id").param("id", userId).update();
    }
}
