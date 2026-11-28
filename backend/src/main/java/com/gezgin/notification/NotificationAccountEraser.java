package com.gezgin.notification;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Account deletion (BR-16.11): removes the notification preferences of the user. */
@Component
@Order(30)
class NotificationAccountEraser implements AccountDataEraser {

    private final NotificationPreferenceService preferences;

    NotificationAccountEraser(NotificationPreferenceService preferences) {
        this.preferences = preferences;
    }

    @Override
    public void erase(UUID userId) {
        preferences.erase(userId);
    }
}
