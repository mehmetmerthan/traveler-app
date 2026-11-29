package com.gezgin.gamification;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9): removes the point transactions and monthly points of the user, the live
 * leaderboard data. They belong to the user alone (nothing here changes a row of another user). It takes the account and statistics
 * row locks of the user first (DATA_MODEL section 10 order; the deletion already holds the account row), so a job that awards points
 * waits for the deletion instead of inserting a ledger row behind it; the statistics row then goes with the account. Finalized
 * leaderboard rows (the archive written by the monthly close) keep their rank and points with the user reference cleared; that is
 * one indexed update after the monthly rows were deleted, so a close that holds a month's row locks is waited for first and its
 * committed entries are cleared too (the table has no foreign key to the account for exactly this reason). Order 12: after the media
 * eraser (10) and before the check-in eraser (15), because nothing here references check-ins and this keeps the ledger out of the way
 * of the check-in deletes.
 */
@Component
@Order(12)
class PointsAccountEraser implements AccountDataEraser {

    private final PointRepository repository;
    private final MonthlyCloseRepository archive;

    PointsAccountEraser(PointRepository repository, MonthlyCloseRepository archive) {
        this.repository = repository;
        this.archive = archive;
    }

    @Override
    public void erase(UUID userId) {
        repository.deleteAllOf(userId);
        archive.clearUser(userId);
    }
}
