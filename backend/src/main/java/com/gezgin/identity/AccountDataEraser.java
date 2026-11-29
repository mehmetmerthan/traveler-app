package com.gezgin.identity;

import java.util.UUID;

/**
 * Extension point of account deletion (BR-16.11, DATA_MODEL section 9). Every module that stores
 * personal data or content of a user (media, check-ins, social, gamification, notifications,
 * moderation, ...) registers a bean implementing this interface and removes (or clears the user
 * reference of) its rows for the user.
 *
 * <p>Erasers run inside the deletion transaction, before the account row itself is deleted, in the
 * order given by {@link org.springframework.core.annotation.Order}; a failure rolls the whole
 * deletion back. Identity's own tables (profile, statistics, sessions, codes) are removed by
 * {@code ON DELETE CASCADE} when the account row is deleted. An eraser must not call out to
 * external systems it cannot undo: schedule such cleanup (for example media files) for after commit.
 *
 * <p>{@link #prepare} runs for every eraser first, before the account row is locked. An eraser that changes rows of other
 * users (counters on their check-ins or profiles, for example likes and comments) must take a lock there that makes
 * deletions run one after the other, and inside {@link #erase} must lock rows in the order of DATA_MODEL section 10 ("Lock
 * order"): account rows, then stats rows, then check-in rows, each in ascending id order.
 */
public interface AccountDataEraser {

    /**
     * Called first in the deletion transaction, before the account row is locked, for every eraser. A module whose erasure
     * touches rows of other users takes here the lock that makes deletions run one after the other (a lock it takes before
     * it holds any row lock cannot take part in a deadlock). The default does nothing.
     */
    default void prepare(UUID userId) {}

    /** Removes the data of {@code userId} that this module owns, in the caller's transaction. */
    void erase(UUID userId);
}
