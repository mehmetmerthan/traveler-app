package com.gezgin.feed;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.checkin.CheckInViews.CheckInConnectionView;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.feed.FeedInputs.AddCommentInput;
import com.gezgin.feed.FeedInputs.DeleteCommentInput;
import com.gezgin.feed.FeedInputs.LikeCheckInInput;
import com.gezgin.feed.FeedInputs.UnlikeCheckInInput;
import com.gezgin.feed.FeedViews.AddCommentPayloadView;
import com.gezgin.feed.FeedViews.CommentConnectionView;
import com.gezgin.feed.FeedViews.CommentRulesView;
import com.gezgin.feed.FeedViews.DeleteCommentPayloadView;
import com.gezgin.feed.FeedViews.LikePayloadView;
import com.gezgin.social.SocialViews.UserConnectionView;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the home feed, likes and comments (API_CONTRACT section 10, "Social"). Thin by design: the rules are in
 * {@link LikeService} and {@link CommentService}, the feed query in the check-in module, every visibility decision in the
 * visibility policy. None is public, so anonymous callers are answered UNAUTHENTICATED before a resolver runs.
 */
@Controller
class FeedController {

    private final CheckInDirectory checkIns;
    private final LikeService likes;
    private final CommentService comments;

    FeedController(CheckInDirectory checkIns, LikeService likes, CommentService comments) {
        this.checkIns = checkIns;
        this.likes = likes;
        this.comments = comments;
    }

    private static UUID viewer() {
        return CurrentUser.require().userId();
    }

    @QueryMapping
    CheckInConnectionView homeFeed(@Argument Integer first, @Argument String after) {
        return checkIns.homeFeed(viewer(), first, after);
    }

    @QueryMapping
    UserConnectionView checkInLikers(@Argument String checkInId, @Argument Integer first, @Argument String after) {
        return likes.likers(viewer(), checkInId, first, after);
    }

    @QueryMapping
    CommentConnectionView comments(@Argument String checkInId, @Argument Integer first, @Argument String after) {
        return comments.comments(viewer(), checkInId, first, after);
    }

    @QueryMapping
    CommentRulesView commentRules() {
        viewer();
        return comments.rules();
    }

    @MutationMapping
    LikePayloadView likeCheckIn(@Argument LikeCheckInInput input) {
        return likes.like(viewer(), input);
    }

    @MutationMapping
    LikePayloadView unlikeCheckIn(@Argument UnlikeCheckInInput input) {
        return likes.unlike(viewer(), input);
    }

    @MutationMapping
    AddCommentPayloadView addComment(@Argument AddCommentInput input) {
        return comments.add(viewer(), input);
    }

    @MutationMapping
    DeleteCommentPayloadView deleteComment(@Argument DeleteCommentInput input) {
        return comments.delete(viewer(), input);
    }
}
