package com.gezgin.notification;

/** The kinds of notification a user can receive (BR-15.1, PRD section 23). The names are the GraphQL enum values. */
public enum NotificationType {
    NEW_FOLLOWER,
    FOLLOW_REQUEST,
    FOLLOW_REQUEST_ACCEPTED,
    CHECKIN_LIKED,
    CHECKIN_COMMENTED,
    BADGE_EARNED,
    CHALLENGE_COMPLETED,
    MONTHLY_CHAMPION
}
