package com.gezgin.place;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Static place configuration (prefix {@code gezgin.places}). The tunable BR-2 numbers
 * ({@code places.nearbyRadiusMeters}, {@code places.cacheRefreshDays}) are runtime settings and are not repeated here.
 *
 * @param provider which adapter serves places: {@code database} (default) or {@code google}. {@code google} only takes
 *     effect when an API key is configured; without a key the database adapter is used (BR-18.2)
 * @param google settings of the Google Places adapter
 * @param limits abuse limits of the search operations
 */
@Validated
@ConfigurationProperties("gezgin.places")
public record PlaceProperties(
        @NotNull @DefaultValue("DATABASE") ProviderType provider,
        @Valid @DefaultValue Google google,
        @Valid @DefaultValue Limits limits) {

    /** The adapters of the {@code PlaceProvider} port. */
    public enum ProviderType { DATABASE, GOOGLE }

    /**
     * Google Places API (New) adapter settings.
     *
     * @param apiKey server-side API key (environment variable {@code GEZGIN_PLACES_GOOGLE_API_KEY}); blank means the adapter is off
     * @param baseUrl API origin
     * @param languageCode language of names and addresses stored from Google (one stored value serves every user)
     * @param connectTimeout connection timeout
     * @param readTimeout response timeout
     */
    public record Google(
            @DefaultValue("") String apiKey,
            @NotBlank @DefaultValue("https://places.googleapis.com") String baseUrl,
            @NotBlank @DefaultValue("tr") String languageCode,
            @NotNull @DefaultValue("PT3S") Duration connectTimeout,
            @NotNull @DefaultValue("PT5S") Duration readTimeout) {

        public boolean hasKey() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /**
     * Per-user limit of {@code nearbyPlaces} and {@code searchPlaces} (RATE_LIMITED): every request counts, because each one
     * may call the paid provider.
     *
     * @param searchesPerUserPerMinute requests per user per minute
     */
    public record Limits(@Min(1) @Max(100000) @DefaultValue("60") int searchesPerUserPerMinute) {}
}
