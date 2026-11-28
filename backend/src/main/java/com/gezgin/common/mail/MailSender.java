package com.gezgin.common.mail;

/** Port for outgoing email (ARCHITECTURE section 7). Adapters: SMTP (Mailpit in development), in-memory (tests). */
public interface MailSender {

    /** Sends the message; implementations throw a runtime exception when delivery fails. */
    void send(MailMessage message);
}
