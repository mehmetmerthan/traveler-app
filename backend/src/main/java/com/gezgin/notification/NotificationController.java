package com.gezgin.notification;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.security.AuthenticatedUser;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.identity.DevicePlatform;
import com.gezgin.identity.Payloads.SuccessPayload;
import com.gezgin.notification.NotificationViews.MarkAllNotificationsReadPayloadView;
import com.gezgin.notification.NotificationViews.MarkNotificationReadPayloadView;
import com.gezgin.notification.NotificationViews.NotificationConnectionView;
import com.gezgin.notification.NotificationViews.NotificationView;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the notification list and push registration (API_CONTRACT section 10, "Notifications and push"). Thin: the
 * rules are in {@link NotificationService} and {@link PushTokenService}. None is public, so anonymous callers are answered
 * UNAUTHENTICATED before a resolver runs.
 */
@Controller
class NotificationController {

    private final NotificationService notifications;
    private final PushTokenService tokens;

    NotificationController(NotificationService notifications, PushTokenService tokens) {
        this.notifications = notifications;
        this.tokens = tokens;
    }


    /** {@code MarkNotificationReadInput}. */
    record MarkNotificationReadInput(String notificationId) {}

    /** {@code RegisterPushTokenInput}. */
    record RegisterPushTokenInput(String token, DevicePlatform platform) {}

    /** {@code UnregisterPushTokenInput}. */
    record UnregisterPushTokenInput(String token) {}

    @QueryMapping
    NotificationConnectionView notifications(@Argument Integer first, @Argument String after) {
        return notifications.list(CurrentUser.require().userId(), first, after);
    }

    @QueryMapping
    NotificationView notification(@Argument String id) {
        return notifications.get(CurrentUser.require().userId(), id);
    }

    @QueryMapping
    int unreadNotificationCount() {
        return notifications.unreadCount(CurrentUser.require().userId());
    }

    @MutationMapping
    MarkNotificationReadPayloadView markNotificationRead(@Argument MarkNotificationReadInput input) {
        UUID viewer = CurrentUser.require().userId();
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        return notifications.markRead(viewer, input.notificationId());
    }

    @MutationMapping
    MarkAllNotificationsReadPayloadView markAllNotificationsRead() {
        return notifications.markAllRead(CurrentUser.require().userId());
    }

    @MutationMapping
    SuccessPayload registerPushToken(@Argument RegisterPushTokenInput input) {
        AuthenticatedUser user = CurrentUser.require();
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        tokens.register(user.userId(), user.sessionId(), input.token(), input.platform());
        return new SuccessPayload(true);
    }

    @MutationMapping
    SuccessPayload unregisterPushToken(@Argument UnregisterPushTokenInput input) {
        UUID viewer = CurrentUser.require().userId();
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        tokens.unregister(viewer, input.token());
        return new SuccessPayload(true);
    }

    /** {@code Notification.badge}: null until Phase 5 (BADGE_EARNED, MONTHLY_CHAMPION). */
    @SchemaMapping(typeName = "Notification", field = "badge")
    Object badge(NotificationView notification) {
        return null;
    }

    /** {@code Notification.challenge}: null until Phase 5 (CHALLENGE_COMPLETED). */
    @SchemaMapping(typeName = "Notification", field = "challenge")
    Object challenge(NotificationView notification) {
        return null;
    }
}
