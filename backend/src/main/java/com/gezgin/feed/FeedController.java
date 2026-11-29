package com.gezgin.feed;

import com.gezgin.checkin.CheckInViews.CheckInConnectionView;
import com.gezgin.common.error.NotImplementedException;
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
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolvers of the home feed, likes and comments (API_CONTRACT section 10, "Social"). P4-03 replaces every body;
 * until then each answers NOT_IMPLEMENTED. None is public. The new {@code CheckIn} fields (counts, {@code viewerHasLiked})
 * are not stubs: the check-in module resolves them from its columns.
 */
@Controller
class FeedController {

    @QueryMapping
    CheckInConnectionView homeFeed(@Argument Integer first, @Argument String after) {
        throw new NotImplementedException("homeFeed");
    }

    @QueryMapping
    UserConnectionView checkInLikers(@Argument String checkInId, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("checkInLikers");
    }

    @QueryMapping
    CommentConnectionView comments(@Argument String checkInId, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("comments");
    }

    @QueryMapping
    CommentRulesView commentRules() {
        throw new NotImplementedException("commentRules");
    }

    @MutationMapping
    LikePayloadView likeCheckIn(@Argument LikeCheckInInput input) {
        throw new NotImplementedException("likeCheckIn");
    }

    @MutationMapping
    LikePayloadView unlikeCheckIn(@Argument UnlikeCheckInInput input) {
        throw new NotImplementedException("unlikeCheckIn");
    }

    @MutationMapping
    AddCommentPayloadView addComment(@Argument AddCommentInput input) {
        throw new NotImplementedException("addComment");
    }

    @MutationMapping
    DeleteCommentPayloadView deleteComment(@Argument DeleteCommentInput input) {
        throw new NotImplementedException("deleteComment");
    }
}
