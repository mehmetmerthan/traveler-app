package com.gezgin.social;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.social.SocialInputs.AcceptFollowRequestInput;
import com.gezgin.social.SocialInputs.BlockUserInput;
import com.gezgin.social.SocialInputs.CancelFollowRequestInput;
import com.gezgin.social.SocialInputs.FollowInput;
import com.gezgin.social.SocialInputs.RejectFollowRequestInput;
import com.gezgin.social.SocialInputs.RemoveFollowerInput;
import com.gezgin.social.SocialInputs.UnblockUserInput;
import com.gezgin.social.SocialInputs.UnfollowInput;
import com.gezgin.social.SocialViews.BlockPayloadView;
import com.gezgin.social.SocialViews.BlockedUserConnectionView;
import com.gezgin.social.SocialViews.FollowPayloadView;
import com.gezgin.social.SocialViews.FollowRequestConnectionView;
import com.gezgin.social.SocialViews.UserConnectionView;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the follow, request and blocking operations (API_CONTRACT section 10, "Social"). Thin by design: the rules
 * are in {@link SocialGraph}, the payloads and lists in {@link SocialService}, every visibility decision in the
 * {@link VisibilityPolicy}. None is public, so anonymous callers are answered UNAUTHENTICATED first. {@code searchUsers}
 * stays a stub until P4-05.
 */
@Controller
class SocialController {

    private final SocialService social;

    SocialController(SocialService social) {
        this.social = social;
    }

    private static UUID viewer() {
        return CurrentUser.require().userId();
    }

    @QueryMapping
    UserConnectionView followers(@Argument String userId, @Argument Integer first, @Argument String after) {
        return social.followers(viewer(), userId, first, after);
    }

    @QueryMapping
    UserConnectionView following(@Argument String userId, @Argument Integer first, @Argument String after) {
        return social.following(viewer(), userId, first, after);
    }

    @QueryMapping
    FollowRequestConnectionView incomingFollowRequests(@Argument Integer first, @Argument String after) {
        return social.incomingFollowRequests(viewer(), first, after);
    }

    @QueryMapping
    int incomingFollowRequestCount() {
        return social.incomingFollowRequestCount(viewer());
    }

    @QueryMapping
    BlockedUserConnectionView blockedUsers(@Argument Integer first, @Argument String after) {
        return social.blockedUsers(viewer(), first, after);
    }

    @MutationMapping
    FollowPayloadView follow(@Argument FollowInput input) {
        return social.follow(viewer(), input.userId());
    }

    @MutationMapping
    FollowPayloadView unfollow(@Argument UnfollowInput input) {
        return social.unfollow(viewer(), input.userId());
    }

    @MutationMapping
    FollowPayloadView removeFollower(@Argument RemoveFollowerInput input) {
        return social.removeFollower(viewer(), input.userId());
    }

    @MutationMapping
    FollowPayloadView cancelFollowRequest(@Argument CancelFollowRequestInput input) {
        return social.cancelFollowRequest(viewer(), input.userId());
    }

    @MutationMapping
    FollowPayloadView acceptFollowRequest(@Argument AcceptFollowRequestInput input) {
        return social.acceptFollowRequest(viewer(), input.userId());
    }

    @MutationMapping
    FollowPayloadView rejectFollowRequest(@Argument RejectFollowRequestInput input) {
        return social.rejectFollowRequest(viewer(), input.userId());
    }

    @MutationMapping
    BlockPayloadView blockUser(@Argument BlockUserInput input) {
        return social.blockUser(viewer(), input.userId());
    }

    @MutationMapping
    BlockPayloadView unblockUser(@Argument UnblockUserInput input) {
        return social.unblockUser(viewer(), input.userId());
    }

    @QueryMapping
    UserConnectionView searchUsers(@Argument String text, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("searchUsers");
    }
}
