package com.gezgin.common.mail;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Outgoing mail settings (prefix {@code gezgin.mail}). SMTP host, port and credentials are the
 * standard {@code spring.mail.*} properties, supplied through environment variables in production.
 *
 * @param transport {@code smtp} (default) or {@code memory} (tests: messages are kept in memory)
 * @param from sender address of every message
 * @param async send on a separate thread after the transaction, so the response time does not
 *     depend on the mail server (and does not reveal whether a mail was sent)
 */
@Validated
@ConfigurationProperties("gezgin.mail")
public record MailProperties(
        @NotBlank @DefaultValue("smtp") String transport,
        @NotBlank @DefaultValue("no-reply@gezgin.local") String from,
        @DefaultValue("true") boolean async) {}
