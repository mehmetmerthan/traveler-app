package com.gezgin.moderation;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Feedback limits (prefix {@code gezgin.feedback}, BR-20.5). Not tunable BR-2 numbers, so typed configuration.
 *
 * @param perUserPerHour feedback messages one user may send per hour
 * @param perAddressPerHour feedback messages one client address may send per hour (counted first, D-050)
 */
@Validated
@ConfigurationProperties("gezgin.feedback")
public record FeedbackProperties(
        @Min(1) @DefaultValue("5") int perUserPerHour,
        @Min(1) @DefaultValue("30") int perAddressPerHour) {}
