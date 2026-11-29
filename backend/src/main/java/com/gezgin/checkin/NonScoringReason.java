package com.gezgin.checkin;

/** Why a saved check-in does not score (BR-3.8 to BR-3.10); the names are the values of the GraphQL enum of the same name. */
public enum NonScoringReason {
    /** The viewer already checked in at this place within {@code checkin.samePlaceCooldownHours} (BR-3.8). */
    SAME_PLACE_COOLDOWN,
    /** The distance and time since the previous check-in imply an impossible speed (BR-3.9). */
    IMPLAUSIBLE_TRAVEL,
    /** The device reported a mocked location (BR-3.10). */
    MOCKED_LOCATION
}
