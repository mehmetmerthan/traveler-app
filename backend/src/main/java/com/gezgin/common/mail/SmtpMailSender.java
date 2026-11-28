package com.gezgin.common.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** SMTP adapter on Spring Mail; host, credentials and TLS come from {@code spring.mail.*}. */
final class SmtpMailSender implements MailSender {

    private final JavaMailSender delegate;
    private final String from;

    SmtpMailSender(JavaMailSender delegate, String from) {
        this.delegate = delegate;
        this.from = from;
    }

    @Override
    public void send(MailMessage message) {
        try {
            MimeMessage mime = delegate.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.text(), false);
            delegate.send(mime);
        } catch (MessagingException e) {
            throw new IllegalStateException("Mail could not be built", e);
        }
    }
}
