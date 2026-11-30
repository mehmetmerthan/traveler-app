package com.gezgin.testsupport;

import com.gezgin.notification.PushMessage;
import com.gezgin.notification.PushOutcome;
import com.gezgin.notification.PushSender;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The push sender of integration tests: records every message and can be told to fail or to report tokens as gone. It
 * replaces the logging adapter in the {@code probe} profile; no test reaches a real push service.
 */
@Component
@Primary
@Profile("probe")
public class RecordingPushSender implements PushSender {

    public final List<PushMessage> sent = new CopyOnWriteArrayList<>();
    /** When set, every call throws this. */
    public volatile RuntimeException failure;
    /** When set, answers the status of each token (default SENT). */
    public volatile Function<String, PushOutcome.Status> statusOf = token -> PushOutcome.Status.SENT;
    /** When set, answers the receipt id of each sent message (default none). */
    public volatile Function<String, String> receiptIdOf = token -> null;
    /** The receipts answered by {@link #receipts}, by receipt id. */
    public final java.util.Map<String, PushOutcome.Status> receiptStatuses = new java.util.concurrent.ConcurrentHashMap<>();
    /** The ids asked for at each {@link #receipts} call. */
    public final List<List<String>> receiptRequests = new CopyOnWriteArrayList<>();

    @Override
    public List<PushOutcome> send(List<PushMessage> messages) {
        RuntimeException error = failure;
        if (error != null) {
            throw error;
        }
        sent.addAll(messages);
        List<PushOutcome> outcomes = new ArrayList<>();
        for (PushMessage message : messages) {
            outcomes.add(new PushOutcome(message.token(), statusOf.apply(message.token()), receiptIdOf.apply(message.token())));
        }
        return outcomes;
    }

    @Override
    public java.util.Map<String, PushOutcome.Status> receipts(List<String> receiptIds) {
        receiptRequests.add(List.copyOf(receiptIds));
        java.util.Map<String, PushOutcome.Status> answer = new java.util.HashMap<>();
        for (String id : receiptIds) {
            if (receiptStatuses.containsKey(id)) {
                answer.put(id, receiptStatuses.get(id));
            }
        }
        return answer;
    }

    public void reset() {
        sent.clear();
        failure = null;
        statusOf = token -> PushOutcome.Status.SENT;
        receiptIdOf = token -> null;
        receiptStatuses.clear();
        receiptRequests.clear();
    }
}
