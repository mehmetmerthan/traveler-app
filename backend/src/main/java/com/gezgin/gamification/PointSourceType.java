package com.gezgin.gamification;

/**
 * What a ledger row's {@code source_id} points at (BR-4.2); with the user and the reason it is the idempotency key of
 * BR-4.3. The names are stored in {@code point_transaction.source_type}.
 */
public enum PointSourceType {
    /** A check-in; the source id is the check-in id. */
    CHECKIN,
    /** The (user, place) pair of a first visit; the source id is {@code <generation>:<place id>}. */
    PLACE,
    /** The (user, city) pair; the source id is {@code <generation>:<normalized city key>}. */
    CITY,
    /** The (user, country) pair; the source id is {@code <generation>:<upper-case country code>}. */
    COUNTRY,
    /** An earned-badge record (BR-4.5); the source id is the earned-badge id. */
    EARNED_BADGE,
    /** A user-challenge record (BR-4.6); the source id is {@code <challenge id>}, the user is the key's user. */
    USER_CHALLENGE,
    /** A reversal; the source id is the id of the transaction it takes back (so one transaction is reversed once). */
    REVERSAL
}
