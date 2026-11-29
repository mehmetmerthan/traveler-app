package com.gezgin.checkin;

/**
 * The reasons of a points line (SEED_CATALOG section 2); the names are the values of the GraphQL enum {@code PointReason}
 * and a test keeps both in agreement. It lives here because a points line is part of the check-in result; the
 * gamification module (P5-02) uses it for the ledger as well.
 */
public enum PointReason {
    CHECKIN_BASE,
    CHECKIN_WITH_PHOTO,
    FIRST_VISIT_PLACE,
    FIRST_VISIT_CITY,
    FIRST_VISIT_COUNTRY,
    BADGE_STANDARD,
    BADGE_SPECIAL,
    CHALLENGE_COMPLETED,
    /** Negative entry that reverses an award (BR-6.3). Never part of a check-in result. */
    REVERSAL
}
