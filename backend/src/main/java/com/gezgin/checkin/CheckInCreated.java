package com.gezgin.checkin;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the check-in transaction after the check-in, its photos, the visit and the counters were written
 * (BR-5 steps 1 to 3). Listeners are synchronous (plain {@code @EventListener}, not a transactional-phase listener), so
 * points, badges and challenge progress (BR-5 steps 4 to 8) join the same transaction; an exception in a listener rolls
 * the whole check-in back. Listeners record what they award in {@link #awards()}, which becomes the points, badges and
 * challenges of the {@code CheckInResult} (see {@link CheckInAwards}). Order the listeners with {@code @Order}: points,
 * then badges, then challenges.
 *
 * <p>Every check-in publishes this event, also a non-scoring one: a listener that awards points must check
 * {@link #scoringEligible()} (BR-1.5). The first-visit flags answer BR-4.4 directly: they are true when the viewer had no
 * other non-deleted valid check-in at the place, city or country before this one (non-scoring ones count as visits).
 *
 * @param checkInId the new check-in
 * @param userId the author
 * @param placeId the place
 * @param createdAt server time of the check-in
 * @param scoringEligible BR-1.5
 * @param nonScoringReason why not, null when eligible
 * @param photoCount photos attached at creation (BR-4.8 decides the photo bonus from this)
 * @param firstVisitToPlace no other non-deleted valid check-in of the user at the place
 * @param firstVisitToCity no other one in the city of the place; false when the place has no city
 * @param firstVisitToCountry no other one in the country of the place
 * @param cityKey the city of the place (BR-1.3: plate code in Turkey, else country code, a colon and the admin area), null when unknown
 * @param countryCode country of the place
 * @param awards the accumulator the listeners fill
 */
public record CheckInCreated(
        UUID checkInId,
        UUID userId,
        UUID placeId,
        Instant createdAt,
        boolean scoringEligible,
        NonScoringReason nonScoringReason,
        int photoCount,
        boolean firstVisitToPlace,
        boolean firstVisitToCity,
        boolean firstVisitToCountry,
        String cityKey,
        String countryCode,
        CheckInAwards awards) {}
