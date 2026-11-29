package com.gezgin.social;

import com.gezgin.social.VisibilityPolicy.BlockState;
import com.gezgin.social.VisibilityPolicy.Edge;
import com.gezgin.social.VisibilityPolicy.Reverse;
import com.gezgin.social.VisibilityPolicy.TargetFacts;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the facts the policy decides on, for many targets at once: three statements however many targets there are
 * (accounts and privacy, follow edges and requests in both directions, blocks in both directions).
 */
@Repository
class VisibilityFacts {

    private final JdbcClient jdbc;

    VisibilityFacts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Suspended, unverified and privacy flags of the targets that exist; a missing id is not in the map. */
    Map<UUID, TargetFacts> find(Collection<UUID> targetIds) {
        Map<UUID, TargetFacts> facts = new HashMap<>();
        if (targetIds.isEmpty()) {
            return facts;
        }
        jdbc.sql("""
                SELECT a.id, a.suspended_at IS NOT NULL AS suspended, a.email_verified_at IS NULL AS unverified,
                       p.is_private
                FROM user_account a JOIN user_profile p ON p.user_id = a.id
                WHERE a.id IN (:ids)
                """).param("ids", targetIds)
                .query((rs, n) -> {
                    facts.put(rs.getObject("id", UUID.class), new TargetFacts(rs.getBoolean("suspended"),
                            rs.getBoolean("unverified"), rs.getBoolean("is_private")));
                    return null;
                }).list();
        return facts;
    }

    /** The follow edge from the viewer to each target and the reverse edge from each target to the viewer. */
    Edges edges(UUID viewerId, Collection<UUID> targetIds) {
        Map<UUID, Edge> forward = new HashMap<>();
        Map<UUID, Reverse> reverse = new HashMap<>();
        if (targetIds.isEmpty()) {
            return new Edges(forward, reverse);
        }
        jdbc.sql("""
                SELECT followee_id AS other, 'FOLLOWING' AS kind FROM user_follow
                 WHERE follower_id = :viewer AND followee_id IN (:ids)
                UNION ALL
                SELECT target_id, 'REQUESTED' FROM follow_request
                 WHERE requester_id = :viewer AND target_id IN (:ids)
                UNION ALL
                SELECT follower_id, 'FOLLOWED_BY' FROM user_follow
                 WHERE followee_id = :viewer AND follower_id IN (:ids)
                UNION ALL
                SELECT requester_id, 'REQUESTED_BY' FROM follow_request
                 WHERE target_id = :viewer AND requester_id IN (:ids)
                """).param("viewer", viewerId).param("ids", targetIds)
                .query((rs, n) -> {
                    UUID other = rs.getObject("other", UUID.class);
                    switch (rs.getString("kind")) {
                        case "FOLLOWING" -> forward.put(other, Edge.FOLLOWING);
                        case "REQUESTED" -> forward.putIfAbsent(other, Edge.REQUESTED);
                        case "FOLLOWED_BY" -> reverse.merge(other, new Reverse(true, false),
                                (a, b) -> new Reverse(true, a.hasRequested()));
                        default -> reverse.merge(other, new Reverse(false, true),
                                (a, b) -> new Reverse(a.follows(), true));
                    }
                    return null;
                }).list();
        return new Edges(forward, reverse);
    }

    /** Which of the targets blocked the viewer and which the viewer blocked. */
    Map<UUID, BlockState> blocks(UUID viewerId, Collection<UUID> targetIds) {
        Set<UUID> byViewer = new HashSet<>();
        Set<UUID> ofViewer = new HashSet<>();
        Map<UUID, BlockState> states = new HashMap<>();
        if (targetIds.isEmpty()) {
            return states;
        }
        jdbc.sql("""
                SELECT blocked_id AS other, 'BY_VIEWER' AS kind FROM user_block
                 WHERE blocker_id = :viewer AND blocked_id IN (:ids)
                UNION ALL
                SELECT blocker_id, 'BLOCKS_VIEWER' FROM user_block
                 WHERE blocked_id = :viewer AND blocker_id IN (:ids)
                """).param("viewer", viewerId).param("ids", targetIds)
                .query((rs, n) -> {
                    (rs.getString("kind").equals("BY_VIEWER") ? byViewer : ofViewer).add(rs.getObject("other", UUID.class));
                    return null;
                }).list();
        for (UUID id : byViewer) {
            states.put(id, ofViewer.contains(id) ? BlockState.BOTH : BlockState.BLOCKED_BY_VIEWER);
        }
        for (UUID id : ofViewer) {
            states.putIfAbsent(id, BlockState.BLOCKS_VIEWER);
        }
        return states;
    }

    /** The edges of one batch. */
    record Edges(Map<UUID, Edge> forward, Map<UUID, Reverse> reverse) {}
}
