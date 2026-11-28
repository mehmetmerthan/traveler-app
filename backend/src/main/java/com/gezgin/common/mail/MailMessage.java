package com.gezgin.common.mail;

/** A plain-text email. The body may contain a one-time code, so {@link #toString()} never prints it. */
public record MailMessage(String to, String subject, String text) {

    @Override
    public String toString() {
        return "MailMessage[subject=" + subject + "]";
    }
}
