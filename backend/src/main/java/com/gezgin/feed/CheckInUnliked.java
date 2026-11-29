package com.gezgin.feed;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the unlike transaction when a like row was really deleted, and only when the user is not the owner.
 * P4-04 removes the {@code CHECKIN_LIKED} notification of that like when it is still unread (BR-14.2). Same listener
 * rules as {@link CheckInLiked}.
 *
 * @param checkInId the check-in
 * @param ownerId the owner
 * @param likerId the user who removed the like
 * @param at when the like was removed
 */
public record CheckInUnliked(UUID checkInId, UUID ownerId, UUID likerId, Instant at) {}
