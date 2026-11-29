package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** City search and the city page (BR-19.3, BR-19.5, BR-1.3, D-062): Turkish folding, provinces and other cities, groups. */
class CityIT extends PlaceTestBase {

    private static final String CITY_FIELDS = "code name provinceCode countryCode placesCount badge { id }";

    // ---- fixtures ----------------------------------------------------------------------------------

    /** A stored place that belongs to a city: a province of Turkey, or a country and first-level area elsewhere. */
    private UUID cityPlace(String name, String category, String provinceCode, String country, String adminArea, double lat,
            double lng) {
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, last_synced_at, created_at)
                VALUES (?, 'GOOGLE', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                id, "ref-" + id, name, TextFolding.fold(name), TextFolding.fold(name), category, lat, lng, adminArea,
                provinceCode, country, now, now);
        return id;
    }

    private void recentCheckIns(TestUser user, UUID place, int count) {
        for (int i = 0; i < count; i++) {
            jdbc.update("""
                    INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m,
                                         device_mocked, distance_m, scoring_eligible, created_at)
                    VALUES (?, ?, ?, ?, 0, 0, 5, false, 0, true, ?)""", UUID.randomUUID(), user.id(), place, UUID.randomUUID(),
                    OffsetDateTime.ofInstant(clock.instant().minus(Duration.ofDays(1)), ZoneOffset.UTC));
        }
    }

    private GraphQlResponse searchCities(TestUser viewer, String text, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("text", text);
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($text: String!, $first: Int, $after: String) {
                  searchCities(text: $text, first: $first, after: $after) {
                    edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(CITY_FIELDS),
                variables, viewer.accessToken());
    }

    private List<String> codes(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path("$.data.searchCities.edges[*].node.code");
    }

    private List<String> codes(TestUser viewer, String text) {
        return codes(searchCities(viewer, text, 50, null));
    }

    private GraphQlResponse city(TestUser viewer, String code) {
        return graphql("query($code: String!) { city(code: $code) { %s } }".formatted(CITY_FIELDS), Map.of("code", code),
                viewer.accessToken());
    }

    // ---- search ------------------------------------------------------------------------------------

    @Test
    void provincesAreFoundByTheirNamesWithTurkishFolding_BR_19_3() {
        TestUser viewer = createSignedInUser();

        assertThat(codes(viewer, "igdir")).containsExactly("76");
        assertThat(codes(viewer, "IĞDIR")).containsExactly("76");
        assertThat(codes(viewer, "ığdır")).containsExactly("76");
        assertThat(codes(viewer, "İĞDİR")).containsExactly("76");
        assertThat(codes(viewer, "izmir")).containsExactly("35");
        assertThat(codes(viewer, "IZMIR")).containsExactly("35");
        assertThat(codes(viewer, "İzmir")).containsExactly("35");
        assertThat(codes(viewer, "sanliurfa")).containsExactly("63");
        assertThat(codes(viewer, "ŞANLIURFA")).containsExactly("63");
        assertThat(codes(viewer, "canakkale")).containsExactly("17");
        assertThat(codes(viewer, "  ÇANAKKALE ")).containsExactly("17");
    }

    @Test
    void provincesNeedNoStoredPlacesAndCarryTheirKeyAndCount() {
        TestUser viewer = createSignedInUser();
        cityPlace("Cafe In Kars", "CAFE", "36", "TR", "Kars", 40.6, 43.1);

        GraphQlResponse response = searchCities(viewer, "kars", 5, null);

        assertThat(codes(response)).containsExactly("36");
        assertThat((String) response.path("$.data.searchCities.edges[0].node.name")).isEqualTo("Kars");
        assertThat((String) response.path("$.data.searchCities.edges[0].node.provinceCode")).isEqualTo("36");
        assertThat((String) response.path("$.data.searchCities.edges[0].node.countryCode")).isEqualTo("TR");
        assertThat((Integer) response.path("$.data.searchCities.edges[0].node.placesCount")).isEqualTo(2);  // the cafe and Ani
        assertThat(codes(viewer, "yalova")).containsExactly("77");
        assertThat((Integer) searchCities(viewer, "yalova", 5, null).path("$.data.searchCities.edges[0].node.placesCount"))
                .isZero();
    }

    @Test
    void prefixMatchesComeFirstThenNameThenCode_BR_19_3() {
        TestUser viewer = createSignedInUser();
        List<String> expected = new ArrayList<>();
        expected.addAll(jdbc.queryForList("SELECT code FROM province WHERE gezgin_fold(name) LIKE 'kar%' ORDER BY gezgin_fold(name), code",
                String.class));
        expected.addAll(jdbc.queryForList("""
                SELECT code FROM province WHERE gezgin_fold(name) LIKE '%kar%' AND gezgin_fold(name) NOT LIKE 'kar%'
                ORDER BY gezgin_fold(name), code""", String.class));

        List<String> found = codes(viewer, "kar");

        assertThat(found).containsExactlyElementsOf(expected);
        assertThat(found.subList(0, 3)).containsExactly("78", "70", "36");     // Karabük, Karaman, Kars
        assertThat(found).contains("03", "54");                                 // Afyonkarahisar, Sakarya: contains
    }

    @Test
    void otherCitiesComeFromStoredPlacesWithTheKeyOfTheVisitMap_BR_19_3_D_062() {
        TestUser viewer = createSignedInUser();
        cityPlace("Neuschwanstein", "HISTORIC_SITE", null, "DE", "Bavaria", 47.55, 10.75);
        cityPlace("Marienplatz", "TOURIST_AREA", null, "DE", "bavaria ", 48.137, 11.575);
        cityPlace("Brandenburger Tor", "MONUMENT", null, "DE", "Berlin", 52.516, 13.377);
        cityPlace("No Area Place", "CAFE", null, "FR", null, 48.85, 2.35);
        cityPlace("Empty Area Place", "CAFE", null, "FR", "  ", 48.86, 2.36);

        GraphQlResponse response = searchCities(viewer, "bavar", 10, null);

        assertThat(codes(response)).containsExactly("DE:Bavaria");
        assertThat((String) response.path("$.data.searchCities.edges[0].node.name")).isEqualTo("Bavaria");
        assertThat((Object) response.path("$.data.searchCities.edges[0].node.provinceCode")).isNull();
        assertThat((String) response.path("$.data.searchCities.edges[0].node.countryCode")).isEqualTo("DE");
        assertThat((Integer) response.path("$.data.searchCities.edges[0].node.placesCount")).isEqualTo(2);
        assertThat(codes(viewer, "berlin")).containsExactly("DE:Berlin");
        // A place without a first-level area belongs to no city.
        assertThat(codes(viewer, "paris")).isEmpty();
    }

    @Test
    void theCityKeyIsTheKeyOfVisitedCity_D_062() {
        TestUser viewer = createSignedInUser();
        UUID abroad = cityPlace("Neuschwanstein", "HISTORIC_SITE", null, "DE", "Bavaria", 47.55, 10.75);
        UUID home = cityPlace("Ankara Cafe", "CAFE", "06", "TR", "Ankara", 39.9, 32.8);
        for (UUID place : List.of(abroad, home)) {
            jdbc.update("""
                    INSERT INTO user_place_visit (user_id, place_id, visit_count, first_visit_at, last_visit_at)
                    VALUES (?, ?, 1, now(), now())""", viewer.id(), place);
        }

        GraphQlResponse regions = graphql("{ visitedRegions(userId: \"%s\") { cities { key name } } }".formatted(viewer.id()),
                viewer.accessToken());
        List<String> keys = regions.path("$.data.visitedRegions.cities[*].key");

        assertThat(keys).containsExactlyInAnyOrder("DE:Bavaria", "06");
        for (String key : keys) {
            GraphQlResponse city = city(viewer, key);
            assertThat((String) city.path("$.data.city.code")).as(city.body()).isEqualTo(key);
        }
    }

    @Test
    void searchPagesAreExactStableAndComplete_BR_19_6() {
        TestUser viewer = createSignedInUser();
        List<String> all = codes(viewer, "an");
        assertThat(all.size()).isGreaterThan(8);

        List<String> seen = new ArrayList<>();
        String after = null;
        boolean more;
        do {
            GraphQlResponse page = searchCities(viewer, "an", 4, after);
            seen.addAll(codes(page));
            more = (Boolean) page.path("$.data.searchCities.pageInfo.hasNextPage");
            after = page.path("$.data.searchCities.pageInfo.endCursor");
        } while (more);

        assertThat(seen).containsExactlyElementsOf(all);
        assertThat(seen).doesNotHaveDuplicates();
    }

    @Test
    void theTextThePageSizeAndTheCursorAreValidatedAndSearchesAreLimited() {
        TestUser viewer = createSignedInUser();

        for (String text : new String[] {"", " ", "a", "x".repeat(101)}) {
            GraphQlResponse response = searchCities(viewer, text, null, null);
            assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("text");
        }
        for (int first : new int[] {0, 51}) {
            assertThat(searchCities(viewer, "an", first, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        }
        String wrong = Base64.getUrlEncoder().withoutPadding().encodeToString("r1|x".getBytes());
        for (String cursor : new String[] {"x", "!!!", wrong}) {
            GraphQlResponse response = searchCities(viewer, "an", 5, cursor);
            assertThat(response.errorCode()).as(cursor).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
        }
        for (int i = 0; i < 60; i++) {
            assertThat(searchCities(viewer, "an", 1, null).errorCodeOrNull()).as("request %d", i).isNull();
        }
        assertThat(searchCities(viewer, "an", 1, null).errorCode()).isEqualTo("RATE_LIMITED");
    }

    // ---- the city page -----------------------------------------------------------------------------

    @Test
    void aProvinceAndAnotherCityAreFoundByKey_BR_19_5() {
        TestUser viewer = createSignedInUser();
        cityPlace("Neuschwanstein", "HISTORIC_SITE", null, "DE", "Bavaria", 47.55, 10.75);

        GraphQlResponse ankara = city(viewer, "06");
        assertThat(ankara.value("$.errors")).as(ankara.body()).isNull();
        assertThat((String) ankara.path("$.data.city.code")).isEqualTo("06");
        assertThat((String) ankara.path("$.data.city.name")).isEqualTo("Ankara");
        assertThat((String) ankara.path("$.data.city.provinceCode")).isEqualTo("06");
        assertThat((String) ankara.path("$.data.city.countryCode")).isEqualTo("TR");
        assertThat((Integer) ankara.path("$.data.city.placesCount")).isEqualTo(1);         // Anitkabir
        // P5-03: the city badge of Ankara exists in the seeded catalog.
        assertThat((String) ankara.path("$.data.city.badge.id")).isEqualTo(
                jdbc.queryForObject("SELECT id FROM badge WHERE code = 'CITY_ANKARA'", String.class));

        // Any spelling of the key finds the city, and the answer carries the canonical key.
        for (String key : new String[] {"DE:Bavaria", "de:bavaria", " DE:BAVARIA "}) {
            GraphQlResponse bavaria = city(viewer, key);
            assertThat((String) bavaria.path("$.data.city.code")).as(key).isEqualTo("DE:Bavaria");
            assertThat((Object) bavaria.path("$.data.city.provinceCode")).isNull();
            assertThat((String) bavaria.path("$.data.city.countryCode")).isEqualTo("DE");
        }
    }

    @Test
    void anUnknownCityIsNotFoundAndAnEmptyCodeIsInvalid_BR_19_5() {
        TestUser viewer = createSignedInUser();

        for (String code : new String[] {"99", "00", "6", "ZZ:Nowhere", "TR:Ankara", "DE:", "DE", ":", "x"}) {
            assertThat(city(viewer, code).errorCode()).as(code).isEqualTo("NOT_FOUND");
        }
        for (String code : new String[] {"", "   "}) {
            assertThat(city(viewer, code).errorCode()).as("'%s'", code).isEqualTo("VALIDATION_FAILED");
        }
    }

    @Test
    void placesAreGroupedByRelevanceAndEachPlaceIsInExactlyOneGroup_BR_19_5() {
        TestUser viewer = createSignedInUser();
        TestUser other = createSignedInUser();
        // Anitkabir (zone 600 m) is seeded in Ankara.
        UUID zoneCafe = cityPlace("Zone Cafe", "CAFE", "06", "TR", "Ankara", 39.9260, 32.8369);
        UUID museum = cityPlace("Museum Far", "MUSEUM", "06", "TR", "Ankara", 39.9600, 32.9000);
        UUID tourist = cityPlace("Tourist Spot", "TOURIST_AREA", "06", "TR", "Ankara", 39.9700, 32.9100);
        UUID worship = cityPlace("Worship Far", "PLACE_OF_WORSHIP", "06", "TR", "Ankara", 39.9800, 32.9200);
        UUID cafe = cityPlace("Cafe One", "CAFE", "06", "TR", "Ankara", 39.9900, 32.9300);
        UUID mall = cityPlace("Mall Two", "SHOPPING_MALL", "06", "TR", "Ankara", 40.0000, 32.9400);
        UUID park = cityPlace("Park Three", "PARK", "06", "TR", "Ankara", 40.0100, 32.9500);
        // Not in the city: another province, and a provider row that went stale.
        cityPlace("Istanbul Cafe", "CAFE", "34", "TR", "Istanbul", 41.0, 29.0);
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, province_code, country_code, last_synced_at, created_at)
                VALUES (?, 'GOOGLE', 'stale', 'Stale Cafe', 'stale cafe', 'stale cafe', 'CAFE', 39.8, 32.7, '06', 'TR', ?, ?)""",
                UUID.randomUUID(), OffsetDateTime.ofInstant(clock.instant().minus(Duration.ofDays(40)), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        recentCheckIns(other, mall, 4);
        recentCheckIns(other, cafe, 2);
        recentCheckIns(other, park, 2);
        recentCheckIns(other, tourist, 1);

        GraphQlResponse response = graphql("""
                { city(code: "06") { placesCount placeGroups { group placesCount }
                    landmarks: places(group: LANDMARKS) { edges { node { name grantsBadge } } pageInfo { hasNextPage } }
                    historic: places(group: HISTORIC_TOURIST) { edges { node { name grantsBadge } } }
                    other: places(group: OTHER) { edges { node { name grantsBadge } } } } }""", viewer.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((List<String>) response.path("$.data.city.placeGroups[*].group"))
                .containsExactly("LANDMARKS", "HISTORIC_TOURIST", "OTHER");
        assertThat((List<Integer>) response.path("$.data.city.placeGroups[*].placesCount")).containsExactly(2, 3, 3);
        assertThat((Integer) response.path("$.data.city.placesCount")).isEqualTo(8);
        // Landmarks by name; the others by recent check-ins (most first), then name.
        assertThat((List<String>) response.path("$.data.city.landmarks.edges[*].node.name"))
                .containsExactly("Anıtkabir", "Zone Cafe");
        assertThat((List<Boolean>) response.path("$.data.city.landmarks.edges[*].node.grantsBadge")).containsOnly(true);
        assertThat((List<String>) response.path("$.data.city.historic.edges[*].node.name"))
                .containsExactly("Tourist Spot", "Museum Far", "Worship Far");
        assertThat((List<String>) response.path("$.data.city.other.edges[*].node.name"))
                .containsExactly("Mall Two", "Cafe One", "Park Three");
        assertThat((List<Boolean>) response.path("$.data.city.other.edges[*].node.grantsBadge")).containsOnly(false);
        assertThat(List.of(zoneCafe, museum, worship)).hasSize(3);
    }

    @Test
    void groupPagesAreExactAndAnEmptyGroupIsPresentWithCountZero_BR_19_6() {
        TestUser viewer = createSignedInUser();
        for (int i = 0; i < 5; i++) {
            cityPlace("Eatery %d".formatted(i), "RESTAURANT", "35", "TR", "Izmir", 38.4 + i * 0.01, 27.1);
        }

        GraphQlResponse groups = graphql("{ city(code: \"35\") { placeGroups { group placesCount } } }", viewer.accessToken());
        assertThat((List<String>) groups.path("$.data.city.placeGroups[*].group"))
                .containsExactly("LANDMARKS", "HISTORIC_TOURIST", "OTHER");
        // Izmir has the seeded landmarks Efes and Bergama.
        assertThat((List<Integer>) groups.path("$.data.city.placeGroups[*].placesCount")).containsExactly(2, 0, 5);

        List<String> seen = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        String after = null;
        boolean more;
        do {
            Map<String, Object> variables = new HashMap<>();
            variables.put("after", after);
            GraphQlResponse page = graphql("""
                    query($after: String) { city(code: "35") {
                      places(group: OTHER, first: 2, after: $after) { edges { cursor node { name } }
                        pageInfo { hasNextPage endCursor } } } }""", variables, viewer.accessToken());
            assertThat(page.value("$.errors")).as(page.body()).isNull();
            List<String> names = page.path("$.data.city.places.edges[*].node.name");
            seen.addAll(names);
            sizes.add(names.size());
            more = (Boolean) page.path("$.data.city.places.pageInfo.hasNextPage");
            after = page.path("$.data.city.places.pageInfo.endCursor");
        } while (more);

        assertThat(seen).containsExactly("Eatery 0", "Eatery 1", "Eatery 2", "Eatery 3", "Eatery 4");
        assertThat(sizes).containsExactly(2, 2, 1);
        GraphQlResponse empty = graphql("{ city(code: \"35\") { places(group: HISTORIC_TOURIST) { edges { cursor } pageInfo { hasNextPage endCursor } } } }",
                viewer.accessToken());
        assertThat((List<Object>) empty.path("$.data.city.places.edges")).isEmpty();
        assertThat((Boolean) empty.path("$.data.city.places.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void thePlaceArgumentsOfACityAreValidated() {
        TestUser viewer = createSignedInUser();

        GraphQlResponse badSize = graphql("{ city(code: \"06\") { places(group: OTHER, first: 51) { edges { cursor } } } }",
                viewer.accessToken());
        GraphQlResponse badCursor = graphql("{ city(code: \"06\") { places(group: OTHER, after: \"zzz\") { edges { cursor } } } }",
                viewer.accessToken());

        assertThat(badSize.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(badCursor.errorCode()).isEqualTo("VALIDATION_FAILED");
    }
}
