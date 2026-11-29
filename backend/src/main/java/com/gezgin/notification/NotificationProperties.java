package com.gezgin.notification;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Notification settings (prefix {@code gezgin.notification}).
 *
 * @param likeRenotifyHours BR-14.2: a like of the same check-in by the same user does not notify again within this many hours
 *     of the last notification it caused
 * @param registerPerHour how many times one user may call {@code registerPushToken} per hour (the app calls it at start-up)
 */
@Validated
@ConfigurationProperties("gezgin.notification")
public record NotificationProperties(
        @DefaultValue("24") @Min(1) int likeRenotifyHours,
        @DefaultValue("30") @Min(1) int registerPerHour) {}
