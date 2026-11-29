package com.gezgin.notification;

/** The kinds of notification a user can receive (BR-15.1, PRD section 23). The names are the GraphQL enum values. */
public enum NotificationType {
    NEW_FOLLOWER(NotificationTarget.USER),
    FOLLOW_REQUEST(NotificationTarget.USER),
    FOLLOW_REQUEST_ACCEPTED(NotificationTarget.USER),
    CHECKIN_LIKED(NotificationTarget.CHECKIN),
    CHECKIN_COMMENTED(NotificationTarget.CHECKIN),
    BADGE_EARNED(NotificationTarget.BADGE),
    CHALLENGE_COMPLETED(NotificationTarget.CHALLENGE),
    MONTHLY_CHAMPION(NotificationTarget.LEADERBOARD);

    private final NotificationTarget target;

    NotificationType(NotificationTarget target) {
        this.target = target;
    }

    /** The screen a notification of this type opens (NTF-4). */
    public NotificationTarget target() {
        return target;
    }
}
