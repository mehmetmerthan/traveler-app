package com.gezgin.notification;

import com.gezgin.feed.CheckInLiked;
import com.gezgin.feed.CheckInUnliked;
import com.gezgin.feed.CommentAdded;
import com.gezgin.identity.SessionsRevoked;
import com.gezgin.notification.NotificationDirectory.NewNotification;
import com.gezgin.social.FollowCreated;
import com.gezgin.social.FollowRequestAccepted;
import com.gezgin.social.FollowRequestCreated;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Turns the social and feed events into notifications (BR-15.1, BR-14.2, BR-14.6) and removes push tokens of ended sessions
 * (BR-16.9). The events are published inside the business transaction and the listeners run in it, so an exception would
 * roll the business operation back. Each notification is therefore created in a nested transaction (a savepoint): a problem
 * undoes only the notification and is logged by type, and the business operation commits. The push itself happens after the
 * commit ({@link PushDispatcher}).
 */
@Component
class NotificationListeners {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationListeners.class);

    private final NotificationDirectory directory;
    private final NotificationRepository repository;
    private final NotificationProperties properties;

    NotificationListeners(NotificationDirectory directory, NotificationRepository repository,
            NotificationProperties properties) {
        this.directory = directory;
        this.repository = repository;
        this.properties = properties;
    }

    private void safely(String what, Runnable action) {
        repository.savepoint();
        try {
            action.run();
            repository.releaseSavepoint();
        } catch (RuntimeException e) {
            repository.rollbackToSavepoint();
            LOG.warn("Notification handling failed for {} ({})", what, e.getClass().getSimpleName());
        }
    }

    @EventListener
    void on(FollowCreated event) {
        safely("NEW_FOLLOWER", () -> directory.create(
                NewNotification.aboutUser(event.followeeId(), NotificationType.NEW_FOLLOWER, event.followerId())));
    }

    @EventListener
    void on(FollowRequestCreated event) {
        safely("FOLLOW_REQUEST", () -> directory.create(
                NewNotification.aboutUser(event.targetId(), NotificationType.FOLLOW_REQUEST, event.requesterId())));
    }

    @EventListener
    void on(FollowRequestAccepted event) {
        safely("FOLLOW_REQUEST_ACCEPTED", () -> directory.create(NewNotification.aboutUser(event.requesterId(),
                NotificationType.FOLLOW_REQUEST_ACCEPTED, event.targetId())));
    }

    /**
     * BR-14.2: a like notifies the owner, but not again within {@code likeRenotifyHours} of the last notification that this
     * liker caused on this check-in. The memory lives in {@code checkin_like_notice}, because an unlike deletes the like row.
     */
    @EventListener
    void on(CheckInLiked event) {
        safely("CHECKIN_LIKED", () -> {
            boolean due = repository.claimLikeNotice(event.checkInId(), event.likerId(), event.at(),
                    event.at().minus(properties.likeRenotifyHours(), ChronoUnit.HOURS));
            if (due) {
                directory.create(new NewNotification(event.ownerId(), NotificationType.CHECKIN_LIKED, event.likerId(),
                        event.checkInId(), null, null, null, null));
            }
        });
    }

    /** BR-14.2: unliking removes the notification of that like while it is unread. The memory stays. */
    @EventListener
    void on(CheckInUnliked event) {
        safely("CHECKIN_UNLIKED", () -> repository.deleteUnreadLike(event.ownerId(), event.likerId(), event.checkInId()));
    }

    @EventListener
    void on(CommentAdded event) {
        safely("CHECKIN_COMMENTED", () -> directory.create(new NewNotification(event.ownerId(),
                NotificationType.CHECKIN_COMMENTED, event.authorId(), event.checkInId(), event.commentId(), null, null,
                null)));
    }

    /** BR-16.9: the push tokens registered by an ended session are removed with it. */
    @EventListener
    void on(SessionsRevoked event) {
        if (event.familyId() != null) {
            repository.deleteTokensOfFamily(event.familyId());
        } else {
            repository.deleteTokensOfUserExcept(event.userId(), event.exceptFamilyId());
        }
    }
}
