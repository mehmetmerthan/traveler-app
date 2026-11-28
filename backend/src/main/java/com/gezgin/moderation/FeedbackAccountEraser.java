package com.gezgin.moderation;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11): feedback is free text the user wrote and may contain personal data, so it is
 * deleted with the account rather than kept with the user reference cleared.
 */
@Component
@Order(40)
class FeedbackAccountEraser implements AccountDataEraser {

    private final FeedbackService feedback;

    FeedbackAccountEraser(FeedbackService feedback) {
        this.feedback = feedback;
    }

    @Override
    public void erase(UUID userId) {
        feedback.erase(userId);
    }
}
