package com.gezgin.social;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9, D-049): removes the follows, requests and blocks of the user and
 * corrects the follower and following counters of the other users in the same transaction. It runs after the check-in
 * eraser (15) and the profile eraser (20) and before notifications (30): it needs nothing of them and nothing needs it,
 * and the likes and comments of Phase 4 will be erased before the check-ins (their counters sit on check-ins of
 * other users).
 */
@Component
@Order(25)
class SocialAccountEraser implements AccountDataEraser {

    private final SocialGraph graph;

    SocialAccountEraser(SocialGraph graph) {
        this.graph = graph;
    }

    @Override
    public void prepare(UUID userId) {
        graph.beforeErase();
    }

    @Override
    public void erase(UUID userId) {
        graph.erase(userId);
    }
}
