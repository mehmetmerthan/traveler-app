package com.gezgin.feed;

/** GraphQL inputs of the likes and comments contract (API_CONTRACT section 10, "Social"). */
public final class FeedInputs {

    private FeedInputs() {}

    /** {@code LikeCheckInInput}. */
    public record LikeCheckInInput(String checkInId) {}

    /** {@code UnlikeCheckInInput}. */
    public record UnlikeCheckInInput(String checkInId) {}

    /** {@code AddCommentInput}. */
    public record AddCommentInput(String checkInId, String body) {}

    /** {@code DeleteCommentInput}. */
    public record DeleteCommentInput(String commentId) {}
}
