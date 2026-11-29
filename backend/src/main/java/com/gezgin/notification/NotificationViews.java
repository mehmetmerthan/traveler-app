package com.gezgin.notification;

import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.feed.FeedViews.CommentView;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * GraphQL output types of the notification contract (API_CONTRACT section 10, "Notifications and push"). {@code badge}
 * and {@code challenge} are not components: the gamification module resolves {@code badge} from {@code badgeId} (not a schema
 * field) and the gamification module resolves {@code challenge} from {@code challengeId}.
 */
public final class NotificationViews {

    private NotificationViews() {}

    /** {@code Notification}: one flat type for all eight types; references that do not belong to the type are null. */
    public record NotificationView(
            UUID id,
            NotificationType type,
            NotificationTarget target,
            UserView actor,
            CheckInView checkIn,
            CommentView comment,
            String month,
            UUID badgeId,
            UUID challengeId,
            Instant createdAt,
            Instant readAt,
            boolean isRead) {}

    /** {@code NotificationEdge}. */
    public record NotificationEdgeView(String cursor, NotificationView node) {}

    /** {@code NotificationConnection}. */
    public record NotificationConnectionView(List<NotificationEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code MarkNotificationReadPayload}. */
    public record MarkNotificationReadPayloadView(NotificationView notification, int unreadCount) {}

    /** {@code MarkAllNotificationsReadPayload}. */
    public record MarkAllNotificationsReadPayloadView(int unreadCount) {}
}
