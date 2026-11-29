package com.gezgin.place;

import com.gezgin.place.PlaceProviderException.Kind;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The Google Places API (New) adapter (BR-18.2, D-017). Endpoints of the current documentation:
 * {@code POST /v1/places:searchNearby}, {@code POST /v1/places:searchText} and {@code GET /v1/places/{id}}; the key goes in
 * the {@code X-Goog-Api-Key} header (never in a URL, so it cannot reach a log) and the answer is limited with the
 * {@code X-Goog-FieldMask} header, which the API requires. Nearby search returns at most 20 places and the radius is at
 * most 50 000 m; text search takes {@code pageSize} 1 to 20 and a {@code locationBias} circle of at most 50 000 m.
 *
 * <p>Only ids, names, addresses, positions and types are requested: no photos, reviews or opening hours, so the stored
 * data stays inside the storage policy of the P3-02 decision (BR-18.3) and the cheapest field tiers are used. Any failure becomes a
 * {@link PlaceProviderException} without request data.
 */
class GooglePlacesProvider implements PlaceProvider {

    static final int MAX_RESULTS = 20;
    static final int MAX_RADIUS_METERS = 50_000;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient client;
    private final String apiKey;
    private final String languageCode;

    /** @param client a client whose base URL is the API origin (see {@link PlaceProviderConfig}) */
    GooglePlacesProvider(RestClient client, String apiKey, String languageCode) {
        this.client = client;
        this.apiKey = apiKey;
        this.languageCode = languageCode;
    }

    @Override
    public String name() {
        return "GOOGLE";
    }

    @Override
    public boolean remote() {
        return true;
    }

    @Override
    public List<ProviderPlace> nearby(NearbySearch search) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("maxResultCount", Math.min(Math.max(search.limit(), 1), MAX_RESULTS));
        body.put("rankPreference", "DISTANCE");
        body.put("languageCode", languageCode);
        body.put("locationRestriction", Map.of("circle", Map.of(
                "center", Map.of("latitude", search.latitude(), "longitude", search.longitude()),
                "radius", (double) Math.min(Math.max(search.radiusMeters(), 1), MAX_RADIUS_METERS))));
        return GooglePlacesParser.parsePlaces(post("/v1/places:searchNearby", body));
    }

    @Override
    public List<ProviderPlace> search(TextSearch search) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("textQuery", search.text());
        body.put("pageSize", Math.min(Math.max(search.limit(), 1), MAX_RESULTS));
        body.put("languageCode", languageCode);
        if (search.latitude() != null && search.longitude() != null) {
            body.put("locationBias", Map.of("circle", Map.of(
                    "center", Map.of("latitude", search.latitude(), "longitude", search.longitude()),
                    "radius", (double) MAX_RADIUS_METERS)));
        }
        return GooglePlacesParser.parsePlaces(post("/v1/places:searchText", body));
    }

    @Override
    public Optional<ProviderPlace> details(String externalId) {
        String path = "/v1/places/" + URLEncoder.encode(externalId, StandardCharsets.UTF_8)
                + "?languageCode=" + URLEncoder.encode(languageCode, StandardCharsets.UTF_8);
        try {
            return client.get().uri(path)
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", GooglePlacesParser.DETAILS_FIELD_MASK)
                    .exchange((request, response) -> {
                        HttpStatusCode status = response.getStatusCode();
                        String text = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (status.value() == 404) {
                            return Optional.<ProviderPlace>empty();
                        }
                        if (!status.is2xxSuccessful()) {
                            throw GooglePlacesParser.errorOf(status.value(), text);
                        }
                        return GooglePlacesParser.parsePlace(GooglePlacesParser.readTree(text));
                    });
        } catch (RestClientException e) {
            throw new PlaceProviderException(Kind.UNAVAILABLE, "Google Places could not be reached", e);
        }
    }

    private String post(String path, Map<String, Object> body) {
        try {
            return client.post().uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", GooglePlacesParser.SEARCH_FIELD_MASK)
                    .body(JSON.writeValueAsString(body))
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        String text = readBody(response.getBody());
                        if (status < 200 || status >= 300) {
                            throw GooglePlacesParser.errorOf(status, text);
                        }
                        return text;
                    });
        } catch (RestClientException e) {
            throw new PlaceProviderException(Kind.UNAVAILABLE, "Google Places could not be reached", e);
        }
    }

    private static String readBody(java.io.InputStream stream) throws IOException {
        return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
}
