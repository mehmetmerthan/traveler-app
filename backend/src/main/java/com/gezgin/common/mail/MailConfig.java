package com.gezgin.common.mail;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

/** Selects the mail adapter by {@code gezgin.mail.transport}. */
@Configuration(proxyBeanMethods = false)
class MailConfig {

    @Bean
    @ConditionalOnProperty(name = "gezgin.mail.transport", havingValue = "smtp", matchIfMissing = true)
    MailSender smtpMailSender(JavaMailSender javaMailSender, MailProperties properties) {
        return new SmtpMailSender(javaMailSender, properties.from());
    }

    @Bean
    @ConditionalOnProperty(name = "gezgin.mail.transport", havingValue = "memory")
    InMemoryMailSender inMemoryMailSender() {
        return new InMemoryMailSender();
    }

    /** Runs mail deliveries; direct execution when {@code gezgin.mail.async=false}. */
    @Bean
    MailDispatcher mailDispatcher(MailSender sender, MailProperties properties) {
        Executor executor = properties.async() ? Executors.newVirtualThreadPerTaskExecutor() : Runnable::run;
        return new MailDispatcher(sender, executor);
    }
}
