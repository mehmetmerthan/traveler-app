package com.gezgin.common.mail;

import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Delivers a message through the port and swallows delivery failures: mail never corrupts data. */
public final class MailDispatcher {

    private static final Logger LOG = LoggerFactory.getLogger(MailDispatcher.class);

    private final MailSender sender;
    private final Executor executor;

    MailDispatcher(MailSender sender, Executor executor) {
        this.sender = sender;
        this.executor = executor;
    }

    /** Sends the message; call this only after the transaction that caused it has committed. */
    public void dispatch(MailMessage message) {
        executor.execute(() -> {
            try {
                sender.send(message);
            } catch (RuntimeException e) {
                // The exception text may echo the address; log only its type.
                LOG.warn("Mail delivery failed ({})", e.getClass().getSimpleName());
            }
        });
    }
}
