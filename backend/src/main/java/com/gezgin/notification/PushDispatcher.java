package com.gezgin.notification;

import com.gezgin.common.i18n.Language;
import com.gezgin.identity.AccountDirectory;
import com.gezgin.notification.NotificationRepository.NotificationRow;
import com.gezgin.notification.PushOutcome.Status;
import com.gezgin.profile.ProfileDirectory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Push delivery of a stored notification (BR-15.5, BR-15.6). {@link #afterCommit} is called inside the business transaction
 * and delivers only once that transaction has committed (never inside it, so a push cannot hold a lock or roll anything
 * back). Delivery reads what it needs in a transaction of its own, applies the recipient's preference for the type, sends
 * to every registered token, and removes tokens the push service reports as gone. Whatever goes wrong here is logged by
 * type and swallowed: a push problem never reaches the business operation.
 */
@Component
class PushDispatcher {

    private static final Logger LOG = LoggerFactory.getLogger(PushDispatcher.class);

    private record Plan(UUID recipientId, List<PushMessage> messages) {}

    private final PushSender sender;
    private final NotificationRepository repository;
    private final NotificationPreferenceService preferences;
    private final AccountDirectory accounts;
    private final ProfileDirectory profiles;
    private final TransactionTemplate transaction;
    private final Executor executor;
    private final PushReceiptService receipts;

    PushDispatcher(PushSender sender, NotificationRepository repository, NotificationPreferenceService preferences,
            AccountDirectory accounts, ProfileDirectory profiles, PlatformTransactionManager transactionManager,
            PushExecutor executor, PushReceiptService receipts) {
        this.receipts = receipts;
        this.sender = sender;
        this.repository = repository;
        this.preferences = preferences;
        this.accounts = accounts;
        this.profiles = profiles;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.executor = executor;
    }

    /** Delivers the push of the notification after the current transaction commits (at once when there is none). */
    void afterCommit(UUID notificationId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.execute(() -> deliver(notificationId));
                }
            });
        } else {
            executor.execute(() -> deliver(notificationId));
        }
    }

    void deliver(UUID notificationId) {
        try {
            Plan plan = transaction.execute(status -> plan(notificationId));
            if (plan == null) {
                return;
            }
            List<PushOutcome> outcomes = sender.send(plan.messages());
            List<String> gone = new ArrayList<>();
            for (PushOutcome outcome : outcomes) {
                if (outcome.status() == Status.DEVICE_NOT_REGISTERED) {
                    gone.add(outcome.token());
                }
            }
            if (!gone.isEmpty()) {
                transaction.executeWithoutResult(status -> gone.forEach(t -> repository.deleteToken(t, plan.recipientId())));
            }
            receipts.remember(outcomes);
        } catch (RuntimeException e) {
            // The text of an exception may echo a token or a message: log the type only.
            LOG.warn("Push delivery failed ({})", e.getClass().getSimpleName());
        }
    }

    /** What to send, or null when nothing is to be sent (no such notification, push off, no device, actor hidden). */
    private Plan plan(UUID notificationId) {
        Optional<NotificationRow> found = repository.find(notificationId);
        if (found.isEmpty()) {
            return null;
        }
        NotificationRow row = found.get();
        if (!preferences.isPushEnabled(row.recipientId(), row.type())) {
            return null;
        }
        List<String> tokens = repository.tokensOf(row.recipientId());
        if (tokens.isEmpty()) {
            return null;
        }
        String actorName = null;
        if (row.actorId() != null) {
            // The actor as the recipient sees them: a blocked or suspended actor yields no push (when in doubt, hide).
            actorName = profiles.user(row.recipientId(), row.actorId()).map(u -> u.firstName()).orElse(null);
            if (actorName == null) {
                return null;
            }
        }
        Language language = accounts.view(row.recipientId()).map(a -> a.language()).orElse(Language.TR);
        PushTexts.Text text = PushTexts.of(row.type(), language, actorName);
        Map<String, String> data = Map.of("notificationId", row.id().toString(), "type", row.type().name());
        List<PushMessage> messages = tokens.stream()
                .map(token -> new PushMessage(token, text.title(), text.body(), data)).toList();
        return new Plan(row.recipientId(), messages);
    }
}
