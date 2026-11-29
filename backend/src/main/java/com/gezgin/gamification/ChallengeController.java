package com.gezgin.gamification;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.gamification.GamificationViews.ChallengeView;
import com.gezgin.notification.NotificationViews.NotificationView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.BatchMapping;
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
     * notification is always the viewer's own, so this is the viewer's own challenge. Batched (P6-02 MINOR-6): one read for
     * every notification of the page, so the number of statements does not grow with the page.
     */
    @BatchMapping(typeName = "Notification", field = "challenge")
    Map<NotificationView, ChallengeView> notificationChallenge(List<NotificationView> notifications) {
        List<UUID> ids = notifications.stream().map(NotificationView::challengeId).filter(Objects::nonNull).distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, ChallengeView> byId = new HashMap<>();
        queries.completed(CurrentUser.require().userId(), ids).forEach(view -> byId.put(view.id(), view));
        Map<NotificationView, ChallengeView> result = new HashMap<>();
        for (NotificationView notification : notifications) {
            ChallengeView view = notification.challengeId() == null ? null : byId.get(notification.challengeId());
            if (view != null) {
                result.put(notification, view);
            }
        }
        return result;
    }
}
