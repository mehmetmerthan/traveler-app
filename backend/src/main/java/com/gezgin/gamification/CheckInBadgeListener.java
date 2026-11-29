package com.gezgin.gamification;

import com.gezgin.checkin.CheckInCreated;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * BR-5 step 5: the badges of a check-in. A plain synchronous listener, so everything it writes joins the transaction of
 * the check-in and an exception rolls the whole check-in back (D-060). It runs after the points of the check-in itself
 * ({@link GamificationOrder#POINTS}) and before the challenges ({@link GamificationOrder#CHALLENGES}), which may call
 * {@link BadgeEngine#reevaluate} once when they granted a badge (BR-5 step 7).
 *
 * <p>Badges are never revoked, so there is no listener of {@code CheckInDeleted} (BR-6.5).
 */
@Component
class CheckInBadgeListener {

    private final BadgeEngine engine;

    CheckInBadgeListener(BadgeEngine engine) {
        this.engine = engine;
    }

    @EventListener
    @Order(GamificationOrder.BADGES)
    void onCreated(CheckInCreated event) {
        engine.evaluateCheckIn(event);
    }
}
