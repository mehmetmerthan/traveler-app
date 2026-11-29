package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.gezgin.place.PlaceProvider.NearbySearch;
import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.place.PlaceProvider.TextSearch;
import com.gezgin.place.PlaceProviderException.Kind;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The Google adapter against canned responses: request format, answers, empty results and errors (no network). */
class GooglePlacesProviderTest {

    private static final String KEY = "test-key-not-a-secret";
    private static final String BASE = "https://places.googleapis.com";

    private static final String ONE_PLACE = """
            {"places": [{
              "id": "ChIJ-sultanahmet", "types": ["mosque", "place_of_worship", "point_of_interest", "establishment"],
              "formattedAddress": "Sultanahmet, Atmeydanı Cd. No:7, 34122 Fatih/İstanbul, Türkiye",
              "addressComponents": [
                {"longText": "Fatih", "shortText": "Fatih", "types": ["administrative_area_level_2", "political"]},
                {"longText": "İstanbul", "shortText": "İstanbul", "types": ["administrative_area_level_1", "political"]},
                {"longText": "Türkiye", "shortText": "TR", "types": ["country", "political"]}],
              "location": {"latitude": 41.0054, "longitude": 28.9768},
              "displayName": {"text": "Sultanahmet Camii", "languageCode": "tr"}, "primaryType": "mosque"}]}""";

    private MockRestServiceServer server;
    private GooglePlacesProvider provider;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new GooglePlacesProvider(builder.build(), KEY, "tr");
    }

    @Test
    void identifiesItselfAsARemoteAdapter() {
        assertThat(provider.name()).isEqualTo("GOOGLE");
        assertThat(provider.remote()).isTrue();
    }

    @Test
    void nearbySearchSendsTheDocumentedRequest() {
        server.expect(requestTo(BASE + "/v1/places:searchNearby"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Goog-Api-Key", KEY))
                .andExpect(header("X-Goog-FieldMask", GooglePlacesParser.SEARCH_FIELD_MASK))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$.locationRestriction.circle.center.latitude").value(41.0054))
                .andExpect(jsonPath("$.locationRestriction.circle.center.longitude").value(28.9768))
                .andExpect(jsonPath("$.locationRestriction.circle.radius").value(1000.0))
                .andExpect(jsonPath("$.maxResultCount").value(20))
                .andExpect(jsonPath("$.rankPreference").value("DISTANCE"))
                .andExpect(jsonPath("$.languageCode").value("tr"))
                .andRespond(withSuccess(ONE_PLACE, MediaType.APPLICATION_JSON));

        List<ProviderPlace> places = provider.nearby(new NearbySearch(41.0054, 28.9768, 1000, 50, null));

        assertThat(places).extracting(ProviderPlace::name).containsExactly("Sultanahmet Camii");
        assertThat(places.get(0).category()).isEqualTo(PlaceCategoryCode.PLACE_OF_WORSHIP);
        server.verify();
    }

    @Test
    void nearbySearchLimitsTheCountAndTheRadiusToWhatTheApiAccepts() {
        server.expect(requestTo(BASE + "/v1/places:searchNearby"))
                .andExpect(jsonPath("$.maxResultCount").value(20))
                .andExpect(jsonPath("$.locationRestriction.circle.radius").value(50000.0))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(provider.nearby(new NearbySearch(41, 29, 90_000, 500, null))).isEmpty();
        server.verify();
    }

    @Test
    void textSearchSendsTheQueryAndTheLocationBias() {
        server.expect(requestTo(BASE + "/v1/places:searchText"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Goog-Api-Key", KEY))
                .andExpect(header("X-Goog-FieldMask", GooglePlacesParser.SEARCH_FIELD_MASK))
                .andExpect(jsonPath("$.textQuery").value("blue mosque"))
                .andExpect(jsonPath("$.pageSize").value(5))
                .andExpect(jsonPath("$.locationBias.circle.center.latitude").value(41.0))
                .andExpect(jsonPath("$.locationBias.circle.radius").value(50000.0))
                .andRespond(withSuccess(ONE_PLACE, MediaType.APPLICATION_JSON));

        assertThat(provider.search(new TextSearch("blue mosque", 41.0, 29.0, 5))).hasSize(1);
        server.verify();
    }

    @Test
    void textSearchWithoutPositionSendsNoBias() {
        server.expect(requestTo(BASE + "/v1/places:searchText"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("locationBias"))))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(provider.search(new TextSearch("anit", null, null, 20))).isEmpty();
        server.verify();
    }

    @Test
    void detailsReadsOnePlaceWithTheBareFieldMask() {
        server.expect(requestTo(BASE + "/v1/places/ChIJ-sultanahmet?languageCode=tr"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Goog-Api-Key", KEY))
                .andExpect(header("X-Goog-FieldMask", GooglePlacesParser.DETAILS_FIELD_MASK))
                .andRespond(withSuccess("""
                        {"id": "ChIJ-sultanahmet", "displayName": {"text": "Sultanahmet Camii"},
                         "location": {"latitude": 41.0054, "longitude": 28.9768}, "types": ["mosque"],
                         "primaryType": "mosque", "addressComponents": [
                           {"longText": "Türkiye", "shortText": "TR", "types": ["country"]}]}""",
                        MediaType.APPLICATION_JSON));

        Optional<ProviderPlace> place = provider.details("ChIJ-sultanahmet");

        assertThat(place).isPresent();
        assertThat(place.get().externalId()).isEqualTo("ChIJ-sultanahmet");
        server.verify();
    }

    @Test
    void detailsOfAPlaceGoogleNoLongerKnowsIsEmpty() {
        server.expect(requestTo(BASE + "/v1/places/gone?languageCode=tr"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 404, \"message\": \"Not found\", \"status\": \"NOT_FOUND\"}}"));

        assertThat(provider.details("gone")).isEmpty();
    }

    @Test
    void anEmptyResultIsAnEmptyList() {
        server.expect(requestTo(BASE + "/v1/places:searchNearby"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(provider.nearby(new NearbySearch(10, 10, 500, 20, null))).isEmpty();
    }

    @Test
    void errorResponsesBecomeTypedProviderExceptions() {
        assertFailure(HttpStatus.FORBIDDEN, "{\"error\": {\"code\": 403, \"message\": \"API key not valid\", "
                + "\"status\": \"PERMISSION_DENIED\"}}", Kind.REJECTED);
        assertFailure(HttpStatus.BAD_REQUEST, "{\"error\": {\"code\": 400, \"status\": \"INVALID_ARGUMENT\"}}",
                Kind.REJECTED);
        assertFailure(HttpStatus.TOO_MANY_REQUESTS, "{\"error\": {\"code\": 429, \"status\": \"RESOURCE_EXHAUSTED\"}}",
                Kind.QUOTA_EXCEEDED);
        assertFailure(HttpStatus.SERVICE_UNAVAILABLE, "{\"error\": {\"code\": 503, \"status\": \"UNAVAILABLE\"}}",
                Kind.UNAVAILABLE);
        assertFailure(HttpStatus.BAD_GATEWAY, "<html>proxy error</html>", Kind.UNAVAILABLE);
    }

    @Test
    void aSuccessfulAnswerThatIsNotJsonIsABadResponse() {
        server.expect(requestTo(BASE + "/v1/places:searchNearby"))
                .andRespond(withSuccess("not json at all {", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.nearby(new NearbySearch(10, 10, 500, 20, null)))
                .isInstanceOfSatisfying(PlaceProviderException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
    }

    @Test
    void aNetworkFailureIsUnavailableAndNeverCarriesTheKey() {
        server.expect(requestTo(BASE + "/v1/places:searchNearby"))
                .andRespond(request -> {
                    throw new IOException("connection reset");
                });

        assertThatThrownBy(() -> provider.nearby(new NearbySearch(10, 10, 500, 20, null)))
                .isInstanceOfSatisfying(PlaceProviderException.class, e -> {
                    assertThat(e.kind()).isEqualTo(Kind.UNAVAILABLE);
                    assertThat(e.getMessage()).doesNotContain(KEY);
                });
    }

    private void assertFailure(HttpStatus status, String body, Kind expected) {
        server.reset();
        server.expect(requestTo(BASE + "/v1/places:searchText"))
                .andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON).body(body));

        assertThatThrownBy(() -> provider.search(new TextSearch("anit", null, null, 20)))
                .isInstanceOfSatisfying(PlaceProviderException.class, e -> {
                    assertThat(e.kind()).as(status.toString()).isEqualTo(expected);
                    assertThat(e.getMessage()).doesNotContain(KEY).doesNotContain("API key");
                });
    }
}
