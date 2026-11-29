package com.gezgin.notification;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.identity.DevicePlatform;
import com.gezgin.identity.Payloads.SuccessPayload;
import com.gezgin.notification.NotificationViews.MarkAllNotificationsReadPayloadView;
import com.gezgin.notification.NotificationViews.MarkNotificationReadPayloadView;
import com.gezgin.notification.NotificationViews.NotificationConnectionView;
import com.gezgin.notification.NotificationViews.NotificationView;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolvers of the notification list and push registration (API_CONTRACT section 10, "Notifications and push").
 * P4-04 replaces every body; until then each answers NOT_IMPLEMENTED. None is public.
 */
@Controller
class NotificationController {

    /** {@code MarkNotificationReadInput}. */
    record MarkNotificationReadInput(String notificationId) {}

    /** {@code RegisterPushTokenInput}. */
    record RegisterPushTokenInput(String token, DevicePlatform platform) {}

    /** {@code UnregisterPushTokenInput}. */
    record UnregisterPushTokenInput(String token) {}

    @QueryMapping
    NotificationConnectionView notifications(@Argument Integer first, @Argument String after) {
        throw new NotImplementedException("notifications");
    }

    @QueryMapping
    NotificationView notification(@Argument String id) {
        throw new NotImplementedException("notification");
    }

    @QueryMapping
    int unreadNotificationCount() {
        throw new NotImplementedException("unreadNotificationCount");
    }

    @MutationMapping
    MarkNotificationReadPayloadView markNotificationRead(@Argument MarkNotificationReadInput input) {
        throw new NotImplementedException("markNotificationRead");
    }

    @MutationMapping
    MarkAllNotificationsReadPayloadView markAllNotificationsRead() {
        throw new NotImplementedException("markAllNotificationsRead");
    }

    @MutationMapping
    SuccessPayload registerPushToken(@Argument RegisterPushTokenInput input) {
        throw new NotImplementedException("registerPushToken");
    }

    @MutationMapping
    SuccessPayload unregisterPushToken(@Argument UnregisterPushTokenInput input) {
        throw new NotImplementedException("unregisterPushToken");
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
