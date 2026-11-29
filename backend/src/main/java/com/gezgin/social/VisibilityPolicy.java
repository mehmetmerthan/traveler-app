package com.gezgin.social;

import com.gezgin.social.VisibilityFacts.Edges;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single visibility policy (BR-12.8, ARCHITECTURE section 3.3). Every resolver, list, search or count that exposes
 * content of a user asks this component and nowhere else decides it. Resolvers never look at a follow, block or
 * privacy flag themselves. It answers in three forms that implement one table:
 * <ul>
 *   <li>{@link #of} and {@link #ofAll}: the decision for one viewer and one or many targets (three statements for any
 *       number of targets, so lists and feeds have no N+1);
 *   <li>{@link #foundSql} and {@link #contentVisibleSql}: the same decision as a SQL predicate, for queries that must
 *       filter and page in the database (a place's check-ins, the people lists). A test proves that the predicates and
 *       {@link #of} agree on every combination of the matrix;
 *   <li>{@link #blockState}: the one question the block operations need, which {@link #of} cannot answer because it
 *       hides a blocked user.
 * </ul>
 *
 * <p>BR-12.1 and BR-12.7, in the order they are evaluated:
 * <pre>
 *   target unknown, suspended or unverified -> not found (BR-12.10)
 *   viewer = target                         -> SELF,       content visible
 *   blocked in either direction             -> not found   (BR-12.9)
 *   approved follow                         -> FOLLOWING,  content visible
 *   pending request, target public          -> REQUESTED,  content visible
 *   pending request, target private         -> REQUESTED,  content hidden
 *   no edge, target public                  -> NONE,       content visible
 *   no edge, target private                 -> NONE,       content hidden
 * </pre>
 */
@Component
public class VisibilityPolicy {

    /** The follow edge from the viewer to the target. */
    enum Edge { NONE, REQUESTED, FOLLOWING }

    /** The edge from the target to the viewer. */
    record Reverse(boolean follows, boolean hasRequested) {
        static final Reverse NONE = new Reverse(false, false);
    }

    /** What the policy needs to know about the target. */
    record TargetFacts(boolean suspended, boolean unverified, boolean isPrivate) {}

    /** Blocks between the viewer and a user who exists. */
    public enum BlockState {
        NONE, BLOCKED_BY_VIEWER, BLOCKS_VIEWER, BOTH;

        /** The user blocked the viewer, so for the viewer the user does not exist (BR-12.9). */
        public boolean blocksViewer() {
            return this == BLOCKS_VIEWER || this == BOTH;
        }

        /** The viewer blocked the user. */
        public boolean blockedByViewer() {
            return this == BLOCKED_BY_VIEWER || this == BOTH;
        }
    }

    private final VisibilityFacts facts;

    VisibilityPolicy(VisibilityFacts facts) {
        this.facts = facts;
    }

    /**
     * The visibility of {@code targetId} for {@code viewerId}, or empty when the target does not exist for the
     * viewer (unknown, suspended or blocked): callers answer {@code NOT_FOUND}.
     */
    @Transactional(readOnly = true)
    public Optional<Visibility> of(UUID viewerId, UUID targetId) {
        return Optional.ofNullable(ofAll(viewerId, Set.of(targetId)).get(targetId));
    }

    /**
     * The decisions for many targets in one round of three statements. Targets that do not exist for the viewer are
     * absent from the result; a caller drops them (when in doubt, hide).
     */
    @Transactional(readOnly = true)
    public Map<UUID, Visibility> ofAll(UUID viewerId, Collection<UUID> targetIds) {
        Set<UUID> ids = new LinkedHashSet<>(targetIds);
        Map<UUID, TargetFacts> targets = facts.find(ids);
        if (targets.isEmpty()) {
            return Map.of();
        }
        Set<UUID> existing = targets.keySet();
        Edges edges = facts.edges(viewerId, existing);
        Map<UUID, BlockState> blocks = facts.blocks(viewerId, existing);
        Map<UUID, Visibility> result = new HashMap<>();
        for (UUID id : existing) {
            boolean blocked = blocks.getOrDefault(id, BlockState.NONE) != BlockState.NONE;
            decide(viewerId, id, targets.get(id), edges.forward().getOrDefault(id, Edge.NONE),
                    edges.reverse().getOrDefault(id, Reverse.NONE), blocked)
                    .ifPresent(visibility -> result.put(id, visibility));
        }
        return result;
    }

    /**
     * The block state between the viewer and a user, or empty when the user is unknown, suspended or unverified
     * (BR-12.10). Unlike {@link #of} it tells a user who is blocked from one who is not, because blocking and
     * unblocking have to: unblocking never reveals a block by the other side (BR-12.9, D-064).
     */
    @Transactional(readOnly = true)
    public Optional<BlockState> blockState(UUID viewerId, UUID targetId) {
        TargetFacts target = facts.find(Set.of(targetId)).get(targetId);
        if (target == null || target.suspended() || target.unverified()) {
            return Optional.empty();
        }
        return Optional.of(facts.blocks(viewerId, Set.of(targetId)).getOrDefault(targetId, BlockState.NONE));
    }

    /**
     * Whether the viewer may fetch the avatar of a user (basic profile, BR-12.7): whenever the user exists for the
     * viewer, and also for a user the viewer blocked and not the other way round, so that the blocked list can show who
     * is blocked. The cover has no such exception: it is served only when {@link #of} shows the user.
     */
    @Transactional(readOnly = true)
    public boolean maySeeAvatar(UUID viewerId, UUID ownerId) {
        if (of(viewerId, ownerId).isPresent()) {
            return true;
        }
        return blockState(viewerId, ownerId).map(state -> state == BlockState.BLOCKED_BY_VIEWER).orElse(false);
    }

    /** The BR-12.7 decision table. Pure, so the whole matrix is unit-tested without a database. */
    static Optional<Visibility> decide(UUID viewerId, UUID targetId, TargetFacts target, Edge edge, boolean blocked) {
        return decide(viewerId, targetId, target, edge, Reverse.NONE, blocked);
    }

    static Optional<Visibility> decide(
            UUID viewerId, UUID targetId, TargetFacts target, Edge edge, Reverse reverse, boolean blocked) {
        if (target.suspended() || target.unverified()) {
            return Optional.empty();
        }
        if (viewerId.equals(targetId)) {
            return Optional.of(new Visibility(targetId, ViewerRelationship.SELF, false, target.isPrivate(), false, false));
        }
        if (blocked) {
            return Optional.empty();
        }
        boolean follows = reverse.follows();
        boolean requested = reverse.hasRequested();
        return Optional.of(switch (edge) {
            case FOLLOWING -> new Visibility(targetId, ViewerRelationship.FOLLOWING, false, target.isPrivate(), follows,
                    requested);
            case REQUESTED -> new Visibility(targetId, ViewerRelationship.REQUESTED, target.isPrivate(),
                    target.isPrivate(), follows, requested);
            case NONE -> new Visibility(targetId, ViewerRelationship.NONE, target.isPrivate(), target.isPrivate(),
                    follows, requested);
        });
    }

    // ---- SQL form of the same table ---------------------------------------------------------

    /**
     * SQL predicates take the column that holds the user id, qualified with the alias of the outer table ({@code c.user_id},
     * never a bare name: the predicate's own tables have columns of the same names and would shadow it) and need the viewer
     * bound as {@code :viewer}.
     *
     * <p>SQL predicate: the user in {@code userIdColumn} exists for the viewer, which
     * is {@link #of} being present: an account that is verified, not suspended and not blocked in either direction, or
     * the viewer. Used to leave blocked and suspended people out of a list while it is paged.
     */
    public static String foundSql(String userIdColumn) {
        return "(" + existsSql(userIdColumn) + " " + """
                 AND (%1$s = :viewer OR NOT EXISTS (
                      SELECT 1 FROM user_block vb
                      WHERE (vb.blocker_id = :viewer AND vb.blocked_id = %1$s)
                         OR (vb.blocker_id = %1$s AND vb.blocked_id = :viewer))))""".formatted(userIdColumn);
    }

    /**
     * SQL predicate (bind {@code :viewer}): the viewer may see the content of the user in {@code userIdColumn}, which is
     * {@link #of} being present and {@link Visibility#canSeeContent()}: the viewer, an approved follower, or anyone when
     * the account is public.
     */
    public static String contentVisibleSql(String userIdColumn) {
        return "(" + foundSql(userIdColumn) + " " + """
                 AND (%1$s = :viewer
                      OR EXISTS (SELECT 1 FROM user_profile vp WHERE vp.user_id = %1$s AND NOT vp.is_private)
                      OR EXISTS (SELECT 1 FROM user_follow vf WHERE vf.follower_id = :viewer AND vf.followee_id = %1$s)))"""
                .formatted(userIdColumn);
    }

    /**
     * SQL predicate (bind {@code :viewer}) for the blocked list: the user exists (verified, not suspended) and has not
     * blocked the viewer. It lists users the viewer blocked, who {@link #of} hides, and is the only place that does.
     */
    public static String blockListSql(String userIdColumn) {
        return "(" + existsSql(userIdColumn) + " " + """
                 AND NOT EXISTS (SELECT 1 FROM user_block vb
                                 WHERE vb.blocker_id = %1$s AND vb.blocked_id = :viewer))""".formatted(userIdColumn);
    }

    private static String existsSql(String userIdColumn) {
        return "EXISTS (SELECT 1 FROM user_account va WHERE va.id = " + userIdColumn
                + " AND va.suspended_at IS NULL AND va.email_verified_at IS NOT NULL)";
    }
}
