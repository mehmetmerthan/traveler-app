package com.gezgin.social;

import java.util.UUID;

/**
 * The answer of the {@link VisibilityPolicy} for one viewer and one visible target user.
 *
 * @param targetId the user looked at
 * @param relationship how the viewer relates to the target
 * @param contentHidden true when the target's content (BR-12.7: check-ins, badges, visit map, statistics,
 *     follower lists, social links) is hidden from the viewer; never true for {@code SELF}
 */
public record Visibility(UUID targetId, ViewerRelationship relationship, boolean contentHidden) {

    /** Whether the viewer may see the target's content. */
    public boolean canSeeContent() {
        return !contentHidden;
    }
}
