package com.gezgin.notification;

import java.util.List;

/**
 * The port of push delivery (BR-15.6, ARCHITECTURE section 7, D-014). Adapters: {@link LoggingPushSender} (default) and
 * {@link ExpoPushSender}. A sender reports a problem as an outcome, or by throwing; the caller ({@link PushDispatcher})
 * treats both as "not delivered" and never lets them reach the business operation.
 */
public interface PushSender {

    /** Sends the messages and answers one outcome per message, in the same order. */
    List<PushOutcome> send(List<PushMessage> messages);
}
