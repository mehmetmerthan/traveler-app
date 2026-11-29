package com.gezgin.social;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Static social configuration (prefix {@code gezgin.social}). Not tunable BR-2 numbers, so typed configuration.
 *
 * @param searchesPerUserPerMinute {@code searchUsers} requests per user per minute (RATE_LIMITED), counted after validation
 */
@Validated
@ConfigurationProperties("gezgin.social")
public record SocialProperties(
        @Min(1) @Max(100000) @DefaultValue("60") int searchesPerUserPerMinute) {}
