package com.gezgin.gamification;

import com.gezgin.checkin.CheckInCreated;
import com.gezgin.checkin.CheckInDeleted;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * BR-5 steps 6 and 7 and BR-6.6: the challenges of a check-in. A plain synchronous listener, so everything it writes joins the
 * transaction of the check-in or of its deletion and an exception rolls the whole thing back (D-060). It runs after the points
 * ({@link GamificationOrder#POINTS}) and the badges ({@link GamificationOrder#BADGES}) of the same check-in, because the badge
 * rules count what was just earned.
 */
@Component
class CheckInChallengeListener {

    private final ChallengeEngine engine;

    CheckInChallengeListener(ChallengeEngine engine) {
        this.engine = engine;
    }

    @EventListener
    @Order(GamificationOrder.CHALLENGES)
    void onCreated(CheckInCreated event) {
        engine.onCheckInCreated(event);
    }

    @EventListener
    @Order(GamificationOrder.CHALLENGES)
    void onDeleted(CheckInDeleted event) {
        engine.onCheckInDeleted(event);
    }
}
