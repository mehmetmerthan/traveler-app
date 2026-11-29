package com.gezgin.social;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the transaction that turned a pending request into a follow (BR-12.3): the requester is to get
 * {@code FOLLOW_REQUEST_ACCEPTED} (P4-04). It is published for an explicit accept and for each request that is
 * auto-accepted when the account becomes public (BR-12.6); in both cases the requester learns that the follow exists
 * and the target gets no {@code NEW_FOLLOWER} (BR-12.2 names that only for a follow of a public account). Not
 * published for a repeat call. Same delivery rules as {@link FollowCreated}.
 *
 * @param requesterId the user who now follows
 * @param targetId the user who accepted (or whose account became public)
 * @param at server time of the follow
 */
public record FollowRequestAccepted(UUID requesterId, UUID targetId, Instant at) {}
