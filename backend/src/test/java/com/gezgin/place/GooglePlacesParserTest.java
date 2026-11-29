package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.place.PlaceProviderException.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The response shapes of the Google Places API (New), as the current documentation shows them: a {@code places} array
 * whose Place objects hold {@code id}, {@code displayName {text, languageCode}}, {@code formattedAddress},
 * {@code location {latitude, longitude}}, {@code types}, {@code primaryType} and {@code addressComponents
 * [{longText, shortText, types, languageCode}]}; an empty result is an empty object; errors use the standard
 * {@code {"error": {"code", "message", "status"}}} body.
 */
class GooglePlacesParserTest {

    private static final String ISTANBUL = """
            {
              "places": [
                {
                  "id": "ChIJi9ebFKe2yhQRBqCHjRcTbHA",
                  "types": ["mosque", "place_of_worship", "tourist_attraction", "point_of_interest", "establishment"],
                  "formattedAddress": "Sultanahmet, Ayasofya Meydanı No:1, 34122 Fatih/İstanbul, Türkiye",
                  "addressComponents": [
                    {"longText": "1", "shortText": "1", "types": ["street_number"], "languageCode": "tr"},
                    {"longText": "Sultanahmet", "shortText": "Sultanahmet", "types": ["neighborhood", "political"], "languageCode": "tr"},
                    {"longText": "Fatih", "shortText": "Fatih", "types": ["administrative_area_level_2", "political"], "languageCode": "tr"},
                    {"longText": "İstanbul", "shortText": "İstanbul", "types": ["administrative_area_level_1", "political"], "languageCode": "tr"},
                    {"longText": "Türkiye", "shortText": "TR", "types": ["country", "political"], "languageCode": "tr"},
                    {"longText": "34122", "shortText": "34122", "types": ["postal_code"]}
                  ],
                  "location": {"latitude": 41.008583, "longitude": 28.980175},
                  "displayName": {"text": "Ayasofya-i Kebir Cami-i Şerifi", "languageCode": "tr"},
                  "primaryType": "mosque"
                },
                {
                  "id": "ChIJ7dKf7Ky2yhQRfKX8MQDnPZQ",
                  "types": ["turkish_restaurant", "restaurant", "food", "point_of_interest", "establishment"],
                  "formattedAddress": "Binbirdirek, Peykhane Sk. No:10, 34122 Fatih/İstanbul, Türkiye",
                  "addressComponents": [
                    {"longText": "Fatih", "shortText": "Fatih", "types": ["administrative_area_level_2", "political"]},
                    {"longText": "İstanbul", "shortText": "İstanbul", "types": ["administrative_area_level_1", "political"]},
                    {"longText": "Türkiye", "shortText": "TR", "types": ["country", "political"]}
                  ],
                  "location": {"latitude": 41.0079, "longitude": 28.9776},
                  "displayName": {"text": "Çiçek Lokantası", "languageCode": "tr"},
                  "primaryType": "turkish_restaurant"
                }
              ]
            }""";

    private static final String ABROAD = """
            {"places": [{
              "id": "ChIJLU7jZClu5kcR4PcOOO6p3I0",
              "types": ["tourist_attraction", "point_of_interest", "establishment"],
              "formattedAddress": "Champ de Mars, 5 Av. Anatole France, 75007 Paris, France",
              "addressComponents": [
                {"longText": "Paris", "shortText": "Paris", "types": ["locality", "political"]},
                {"longText": "Paris", "shortText": "75", "types": ["administrative_area_level_2", "political"]},
                {"longText": "Île-de-France", "shortText": "IDF", "types": ["administrative_area_level_1", "political"]},
                {"longText": "France", "shortText": "FR", "types": ["country", "political"]}
              ],
              "location": {"latitude": 48.8583701, "longitude": 2.2944813},
              "displayName": {"text": "Eiffel Tower", "languageCode": "en"},
              "primaryType": "tourist_attraction"
            }]}""";

    @Test
    void parsesIdNameAddressPositionCategoryAndRegionOfATurkishPlace() {
        List<ProviderPlace> places = GooglePlacesParser.parsePlaces(ISTANBUL);

        assertThat(places).hasSize(2);
        ProviderPlace mosque = places.get(0);
        assertThat(mosque.provider()).isEqualTo("GOOGLE");
        assertThat(mosque.externalId()).isEqualTo("ChIJi9ebFKe2yhQRBqCHjRcTbHA");
        assertThat(mosque.storedId()).isNull();
        assertThat(mosque.name()).isEqualTo("Ayasofya-i Kebir Cami-i Şerifi");
        assertThat(mosque.category()).isEqualTo(PlaceCategoryCode.PLACE_OF_WORSHIP);
        assertThat(mosque.latitude()).isEqualTo(41.008583);
        assertThat(mosque.longitude()).isEqualTo(28.980175);
        assertThat(mosque.address()).startsWith("Sultanahmet, Ayasofya Meydanı");
        assertThat(mosque.countryCode()).isEqualTo("TR");
        assertThat(mosque.adminArea()).isEqualTo("İstanbul");
        // In Turkey the locality is the district (level 2): the city is the province (BR-1.3).
        assertThat(mosque.locality()).isEqualTo("Fatih");
        assertThat(places.get(1).category()).isEqualTo(PlaceCategoryCode.RESTAURANT);
    }

    @Test
    void outsideTurkeyTheLocalityIsTheLocality() {
        ProviderPlace tower = GooglePlacesParser.parsePlaces(ABROAD).get(0);

        assertThat(tower.countryCode()).isEqualTo("FR");
        assertThat(tower.locality()).isEqualTo("Paris");
        assertThat(tower.adminArea()).isEqualTo("Île-de-France");
        assertThat(tower.category()).isEqualTo(PlaceCategoryCode.TOURIST_AREA);
    }

    @Test
    void anEmptyResponseIsAnEmptyList() {
        assertThat(GooglePlacesParser.parsePlaces("{}")).isEmpty();
        assertThat(GooglePlacesParser.parsePlaces("{\"places\": []}")).isEmpty();
        assertThat(GooglePlacesParser.parsePlaces("")).isEmpty();
        assertThat(GooglePlacesParser.parsePlaces(null)).isEmpty();
    }

    @Test
    void placesThatCannotBeUsedAreSkipped() {
        String body = """
                {"places": [
                  {"id": "no-location", "displayName": {"text": "A"}, "addressComponents":
                     [{"longText": "Türkiye", "shortText": "TR", "types": ["country"]}]},
                  {"displayName": {"text": "No id"}, "location": {"latitude": 1, "longitude": 1}},
                  {"id": "no-name", "location": {"latitude": 1, "longitude": 1}},
                  {"id": "no-country", "displayName": {"text": "B"}, "location": {"latitude": 1, "longitude": 1}},
                  {"id": "bad-latitude", "displayName": {"text": "C"}, "location": {"latitude": 91, "longitude": 1},
                     "addressComponents": [{"longText": "Türkiye", "shortText": "TR", "types": ["country"]}]}
                ]}""";

        assertThat(GooglePlacesParser.parsePlaces(body)).isEmpty();
    }

    @Test
    void aBodyThatIsNotJsonIsABadResponse() {
        assertThatThrownBy(() -> GooglePlacesParser.parsePlaces("<html>502 Bad Gateway</html>"))
                .isInstanceOfSatisfying(PlaceProviderException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
    }

    @Test
    void errorBodiesMapToKindsWithoutLeakingTheMessage() {
        String forbidden = """
                {"error": {"code": 403, "message": "Requests to this API places.googleapis.com method google.maps.places.v1.Places.SearchNearby are blocked.", "status": "PERMISSION_DENIED"}}""";
        String invalid = """
                {"error": {"code": 400, "message": "Invalid JSON payload received.", "status": "INVALID_ARGUMENT"}}""";
        String quota = """
                {"error": {"code": 429, "message": "Quota exceeded", "status": "RESOURCE_EXHAUSTED"}}""";

        PlaceProviderException denied = GooglePlacesParser.errorOf(403, forbidden);
        assertThat(denied.kind()).isEqualTo(Kind.REJECTED);
        assertThat(denied.getMessage()).isEqualTo("Google Places answered HTTP 403 PERMISSION_DENIED");
        assertThat(GooglePlacesParser.errorOf(400, invalid).kind()).isEqualTo(Kind.REJECTED);
        assertThat(GooglePlacesParser.errorOf(429, quota).kind()).isEqualTo(Kind.QUOTA_EXCEEDED);
        assertThat(GooglePlacesParser.errorOf(503, "{\"error\": {\"code\": 503, \"status\": \"UNAVAILABLE\"}}").kind())
                .isEqualTo(Kind.UNAVAILABLE);
        assertThat(GooglePlacesParser.errorOf(502, "<html>bad gateway</html>").kind()).isEqualTo(Kind.UNAVAILABLE);
        assertThat(GooglePlacesParser.errorOf(401, "").kind()).isEqualTo(Kind.REJECTED);
    }
}
