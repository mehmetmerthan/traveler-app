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
        @DefaultValue Expo expo) {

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
