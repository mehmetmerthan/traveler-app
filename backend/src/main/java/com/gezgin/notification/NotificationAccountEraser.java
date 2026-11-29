package com.gezgin.notification;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL sections 9 and 10): removes the notification preferences of the user, the
 * notifications the user received or caused, the like-notification memory and the push tokens.
 *
 * <p>Order 30, after the social (25), feed (26) and check-in (15) erasers. It changes no counter and takes no row lock on an
 * account, statistics or check-in row, only deletes rows of its own tables by key, so it cannot take part in a lock cycle
 * of the lock order in DATA_MODEL section 10; the notifications on check-ins that were deleted earlier have gone through the
 * foreign key cascade already.
 */
@Component
@Order(30)
class NotificationAccountEraser implements AccountDataEraser {

    private final NotificationPreferenceService preferences;
    private final NotificationRepository repository;

    NotificationAccountEraser(NotificationPreferenceService preferences, NotificationRepository repository) {
        this.preferences = preferences;
        this.repository = repository;
    }

    @Override
    public void erase(UUID userId) {
        preferences.erase(userId);
        repository.eraseUser(userId);
    }
}
