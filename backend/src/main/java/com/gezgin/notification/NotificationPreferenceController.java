package com.gezgin.notification;

import com.gezgin.common.error.NotImplementedException;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/** Contract stubs of the notification preference operations (BR-15.5). Replaced by P2-05. */
@Controller
class NotificationPreferenceController {

    @QueryMapping
    List<Object> notificationPreferences() {
        throw new NotImplementedException("notificationPreferences");
    }

    @MutationMapping
    Object updateNotificationPreference(@Argument Object input) {
        throw new NotImplementedException("updateNotificationPreference");
    }
}
