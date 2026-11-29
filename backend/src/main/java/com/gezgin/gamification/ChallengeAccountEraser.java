package com.gezgin.gamification;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9): removes the challenge progress of the user. Nothing here touches another
 * user's row. Like the points and badge erasers it first takes the account and statistics row locks of the user (DATA_MODEL
 * section 10 order; the deletion already holds the account row), so a check-in that completes a challenge waits for the deletion
 * instead of inserting behind it. Order 14: after the badge eraser (13) and before the check-in eraser (15). The instances and
 * templates are not user data and stay; notifications about challenges go with the notification eraser.
 */
@Component
@Order(14)
class ChallengeAccountEraser implements AccountDataEraser {

    private final ChallengeRepository repository;
    private final PointRepository points;

    ChallengeAccountEraser(ChallengeRepository repository, PointRepository points) {
        this.repository = repository;
        this.points = points;
    }

    @Override
    public void erase(UUID userId) {
        points.lockStats(userId);
        repository.deleteOf(userId);
    }
}
