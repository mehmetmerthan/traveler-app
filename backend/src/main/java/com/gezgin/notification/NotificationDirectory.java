package com.gezgin.notification;

import com.gezgin.notification.NotificationRepository.NotificationRow;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The public interface of the notification module for the modules that cause notifications (BR-15.1). The social and feed
 * events are turned into notifications by this module's own listeners; Phase 5 engines (badges, challenges, the monthly
 * close) call {@link #create} from their own transactions.
 */
@Component
public class NotificationDirectory {

    /**
     * A notification to create. Set the references that belong to the type (API_CONTRACT section 10, table of the eight
     * types) and leave the others null.
     *
     * @param recipientId who gets it
     * @param type what happened
     * @param actorId the user who caused it, for the types that have one
     * @param checkInId the check-in of CHECKIN_LIKED and CHECKIN_COMMENTED
     * @param commentId the comment of CHECKIN_COMMENTED
     * @param badgeId the badge of BADGE_EARNED, and of MONTHLY_CHAMPION when the champion badge exists
     * @param challengeId the challenge of CHALLENGE_COMPLETED
     * @param month {@code YYYY-MM} of MONTHLY_CHAMPION
     */
    public record NewNotification(UUID recipientId, NotificationType type, UUID actorId, UUID checkInId, UUID commentId,
            UUID badgeId, UUID challengeId, String month) {

        /** A notification about a user: NEW_FOLLOWER, FOLLOW_REQUEST, FOLLOW_REQUEST_ACCEPTED. */
        public static NewNotification aboutUser(UUID recipientId, NotificationType type, UUID actorId) {
            return new NewNotification(recipientId, type, actorId, null, null, null, null, null);
        }
    }

    private final NotificationRepository repository;
    private final PushDispatcher push;
    private final Clock clock;

    NotificationDirectory(NotificationRepository repository, PushDispatcher push, Clock clock) {
        this.repository = repository;
        this.push = push;
        this.clock = clock;
    }

    /**
     * Stores the notification in the caller's transaction and schedules its push for after the commit (BR-15.5, BR-15.6).
     * Nothing is created when actor and recipient are the same user (BR-15.2), or, for a type that only names a user, when the
     * recipient already has an unread notification of that type from that actor (a follow and unfollow loop must not
     * flood). The push is sent only when the recipient's preference for the type is on and a device is registered.
     *
     * @return the id, or empty when nothing was created
     * @throws IllegalArgumentException when the references do not fit the type (a programming error)
     * @throws IllegalTransactionStateException when no transaction is active. This method is deliberately not
     *     @Transactional: a database failure inside it must reach the caller (the listeners undo it with a savepoint) without a
     *     transaction proxy marking the whole business transaction rollback-only
     */
    public Optional<UUID> create(NewNotification n) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalTransactionStateException("a notification is created inside the transaction of its cause");
        }
        validate(n);
        if (n.actorId() != null && n.actorId().equals(n.recipientId())) {
            return Optional.empty();
        }
        if (n.type().target() == NotificationTarget.USER
                && repository.hasUnreadFromActor(n.recipientId(), n.type(), n.actorId())) {
            return Optional.empty();
        }
        UUID id = UUID.randomUUID();
        repository.insert(new NotificationRow(id, n.recipientId(), n.type(), n.actorId(), n.checkInId(), n.commentId(),
                n.badgeId(), n.challengeId(), n.month(), clock.instant().truncatedTo(ChronoUnit.MICROS), null));
        push.afterCommit(id);
        return Optional.of(id);
    }

    private static void validate(NewNotification n) {
        if (n.recipientId() == null || n.type() == null) {
            throw new IllegalArgumentException("recipient and type are required");
        }
        boolean ok = switch (n.type()) {
            case NEW_FOLLOWER, FOLLOW_REQUEST, FOLLOW_REQUEST_ACCEPTED -> n.actorId() != null && n.checkInId() == null
                    && n.commentId() == null;
            case CHECKIN_LIKED -> n.actorId() != null && n.checkInId() != null && n.commentId() == null;
            case CHECKIN_COMMENTED -> n.actorId() != null && n.checkInId() != null && n.commentId() != null;
            case BADGE_EARNED -> n.badgeId() != null;
            case CHALLENGE_COMPLETED -> n.challengeId() != null;
            case MONTHLY_CHAMPION -> n.month() != null && n.month().matches("\\d{4}-\\d{2}");
        };
        if (!ok) {
            throw new IllegalArgumentException("references do not fit " + n.type());
        }
    }
}
