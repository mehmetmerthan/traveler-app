package com.gezgin.notification;

import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Push delivery settings (prefix {@code gezgin.push}, docs/ops/PUSH.md).
 *
 * @param sender {@code log} (default: messages are only logged) or {@code expo} (the Expo push service)
 * @param async deliver on a separate thread after the commit, so the response time does not depend on the push service
 * @param expo settings of the Expo adapter, used only when {@code sender} is {@code expo}
 */
@Validated
@ConfigurationProperties("gezgin.push")
public record PushProperties(
        @NotBlank @DefaultValue("log") String sender,
        @DefaultValue("true") boolean async,
        @DefaultValue Expo expo,
        @DefaultValue Receipts receipts) {

    /**
     * The follow-up of accepted pushes (D-071).
     *
     * @param delay how long after sending a receipt is first asked for (Expo advises about 15 minutes)
     * @param interval pause between two polls
     * @param maxAge a ticket without a receipt after this long is dropped (the push service keeps receipts 24 hours)
     * @param batchSize tickets asked per run, at most 1000
     */
    public record Receipts(
            @DefaultValue("PT15M") Duration delay,
            @DefaultValue("PT5M") Duration interval,
            @DefaultValue("PT24H") Duration maxAge,
            @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(1000) @DefaultValue("1000") int batchSize) {}


    /**
     * @param baseUrl origin of the Expo push API
     * @param accessToken the optional access token of "enhanced push security" (sent as a bearer token); blank when the
     *     project does not use it. A secret: supplied by the environment, never printed
     * @param connectTimeout connection timeout
     * @param readTimeout read timeout of one request
     */
    public record Expo(
            @NotBlank @DefaultValue("https://exp.host") String baseUrl,
            @DefaultValue("") String accessToken,
            @DefaultValue("PT3S") Duration connectTimeout,
            @DefaultValue("PT10S") Duration readTimeout) {

        public boolean hasAccessToken() {
            return accessToken != null && !accessToken.isBlank();
        }

        @Override
        public String toString() {
            return "Expo[baseUrl=" + baseUrl + ", accessToken=" + (hasAccessToken() ? "***" : "") + "]";
        }
    }
}
