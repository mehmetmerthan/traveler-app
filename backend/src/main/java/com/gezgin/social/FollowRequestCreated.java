package com.gezgin.social;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the transaction that created a follow request to a private account (BR-12.2): the target is to get
 * {@code FOLLOW_REQUEST} (P4-04). Not published for a repeat call. Same delivery rules as {@link FollowCreated}.
 *
 * @param requesterId the user who asked
 * @param targetId the private user who was asked
 * @param at server time of the request
 */
public record FollowRequestCreated(UUID requesterId, UUID targetId, Instant at) {}
