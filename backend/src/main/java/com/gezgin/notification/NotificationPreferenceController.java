package com.gezgin.notification;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.notification.NotificationPreferenceService.Preference;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

/** Resolvers of the notification preference operations (BR-15.5). Both need a signed-in user. */
@Controller
@Validated
class NotificationPreferenceController {

    /** {@code UpdateNotificationPreferenceInput}. */
    record UpdateNotificationPreferenceInput(@NotNull NotificationType type, @NotNull Boolean pushEnabled) {}

    /** {@code NotificationPreferencesPayload}. */
    record NotificationPreferencesPayload(List<Preference> preferences) {}

    private final NotificationPreferenceService preferences;

    NotificationPreferenceController(NotificationPreferenceService preferences) {
        this.preferences = preferences;
    }

    @QueryMapping
    List<Preference> notificationPreferences() {
        return preferences.all(CurrentUser.require().userId());
    }

    @MutationMapping
    NotificationPreferencesPayload updateNotificationPreference(
            @Argument @Valid UpdateNotificationPreferenceInput input) {
        return new NotificationPreferencesPayload(
                preferences.set(CurrentUser.require().userId(), input.type(), input.pushEnabled()));
    }
}
