package com.gezgin.social;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single visibility policy (BR-12.8, ARCHITECTURE section 3.3). Every resolver, list, search or
 * count that exposes content of a user asks this component and nowhere else decides it. Resolvers never
 * look at a follow or privacy flag themselves.
 *
 * <p>Phase 2 knows two relationships (SELF and NONE) and the privacy flag. Phase 4 (follows, requests,
 * blocks) extends only {@link #edge} and {@link #blocked}; the decision table in {@link #decide} and
 * every caller stay as they are.
 *
 * <p>BR-12.7 rows implemented here:
 * <pre>
 *   viewer = target                 -> SELF,       content visible
 *   target suspended, unverified or unknown -> not found (BR-12.10)
 *   blocked in either direction     -> not found   (BR-12.9, Phase 4)
 *   approved follow                 -> FOLLOWING,  content visible
 *   pending request, target public  -> REQUESTED,  content visible
 *   pending request, target private -> REQUESTED,  content hidden
 *   no edge, target public          -> NONE,       content visible
 *   no edge, target private         -> NONE,       content hidden
 * </pre>
 */
@Component
public class VisibilityPolicy {

    /** The follow edge from the viewer to the target; Phase 4 fills REQUESTED and FOLLOWING. */
    enum Edge { NONE, REQUESTED, FOLLOWING }

    /** What the policy needs to know about the target. */
    record TargetFacts(boolean suspended, boolean unverified, boolean isPrivate) {}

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
        Optional<TargetFacts> target = facts.find(targetId);
        if (target.isEmpty()) {
            return Optional.empty();
        }
        return decide(viewerId, targetId, target.get(), edge(viewerId, targetId), blocked(viewerId, targetId));
    }

    /** The BR-12.7 decision table. Pure, so the whole matrix is unit-tested without a database. */
    static Optional<Visibility> decide(
            UUID viewerId, UUID targetId, TargetFacts target, Edge edge, boolean blocked) {
        if (target.suspended() || target.unverified()) {
            return Optional.empty();
        }
        if (viewerId.equals(targetId)) {
            return Optional.of(new Visibility(targetId, ViewerRelationship.SELF, false));
        }
        if (blocked) {
            return Optional.empty();
        }
        return Optional.of(switch (edge) {
            case FOLLOWING -> new Visibility(targetId, ViewerRelationship.FOLLOWING, false);
            case REQUESTED -> new Visibility(targetId, ViewerRelationship.REQUESTED, target.isPrivate());
            case NONE -> new Visibility(targetId, ViewerRelationship.NONE, target.isPrivate());
        });
    }

    /** Phase 4: looks up the follow and the follow request of the viewer. No follows exist in Phase 2. */
    private Edge edge(UUID viewerId, UUID targetId) {
        return Edge.NONE;
    }

    /** Phase 4: whether either user blocked the other. No blocks exist in Phase 2. */
    private boolean blocked(UUID viewerId, UUID targetId) {
        return false;
    }
}
