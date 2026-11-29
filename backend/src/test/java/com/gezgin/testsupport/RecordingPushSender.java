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

    @Override
    public List<PushOutcome> send(List<PushMessage> messages) {
        RuntimeException error = failure;
        if (error != null) {
            throw error;
        }
        sent.addAll(messages);
        List<PushOutcome> outcomes = new ArrayList<>();
        for (PushMessage message : messages) {
            outcomes.add(new PushOutcome(message.token(), statusOf.apply(message.token())));
        }
        return outcomes;
    }

    public void reset() {
        sent.clear();
        failure = null;
        statusOf = token -> PushOutcome.Status.SENT;
    }
}
