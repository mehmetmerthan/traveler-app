package com.gezgin.feed;

import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * GraphQL output types of the likes and comments contract (API_CONTRACT section 10, "Social"). {@link CommentView} is
 * public because a notification embeds the comment.
 */
public final class FeedViews {

    private FeedViews() {}

    /** {@code Comment}. */
    public record CommentView(
            UUID id, UUID checkInId, UserView author, String body, Instant createdAt, boolean viewerCanDelete) {}

    /** {@code CommentEdge}. */
    public record CommentEdgeView(String cursor, CommentView node) {}

    /** {@code CommentConnection}. */
    public record CommentConnectionView(List<CommentEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code CommentRules}. */
    public record CommentRulesView(int maxLength) {}

    /** {@code LikePayload}. */
    public record LikePayloadView(CheckInView checkIn) {}

    /** {@code AddCommentPayload}. */
    public record AddCommentPayloadView(CommentView comment, CheckInView checkIn) {}

    /** {@code DeleteCommentPayload}. */
    public record DeleteCommentPayloadView(boolean success, CheckInView checkIn) {}
}
