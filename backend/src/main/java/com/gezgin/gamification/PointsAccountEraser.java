package com.gezgin.gamification;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9): removes the point transactions and monthly points of the user. They
 * belong to the user alone (nothing here changes a row of another user). It takes the account and statistics row locks of
 * the user first (DATA_MODEL section 10 order; the deletion already holds the account row), so a job that awards points
 * waits for the deletion instead of inserting a ledger row behind it; the statistics row then goes with the account. Finalized leaderboard rows keep their entry with
 * the user reference cleared (P5-05). Order 12: after the media eraser (10) and before the check-in eraser (15), because
 * nothing here references check-ins and this keeps the ledger out of the way of the check-in deletes.
 */
@Component
@Order(12)
class PointsAccountEraser implements AccountDataEraser {

    private final PointRepository repository;

    PointsAccountEraser(PointRepository repository) {
        this.repository = repository;
    }

    @Override
    public void erase(UUID userId) {
        repository.deleteAllOf(userId);
    }
}
