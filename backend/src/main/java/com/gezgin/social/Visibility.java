package com.gezgin.social;

import java.util.UUID;

/**
 * The answer of the {@link VisibilityPolicy} for one viewer and one visible target user.
 *
 * @param targetId the user looked at
 * @param relationship how the viewer relates to the target
 * @param contentHidden true when the target's content (BR-12.7: check-ins, badges, visit map, statistics,
 *     follower lists, social links) is hidden from the viewer; never true for {@code SELF}
 * @param targetPrivate whether the target's account is private; part of the basic profile (BR-12.7), always visible,
 *     and the input of the follow rule (BR-12.2: a public account is followed at once, a private one is asked)
 * @param followsViewer the target follows the viewer with an approved follow (false for {@code SELF})
 * @param hasRequestedViewer the target has a pending follow request to the viewer (false for {@code SELF})
 */
public record Visibility(
        UUID targetId,
        ViewerRelationship relationship,
        boolean contentHidden,
        boolean targetPrivate,
        boolean followsViewer,
        boolean hasRequestedViewer) {

    /** Whether the viewer may see the target's content. */
    public boolean canSeeContent() {
        return !contentHidden;
    }
}
