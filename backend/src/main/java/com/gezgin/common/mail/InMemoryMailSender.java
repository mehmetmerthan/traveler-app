package com.gezgin.common.mail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Local adapter that keeps every message in memory so tests can read the codes they contain. */
public final class InMemoryMailSender implements MailSender {

    private final List<MailMessage> sent = new CopyOnWriteArrayList<>();
    private volatile boolean failing;

    @Override
    public void send(MailMessage message) {
        if (failing) {
            throw new IllegalStateException("Simulated mail failure");
        }
        sent.add(message);
    }

    /** Messages sent so far, oldest first. */
    public List<MailMessage> sent() {
        return List.copyOf(sent);
    }

    /** Makes every later send fail (tests of mail-failure handling). */
    public void failSending(boolean failing) {
        this.failing = failing;
    }

    /** Forgets the messages and stops simulating failures. */
    public void clear() {
        sent.clear();
        failing = false;
    }
}
