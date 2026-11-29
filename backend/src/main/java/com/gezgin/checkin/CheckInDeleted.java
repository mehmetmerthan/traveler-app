package com.gezgin.checkin;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the deletion transaction, after the check-in was soft-deleted and the visit and counters corrected
 * (BR-6.2, BR-6.3, BR-6.7). Gamification reverses points (BR-6.3), recomputes active challenges (BR-6.6) and keeps
 * badges (BR-6.5) in the same transaction; the check-in is already marked deleted when listeners run, so queries for
 * "remaining check-ins" see the state after the deletion. Published once per deletion, never for a repeated delete
 * of an already deleted check-in.
 *
 * @param checkInId the deleted check-in
 * @param userId the author
 * @param placeId the place
 * @param createdAt when it was created (its award month, BR-6.4, derives from it)
 * @param wasScoringEligible whether it scored (BR-1.5)
 * @param placeNoLongerVisited the user has no non-deleted valid check-in at the place any more (reverse FIRST_VISIT_PLACE)
 * @param cityNoLongerVisited no remaining check-in in the city; false when the place has no city
 * @param countryNoLongerVisited no remaining check-in in the country
 * @param cityKey the city of the place (BR-1.3), null when unknown
 * @param countryCode country of the place
 */
public record CheckInDeleted(
        UUID checkInId,
        UUID userId,
        UUID placeId,
        Instant createdAt,
        boolean wasScoringEligible,
        boolean placeNoLongerVisited,
        boolean cityNoLongerVisited,
        boolean countryNoLongerVisited,
        String cityKey,
        String countryCode) {}
