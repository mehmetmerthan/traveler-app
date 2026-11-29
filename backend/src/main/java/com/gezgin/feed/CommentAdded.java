package com.gezgin.feed;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the transaction that stored a comment, and only when the author is not the owner of the check-in
 * (BR-15.2). P4-04 turns it into {@code CHECKIN_COMMENTED} (BR-14.6). Listeners run synchronously and must never let a
 * delivery problem escape, because an exception rolls the comment back.
 *
 * @param commentId the new comment
 * @param checkInId its check-in
 * @param ownerId the owner of the check-in, who is notified
 * @param authorId the author of the comment
 * @param at when it was stored
 */
public record CommentAdded(UUID commentId, UUID checkInId, UUID ownerId, UUID authorId, Instant at) {}
