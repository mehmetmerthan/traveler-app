package com.gezgin.gamification;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.gamification.GamificationViews.ChallengeView;
import com.gezgin.notification.NotificationViews.NotificationView;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/** Resolvers that embed a challenge in the types of other modules (API_CONTRACT section 10): the challenge of a notification. */
@Controller
class ChallengeController {

    private final ChallengeQueries queries;

    ChallengeController(ChallengeQueries queries) {
        this.queries = queries;
    }

    /**
     * {@code Notification.challenge}: the challenge of a CHALLENGE_COMPLETED notification with the viewer's progress in it. A
     * notification is always the viewer's own, so this is the viewer's own challenge.
     */
    @SchemaMapping(typeName = "Notification", field = "challenge")
    ChallengeView notificationChallenge(NotificationView notification) {
        return notification.challengeId() == null ? null
                : queries.forNotification(CurrentUser.require().userId(), notification.challengeId());
    }
}
