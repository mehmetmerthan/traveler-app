package com.gezgin.place;

import com.gezgin.common.settings.RuntimeSettings;
import java.net.http.HttpClient;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Chooses the {@link PlaceProvider} adapter (BR-18.2): Google only when {@code gezgin.places.provider=google} and an API
 * key is configured; in every other case the database adapter, so the app works without a key.
 */
@Configuration(proxyBeanMethods = false)
class PlaceProviderConfig {

    private static final Logger LOG = LoggerFactory.getLogger(PlaceProviderConfig.class);

    @Bean
    PlaceProvider placeProvider(PlaceProperties properties, PlaceRepository repository, RuntimeSettings settings,
            Clock clock) {
        PlaceProperties.Google google = properties.google();
        if (properties.provider() == PlaceProperties.ProviderType.GOOGLE) {
            if (google.hasKey()) {
                LOG.info("Place provider: Google Places");
                return new GooglePlacesProvider(googleClient(google), google.apiKey(), google.languageCode());
            }
            LOG.warn("gezgin.places.provider is google but no API key is configured; using the database adapter");
        }
        return new DatabasePlaceProvider(repository, settings, clock);
    }

    private static RestClient googleClient(PlaceProperties.Google google) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(google.connectTimeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(google.readTimeout());
        return RestClient.builder().baseUrl(google.baseUrl()).requestFactory(factory).build();
    }
}
