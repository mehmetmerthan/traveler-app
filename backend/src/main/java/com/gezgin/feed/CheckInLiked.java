package com.gezgin.feed;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the like transaction when a like row was really inserted, and only when the liker is not the owner (BR-15.2:
 * no notification when actor and recipient are the same). P4-04 turns it into {@code CHECKIN_LIKED} (BR-14.2: not again within
 * 24 hours of an earlier notification for the same liker and check-in). Listeners run synchronously and must never let a
 * delivery problem escape, because an exception rolls the like back.
 *
 * @param checkInId the liked check-in
 * @param ownerId the owner, who is notified
 * @param likerId the user who liked
 * @param at when the like was stored
 */
public record CheckInLiked(UUID checkInId, UUID ownerId, UUID likerId, Instant at) {}
