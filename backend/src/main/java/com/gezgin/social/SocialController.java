package com.gezgin.social;

import com.gezgin.common.error.NotImplementedException;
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
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolvers of the follow, request, blocking and user search operations (API_CONTRACT section 10, "Social"). P4-02
 * replaces the follow and blocking bodies and P4-05 {@code searchUsers}; until then each answers NOT_IMPLEMENTED. None is
 * public, so anonymous callers are answered UNAUTHENTICATED first.
 */
@Controller
class SocialController {

    @QueryMapping
    UserConnectionView followers(@Argument String userId, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("followers");
    }

    @QueryMapping
    UserConnectionView following(@Argument String userId, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("following");
    }

    @QueryMapping
    FollowRequestConnectionView incomingFollowRequests(@Argument Integer first, @Argument String after) {
        throw new NotImplementedException("incomingFollowRequests");
    }

    @QueryMapping
    int incomingFollowRequestCount() {
        throw new NotImplementedException("incomingFollowRequestCount");
    }

    @QueryMapping
    BlockedUserConnectionView blockedUsers(@Argument Integer first, @Argument String after) {
        throw new NotImplementedException("blockedUsers");
    }

    @MutationMapping
    FollowPayloadView follow(@Argument FollowInput input) {
        throw new NotImplementedException("follow");
    }

    @MutationMapping
    FollowPayloadView unfollow(@Argument UnfollowInput input) {
        throw new NotImplementedException("unfollow");
    }

    @MutationMapping
    FollowPayloadView removeFollower(@Argument RemoveFollowerInput input) {
        throw new NotImplementedException("removeFollower");
    }

    @MutationMapping
    FollowPayloadView cancelFollowRequest(@Argument CancelFollowRequestInput input) {
        throw new NotImplementedException("cancelFollowRequest");
    }

    @MutationMapping
    FollowPayloadView acceptFollowRequest(@Argument AcceptFollowRequestInput input) {
        throw new NotImplementedException("acceptFollowRequest");
    }

    @MutationMapping
    FollowPayloadView rejectFollowRequest(@Argument RejectFollowRequestInput input) {
        throw new NotImplementedException("rejectFollowRequest");
    }

    @MutationMapping
    BlockPayloadView blockUser(@Argument BlockUserInput input) {
        throw new NotImplementedException("blockUser");
    }

    @MutationMapping
    BlockPayloadView unblockUser(@Argument UnblockUserInput input) {
        throw new NotImplementedException("unblockUser");
    }

    @QueryMapping
    UserConnectionView searchUsers(@Argument String text, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("searchUsers");
    }
}
