package com.gezgin.social;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the transaction that created an approved follow of a public account (BR-12.2): the followee is to get
 * {@code NEW_FOLLOWER} (P4-04). It is not published when a request is accepted (that is {@link FollowRequestAccepted}),
 * nor when a repeat call changes nothing. Listeners are synchronous ({@code @EventListener}, like the check-in events,
 * D-060) and run in the same transaction, so a listener that fails rolls the follow back: listeners that create
 * notifications must not let a push or delivery problem escape.
 *
 * @param followerId the user who now follows
 * @param followeeId the user who is now followed
 * @param at server time of the follow
 */
public record FollowCreated(UUID followerId, UUID followeeId, Instant at) {}
