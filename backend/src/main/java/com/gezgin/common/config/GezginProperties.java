package com.gezgin.common.config;

import com.gezgin.common.i18n.Language;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.ZoneId;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Static application configuration (prefix {@code gezgin}). Values that admins may change at
 * runtime (BR-2) are not here: they live in {@code RuntimeSettings}.
 *
 * @param timezone app timezone for calendar rules (BR-1.1); timestamps are always stored in UTC
 * @param minimumAppVersion oldest supported mobile app version, reported by {@code appInfo}
 * @param supportedLanguages languages the app can display, default language first
 * @param defaultLanguage language used when the client expresses no preference
 * @param graphql GraphQL hardening limits
 * @param token access-token verification settings
 */
@Validated
@ConfigurationProperties("gezgin")
public record GezginProperties(
        @NotNull @DefaultValue("Europe/Istanbul") ZoneId timezone,
        @NotBlank @DefaultValue("1.0.0") String minimumAppVersion,
        @NotEmpty @DefaultValue({"TR", "EN"}) List<Language> supportedLanguages,
        @NotNull @DefaultValue("TR") Language defaultLanguage,
        @Valid @DefaultValue GraphQl graphql,
        @Valid @DefaultValue Token token) {

    public GezginProperties {
        if (supportedLanguages != null && defaultLanguage != null
                && !supportedLanguages.contains(defaultLanguage)) {
            throw new IllegalArgumentException("gezgin.default-language must be one of gezgin.supported-languages");
        }
    }

    /**
     * GraphQL hardening limits (ARCHITECTURE section 6).
     *
     * @param maxDepth maximum query depth
     * @param maxComplexity maximum query complexity (every field counts one)
     * @param maxRootFields maximum number of root fields of one operation, aliases counted individually
     */
    public record GraphQl(
            @Min(1) @DefaultValue("15") int maxDepth,
            @Min(1) @DefaultValue("500") int maxComplexity,
            @Min(1) @DefaultValue("10") int maxRootFields) {}

    /**
     * Access-token verification (D-024).
     *
     * @param secret HS256 signing key, at least 32 bytes; blank means every token is rejected.
     *     Only the {@code dev} and {@code test} profiles ship a development value.
     * @param issuer expected {@code iss} claim
     */
    public record Token(
            @DefaultValue("") String secret,
            @NotBlank @DefaultValue("gezgin") String issuer) {}
}
