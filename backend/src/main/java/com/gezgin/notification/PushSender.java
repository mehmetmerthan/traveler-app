package com.gezgin.notification;

import java.util.List;
import java.util.Map;

/**
 * The port of push delivery (BR-15.6, ARCHITECTURE section 7, D-014). Adapters: {@link LoggingPushSender} (default) and
 * {@link ExpoPushSender}. A sender reports a problem as an outcome, or by throwing; the caller ({@link PushDispatcher})
 * treats both as "not delivered" and never lets them reach the business operation.
 */
public interface PushSender {

    /** Sends the messages and answers one outcome per message, in the same order. */
    List<PushOutcome> send(List<PushMessage> messages);

    /**
     * The delivery results ("receipts") of earlier messages, by receipt id (D-071). Only ids whose result is known are in the
     * answer: a missing id is "not ready yet". The status is {@code SENT} (handed to the device network),
     * {@code DEVICE_NOT_REGISTERED} or {@code FAILED}. The default knows no receipts.
     */
    default Map<String, PushOutcome.Status> receipts(List<String> receiptIds) {
        return Map.of();
    }
}
