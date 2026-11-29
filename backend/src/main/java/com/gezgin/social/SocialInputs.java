package com.gezgin.social;

/** GraphQL inputs of the social contract (API_CONTRACT section 10, "Social"). Each carries only the id of the other user. */
public final class SocialInputs {

    private SocialInputs() {}

    /** {@code FollowInput}. */
    public record FollowInput(String userId) {}

    /** {@code UnfollowInput}. */
    public record UnfollowInput(String userId) {}

    /** {@code RemoveFollowerInput}. */
    public record RemoveFollowerInput(String userId) {}

    /** {@code CancelFollowRequestInput}. */
    public record CancelFollowRequestInput(String userId) {}

    /** {@code AcceptFollowRequestInput}. */
    public record AcceptFollowRequestInput(String userId) {}

    /** {@code RejectFollowRequestInput}. */
    public record RejectFollowRequestInput(String userId) {}

    /** {@code BlockUserInput}. */
    public record BlockUserInput(String userId) {}

    /** {@code UnblockUserInput}. */
    public record UnblockUserInput(String userId) {}
}
