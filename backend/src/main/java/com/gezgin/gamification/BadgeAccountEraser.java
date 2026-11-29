package com.gezgin.gamification;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9): removes the earned badges of the user, monthly winner badges
 * included. Nothing here touches another user's row and no counter of another user needs a correction. Like the points
 * eraser it first takes the account and statistics row locks of the user (DATA_MODEL section 10 order; the deletion already
 * holds the account row), so a job that grants a badge waits for the deletion instead of inserting behind it. Order 13: after
 * the points eraser (12) and before the check-in eraser (15), because {@code earned_badge.source_checkin_id} refers to
 * check-ins and the rows are gone before those are deleted.
 */
@Component
@Order(13)
class BadgeAccountEraser implements AccountDataEraser {

    private final BadgeRepository repository;
    private final PointRepository points;

    BadgeAccountEraser(BadgeRepository repository, PointRepository points) {
        this.repository = repository;
        this.points = points;
    }

    @Override
    public void erase(UUID userId) {
        points.lockStats(userId);
        repository.deleteEarnedOf(userId);
    }
}
