package com.gezgin.notification;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The default adapter: delivers nothing and logs how many messages it was given (no token, no text). */
class LoggingPushSender implements PushSender {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public List<PushOutcome> send(List<PushMessage> messages) {
        LOG.info("Push (log adapter): {} message(s) not sent", messages.size());
        return messages.stream().map(m -> new PushOutcome(m.token(), PushOutcome.Status.SENT)).toList();
    }
}
