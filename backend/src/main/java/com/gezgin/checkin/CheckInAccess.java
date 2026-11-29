package com.gezgin.checkin;

import com.gezgin.social.Visibility;
import com.gezgin.social.VisibilityPolicy;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Who may see a check-in (BR-13.2, BR-12.8): the one place in this module that asks the visibility policy. A check-in is
 * visible to its author, and to anyone who may see the author's content; when the policy says nothing (the author is
 * unknown, suspended or blocked) it is hidden.
 */
@Component
class CheckInAccess {

    private final VisibilityPolicy visibility;

    CheckInAccess(VisibilityPolicy visibility) {
        this.visibility = visibility;
    }

    /** The policy's answer for the author: empty when the author does not exist for the viewer (NOT_FOUND). */
    Optional<Visibility> decision(UUID viewerId, UUID authorId) {
        return visibility.of(viewerId, authorId);
    }

    /** Whether {@code viewerId} may see the (non-deleted) check-ins of {@code authorId}. */
    boolean mayView(UUID viewerId, UUID authorId) {
        return visibility.of(viewerId, authorId).map(Visibility::canSeeContent).orElse(false);
    }
}
