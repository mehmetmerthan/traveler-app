package com.gezgin.social;

import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.media.PhotoView;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** GraphQL output types of the social contract (API_CONTRACT section 10, "Social"). */
public final class SocialViews {

    private SocialViews() {}

    /** {@code UserEdge}. */
    public record UserEdgeView(String cursor, UserView node) {}

    /** {@code UserConnection}: followers, following, likers and user search. */
    public record UserConnectionView(List<UserEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code FollowRequest}. */
    public record FollowRequestView(UserView user, Instant createdAt) {}

    /** {@code FollowRequestEdge}. */
    public record FollowRequestEdgeView(String cursor, FollowRequestView node) {}

    /** {@code FollowRequestConnection}. */
    public record FollowRequestConnectionView(List<FollowRequestEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code BlockedUser}: basic identity only, never a {@code User}. */
    public record BlockedUserView(
            UUID id, String username, String firstName, String lastName, PhotoView avatar, Instant blockedAt) {}

    /** {@code BlockedUserEdge}. */
    public record BlockedUserEdgeView(String cursor, BlockedUserView node) {}

    /** {@code BlockedUserConnection}. */
    public record BlockedUserConnectionView(List<BlockedUserEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code FollowPayload}. */
    public record FollowPayloadView(UserView user, UserView viewer) {}

    /** {@code BlockPayload}. */
    public record BlockPayloadView(UUID userId, boolean isBlocked, UserView viewer) {}
}
