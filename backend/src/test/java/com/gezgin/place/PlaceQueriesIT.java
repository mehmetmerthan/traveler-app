package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * PRD CHK-1 to CHK-4, PLC-1, PLC-2, BR-18, BR-19.2 against the real HTTP and GraphQL layer with the database adapter:
 * with no key configured, nearby and search are served from the seeded and stored places.
 */
class PlaceQueriesIT extends PlaceTestBase {

    // ---- categories ---------------------------------------------------------------------------------

    @Test
    void placeCategoriesListsThe16InCatalogOrderInTurkishByDefault() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql("{ placeCategories { code name iconKey } }", user.accessToken());

        assertThat(response.<List<String>>path("$.data.placeCategories[*].code")).hasSize(16)
                .startsWith("HISTORIC_SITE", "MUSEUM", "ANCIENT_CITY").endsWith("TOURIST_AREA", "OTHER");
        assertThat(response.<String>path("$.data.placeCategories[0].name")).isEqualTo("Tarihi Yapı");
        assertThat(response.<String>path("$.data.placeCategories[0].iconKey")).isEqualTo("historic-site");
        assertThat(response.<String>path("$.data.placeCategories[4].iconKey")).isEqualTo("place-of-worship");
    }

    @Test
    void placeCategoriesFollowTheRequestLanguage() {
        TestUser user = createSignedInUser();

        GraphQlResponse english = graphql("{ placeCategories { name } }", Map.of(), user.accessToken(),
                Map.of("Accept-Language", "en-US,en;q=0.9"));
        GraphQlResponse turkish = graphql("{ placeCategories { name } }", Map.of(), user.accessToken(),
                Map.of("Accept-Language", "tr"));
        GraphQlResponse unsupported = graphql("{ placeCategories { name } }", Map.of(), user.accessToken(),
                Map.of("Accept-Language", "fr"));

        assertThat(english.<String>path("$.data.placeCategories[0].name")).isEqualTo("Historic Site");
        assertThat(english.<String>path("$.data.placeCategories[15].name")).isEqualTo("Other");
        assertThat(turkish.<String>path("$.data.placeCategories[15].name")).isEqualTo("Diğer");
        assertThat(unsupported.<String>path("$.data.placeCategories[15].name")).isEqualTo("Diğer");
    }

    // ---- nearby --------------------------------------------------------------------------------------

    @Test
    void nearbyServesSeededLandmarksNearestFirstWithoutAnyProviderKey_CHK1() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .containsExactly("Sultanahmet Camii", "Ayasofya");
        assertThat(response.<Integer>path("$.data.nearbyPlaces[0].distanceMeters")).isZero();
        int expected = GeoDistance.metersRoundedUp(SULTANAHMET_LAT, SULTANAHMET_LNG, 41.0086, 28.9802);
        assertThat(response.<Integer>path("$.data.nearbyPlaces[1].distanceMeters")).isEqualTo(expected);
        assertThat(response.<String>path("$.data.nearbyPlaces[0].place.category.code")).isEqualTo("PLACE_OF_WORSHIP");
        assertThat(response.<String>path("$.data.nearbyPlaces[0].place.provinceCode")).isEqualTo("34");
        assertThat(response.<String>path("$.data.nearbyPlaces[0].place.adminArea")).isEqualTo("İstanbul");
        assertThat(response.<String>path("$.data.nearbyPlaces[0].place.countryCode")).isEqualTo("TR");
        assertThat(response.<Boolean>path("$.data.nearbyPlaces[0].place.grantsBadge")).isTrue();
        assertThat(response.<Integer>path("$.data.nearbyPlaces[0].place.viewerVisitCount")).isZero();
        // P5-03: the badges obtainable at a landmark are its zone badge and the city badge (BR-7.8).
        assertThat(response.<List<String>>path("$.data.nearbyPlaces[0].place.obtainableBadges[*].id")).contains(
                jdbc.queryForObject("SELECT id::text FROM badge WHERE code = 'LM_SULTANAHMET'", String.class),
                jdbc.queryForObject("SELECT id::text FROM badge WHERE code = 'CITY_ISTANBUL'", String.class));
        assertThat(response.<String>path("$.data.nearbyPlaces[0].place.id"))
                .isEqualTo(seededPlaceId("LM_SULTANAHMET").toString());
    }

    @Test
    void theSearchRadiusIsTheRuntimeSetting_BR2() {
        TestUser user = createSignedInUser();

        settings.set(Settings.PLACES_NEARBY_RADIUS_METERS, 300, null);
        GraphQlResponse small = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);
        settings.set(Settings.PLACES_NEARBY_RADIUS_METERS, 1500, null);
        GraphQlResponse large = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(small.<List<String>>path("$.data.nearbyPlaces[*].place.name")).containsExactly("Sultanahmet Camii");
        // Topkapi Palace (verified position) is about 1 040 m away.
        assertThat(large.<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .containsExactly("Sultanahmet Camii", "Ayasofya", "Topkapı Sarayı");
    }

    @Test
    void aPlaceOutsideTheRadiusIsNotReturnedAndNothingNearbyIsAnEmptyList() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = nearby(user.accessToken(), 0.0, 0.0);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.<List<?>>path("$.data.nearbyPlaces")).isEmpty();
    }

    @Test
    void theNameFilterIgnoresCaseAccentsAndTurkishLetters_CHK3() {
        TestUser user = createSignedInUser();
        insertPlace("İzmir Çarşısı Lokantası", SULTANAHMET_LAT + 0.0005, SULTANAHMET_LNG);
        insertPlace("ısparta Gül Pastanesi", SULTANAHMET_LAT, SULTANAHMET_LNG + 0.0005);
        insertPlace("Şehzade Köşkü", SULTANAHMET_LAT - 0.0005, SULTANAHMET_LNG);

        for (String query : List.of("izmir", "IZMIR", "İZMİR", "izmir carsisi", "çarşı", "LOKANTASI")) {
            assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, query, null)))
                    .as(query).containsExactly("İzmir Çarşısı Lokantası");
        }
        for (String query : List.of("isparta", "ISPARTA", "Isparta", "ısparta", "İsparta")) {
            assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, query, null)))
                    .as(query).containsExactly("ısparta Gül Pastanesi");
        }
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "sehzade kosku", null)))
                .containsExactly("Şehzade Köşkü");
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "AYASOFYA", null)))
                .containsExactly("Ayasofya");
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "zzz", null))).isEmpty();
    }

    @Test
    void theFilterTreatsLikeWildcardsAsPlainText() {
        TestUser user = createSignedInUser();
        insertPlace("100% Cafe", SULTANAHMET_LAT + 0.0005, SULTANAHMET_LNG);

        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "%%", null))).isEmpty();
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "__", null))).isEmpty();
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "0% c", null)))
                .containsExactly("100% Cafe");
    }

    @Test
    void limitKeepsTheNearestAndDefaultsTo20() {
        TestUser user = createSignedInUser();
        for (int i = 1; i <= 25; i++) {
            insertPlace("Cafe " + String.format("%02d", i), SULTANAHMET_LAT + i * 0.00001, SULTANAHMET_LNG + 0.0001);
        }

        GraphQlResponse two = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, null, 2);
        GraphQlResponse byDefault = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);
        GraphQlResponse most = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, null, 50);

        assertThat(names(two)).hasSize(2).containsExactly("Sultanahmet Camii", "Cafe 01");
        assertThat(names(byDefault)).hasSize(20);
        assertThat(names(most)).hasSize(27);
    }

    @Test
    void tiesAreBrokenByNameThenId_CHK2() {
        TestUser user = createSignedInUser();
        double lat = SULTANAHMET_LAT + 0.002;
        insertPlace("Zeta Cafe", lat, SULTANAHMET_LNG);
        insertPlace("alpha Cafe", lat, SULTANAHMET_LNG);
        UUID first = insertPlace("Same Name", lat, SULTANAHMET_LNG);
        UUID second = insertPlace("Same Name", lat, SULTANAHMET_LNG);

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "cafe", null);
        GraphQlResponse same = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "same", null);

        assertThat(names(response)).containsExactly("alpha Cafe", "Zeta Cafe");
        List<String> ids = same.path("$.data.nearbyPlaces[*].place.id");
        assertThat(ids).containsExactly(first.compareTo(second) < 0 ? first.toString() : second.toString(),
                first.compareTo(second) < 0 ? second.toString() : first.toString());
    }

    @Test
    void everyDistanceIsTheHaversineRoundedUpAndTheListIsSorted() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 12; i++) {
            insertPlace("Spot " + i, SULTANAHMET_LAT + Math.sin(i) * 0.006, SULTANAHMET_LNG + Math.cos(i * 1.7) * 0.007);
        }

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        List<Integer> distances = response.path("$.data.nearbyPlaces[*].distanceMeters");
        List<Double> lats = response.path("$.data.nearbyPlaces[*].place.latitude");
        List<Double> lngs = response.path("$.data.nearbyPlaces[*].place.longitude");
        assertThat(distances).isNotEmpty().isSorted();
        for (int i = 0; i < distances.size(); i++) {
            assertThat(distances.get(i)).isEqualTo(
                    GeoDistance.metersRoundedUp(SULTANAHMET_LAT, SULTANAHMET_LNG, lats.get(i), lngs.get(i)));
            assertThat(distances.get(i)).isLessThanOrEqualTo(1000);
        }
    }

    @Test
    void storedProviderPlacesOlderThanTheRefreshWindowAreNotServed_BR18_3() {
        TestUser user = createSignedInUser();
        insertPlace("GOOGLE", "fresh", "Fresh Cafe", null, SULTANAHMET_LAT + 0.001, SULTANAHMET_LNG, "CAFE", clock.instant());
        insertPlace("GOOGLE", "old", "Old Cafe", null, SULTANAHMET_LAT + 0.0011, SULTANAHMET_LNG, "CAFE",
                clock.instant().minus(Duration.ofDays(31)));

        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "cafe", null)))
                .containsExactly("Fresh Cafe");

        settings.set(Settings.PLACES_CACHE_REFRESH_DAYS, 60, null);
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "cafe", null)))
                .containsExactly("Fresh Cafe", "Old Cafe");
        jdbc.update("UPDATE place SET last_synced_at = ? WHERE external_id IN ('fresh', 'old')",
                OffsetDateTime.ofInstant(clock.instant().minus(Duration.ofDays(70)), ZoneOffset.UTC));
        assertThat(names(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG, "cafe", null))).isEmpty();
    }

    @Test
    void nearbyValidatesItsArguments() {
        TestUser user = createSignedInUser();
        String token = user.accessToken();

        assertValidation(nearby(token, 91.0, 10.0));
        assertValidation(nearby(token, -90.5, 10.0));
        assertValidation(nearby(token, 10.0, 180.5));
        assertValidation(nearby(token, 10.0, -181.0));
        assertValidation(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, "a", null));
        assertValidation(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, "  a  ", null));
        assertValidation(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, "", null));
        assertValidation(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, null, 0));
        assertValidation(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, null, 51));
        assertValidation(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, null, -3));
        assertThat(nearby(token, 90.0, 180.0).errorCodeOrNull()).isNull();
        assertThat(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG, "  ab ", 1).errorCodeOrNull()).isNull();
    }

    // ---- text search -----------------------------------------------------------------------------------

    @Test
    void searchFindsLandmarksByTurkishNameEnglishNameAndLocality_BR19_2() {
        TestUser user = createSignedInUser();
        String token = user.accessToken();

        assertThat(names(search(token, "ayasofya", null, null, null))).containsExactly("Ayasofya");
        assertThat(names(search(token, "AYASOFYA", null, null, null))).containsExactly("Ayasofya");
        assertThat(names(search(token, "hagia sophia", null, null, null))).containsExactly("Ayasofya");
        assertThat(names(search(token, "blue mosque", null, null, null))).containsExactly("Sultanahmet Camii");
        assertThat(names(search(token, "Kız KULESİ", null, null, null))).containsExactly("Kız Kulesi");
        assertThat(names(search(token, "kiz kulesi", null, null, null))).containsExactly("Kız Kulesi");
        assertThat(names(search(token, "dolmabahce", null, null, null))).containsExactly("Dolmabahçe Sarayı");
        assertThat(names(search(token, "ayasofya fatih", null, null, null))).containsExactly("Ayasofya");
        assertThat(names(search(token, "ayasofya beyoglu", null, null, null))).isEmpty();
        assertThat(names(search(token, "zzzzzz", null, null, null))).isEmpty();
    }

    @Test
    void searchRanksNamePrefixThenNameContainsThenTheRest() {
        TestUser user = createSignedInUser();
        insertPlace("GOOGLE", "r1", "Manzara Ayasofya Teras", null, 39.0, 35.0, "CAFE", clock.instant());
        insertPlace("GOOGLE", "r2", "Ayasofya Pastanesi", null, 39.1, 35.1, "CAFE", clock.instant());
        insertPlace("GOOGLE", "r3", "Kitapevi", "Ayasofya Meydani 4", 39.2, 35.2, "OTHER", clock.instant());

        assertThat(names(search(user.accessToken(), "ayasofya", null, null, null)))
                .containsExactly("Ayasofya", "Ayasofya Pastanesi", "Manzara Ayasofya Teras", "Kitapevi");
    }

    @Test
    void searchMatchesTheAddress() {
        TestUser user = createSignedInUser();
        insertPlace("GOOGLE", "addr", "Corner Shop", "İstiklal Caddesi No: 5", 41.03, 28.97, "OTHER", clock.instant());

        assertThat(names(search(user.accessToken(), "istiklal caddesi", null, null, null))).containsExactly("Corner Shop");
    }

    @Test
    void theNearPositionFillsTheDistanceAndBiasesTheOrder() {
        TestUser user = createSignedInUser();
        insertPlace("GOOGLE", "far", "Park Cafe Far", null, 39.9, 32.8, "CAFE", clock.instant());
        insertPlace("GOOGLE", "near", "Park Cafe Near", null, 41.0, 29.0, "CAFE", clock.instant());

        GraphQlResponse farFirst = search(user.accessToken(), "park cafe", 39.9, 32.8, null);
        GraphQlResponse nearFirst = search(user.accessToken(), "park cafe", 41.0, 29.0, null);
        GraphQlResponse noPosition = search(user.accessToken(), "park cafe", null, null, null);

        assertThat(names(farFirst)).containsExactly("Park Cafe Far", "Park Cafe Near");
        assertThat(farFirst.<Integer>path("$.data.searchPlaces[0].distanceMeters")).isZero();
        assertThat(names(nearFirst)).containsExactly("Park Cafe Near", "Park Cafe Far");
        assertThat(nearFirst.<Integer>path("$.data.searchPlaces[1].distanceMeters"))
                .isEqualTo(GeoDistance.metersRoundedUp(41.0, 29.0, 39.9, 32.8));
        assertThat(noPosition.value("$.data.searchPlaces[0].distanceMeters")).isNull();
    }

    @Test
    void searchHonorsTheLimit() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 6; i++) {
            insertPlace("Cay Bahcesi " + i, 40.0 + i * 0.01, 30.0);
        }

        assertThat(names(search(user.accessToken(), "cay bahcesi", null, null, 3))).hasSize(3);
        assertThat(names(search(user.accessToken(), "cay bahcesi", null, null, null))).hasSize(6);
    }

    @Test
    void searchValidatesItsArguments() {
        TestUser user = createSignedInUser();
        String token = user.accessToken();

        assertValidation(search(token, "a", null, null, null));
        assertValidation(search(token, "   a   ", null, null, null));
        assertValidation(search(token, "", null, null, null));
        assertValidation(search(token, "x".repeat(101), null, null, null));
        assertValidation(search(token, "ayasofya", 95.0, 10.0, null));
        assertValidation(search(token, "ayasofya", 10.0, 190.0, null));
        assertValidation(search(token, "ayasofya", null, null, 0));
        assertValidation(search(token, "ayasofya", null, null, 51));
        assertThat(search(token, "  ab  ", null, null, null).errorCodeOrNull()).isNull();
        assertThat(search(token, "x".repeat(100), null, null, null).errorCodeOrNull()).isNull();
    }

    // ---- place detail ----------------------------------------------------------------------------------

    @Test
    void placeDetailCarriesTheViewerVisitInformation_PLC1() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID galata = seededPlaceId("LM_GALATA");
        OffsetDateTime first = OffsetDateTime.of(2026, 1, 2, 9, 30, 0, 0, ZoneOffset.UTC);
        OffsetDateTime last = OffsetDateTime.of(2026, 1, 9, 18, 5, 0, 0, ZoneOffset.UTC);
        jdbc.update("INSERT INTO user_place_visit VALUES (?, ?, 3, ?, ?)", user.id(), galata, first, last);

        GraphQlResponse mine = place(user.accessToken(), galata.toString());
        GraphQlResponse theirs = place(other.accessToken(), galata.toString());

        assertThat(mine.<String>path("$.data.place.name")).isEqualTo("Galata Kulesi");
        assertThat(mine.<Integer>path("$.data.place.viewerVisitCount")).isEqualTo(3);
        assertThat(mine.<String>path("$.data.place.viewerFirstVisitAt")).isEqualTo("2026-01-02T09:30:00.000Z");
        assertThat(mine.<String>path("$.data.place.viewerLastVisitAt")).isEqualTo("2026-01-09T18:05:00.000Z");
        assertThat(theirs.<Integer>path("$.data.place.viewerVisitCount")).isZero();
        assertThat(theirs.value("$.data.place.viewerFirstVisitAt")).isNull();
        assertThat(theirs.value("$.data.place.viewerLastVisitAt")).isNull();
        assertThat(mine.<String>path("$.data.place.category.name")).isEqualTo("Tarihi Yapı");
        assertThat(mine.<String>path("$.data.place.locality")).isEqualTo("Beyoğlu");
        assertThat(mine.value("$.data.place.photo")).isNull();
    }

    @Test
    void visitInformationAppearsInListsToo() {
        TestUser user = createSignedInUser();
        UUID sultanahmet = seededPlaceId("LM_SULTANAHMET");
        jdbc.update("INSERT INTO user_place_visit VALUES (?, ?, 2, ?, ?)", user.id(), sultanahmet,
                OffsetDateTime.now(ZoneOffset.UTC), OffsetDateTime.now(ZoneOffset.UTC));

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(response.<Integer>path("$.data.nearbyPlaces[0].place.viewerVisitCount")).isEqualTo(2);
        assertThat(response.<Integer>path("$.data.nearbyPlaces[1].place.viewerVisitCount")).isZero();
    }

    @Test
    void anUnknownPlaceIsPlaceNotFoundAndAMalformedIdIsValidationFailed() {
        TestUser user = createSignedInUser();

        assertThat(place(user.accessToken(), UUID.randomUUID().toString()).errorCode()).isEqualTo("PLACE_NOT_FOUND");
        assertThat(place(user.accessToken(), "not-a-uuid").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(place(user.accessToken(), "").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void grantsBadgeIsTrueInsideALandmarkZoneAndFalseOutsideOfEvery_D017() {
        TestUser user = createSignedInUser();
        // Galata Tower zone: 200 m around 41.0256, 28.9741. A cafe about 100 m away is inside, one about 600 m away is not.
        UUID inside = insertPlace("Cafe in the zone", 41.0265, 28.9741);
        UUID outside = insertPlace("Cafe outside the zone", 41.0310, 28.9741);
        UUID nowhere = insertPlace("Cafe in a village", 39.0, 36.0);

        assertThat(place(user.accessToken(), inside.toString()).<Boolean>path("$.data.place.grantsBadge")).isTrue();
        assertThat(place(user.accessToken(), outside.toString()).<Boolean>path("$.data.place.grantsBadge")).isFalse();
        assertThat(place(user.accessToken(), nowhere.toString()).<Boolean>path("$.data.place.grantsBadge")).isFalse();
        assertThat(place(user.accessToken(), seededPlaceId("LM_GALATA").toString())
                .<Boolean>path("$.data.place.grantsBadge")).isTrue();
    }

    @Test
    void aWideLandmarkZoneCoversPlacesFarFromTheLandmarkPoint_D017() {
        TestUser user = createSignedInUser();
        // Cappadocia zone: 6 000 m around 38.6431, 34.8289; a cafe 4 km north is inside.
        UUID cafe = insertPlace("Valley cafe", 38.6431 + 0.036, 34.8289);

        assertThat(place(user.accessToken(), cafe.toString()).<Boolean>path("$.data.place.grantsBadge")).isTrue();
    }

    // ---- reading never records a visit (EXP-7) --------------------------------------------------------------

    @Test
    void readingPlacesNeverRecordsAVisitOrChangesTheStats_EXP7() {
        TestUser user = createSignedInUser();
        UUID galata = seededPlaceId("LM_GALATA");
        OffsetDateTime first = OffsetDateTime.of(2026, 1, 2, 9, 30, 0, 0, ZoneOffset.UTC);
        jdbc.update("INSERT INTO user_place_visit VALUES (?, ?, 3, ?, ?)", user.id(), galata, first, first);
        jdbc.update("UPDATE user_stats SET checkin_count = 3, unique_place_count = 1 WHERE user_id = ?", user.id());
        String before = visitState(user);

        for (int round = 0; round < 2; round++) {
            String token = user.accessToken();
            assertThat(place(token, galata.toString()).errorCodeOrNull()).isNull();
            assertThat(place(token, seededPlaceId("LM_SULTANAHMET").toString()).errorCodeOrNull()).isNull();
            assertThat(nearby(token, SULTANAHMET_LAT, SULTANAHMET_LNG).errorCodeOrNull()).isNull();
            assertThat(search(token, "galata", null, null, null).errorCodeOrNull()).isNull();
            GraphQlResponse explore = graphql("""
                    query($p: PositionInput) { exploreSections(position: $p) { kind places { place { id viewerVisitCount } } } }""",
                    Map.of("p", Map.of("latitude", SULTANAHMET_LAT, "longitude", SULTANAHMET_LNG)), token);
            assertThat(explore.errorCodeOrNull()).isNull();
            assertThat(explore.<List<?>>path("$.data.exploreSections")).isNotEmpty();
        }

        assertThat(visitState(user)).isEqualTo(before);
        assertThat(place(user.accessToken(), galata.toString()).<Integer>path("$.data.place.viewerVisitCount")).isEqualTo(3);
        assertThat(place(user.accessToken(), seededPlaceId("LM_SULTANAHMET").toString())
                .<Integer>path("$.data.place.viewerVisitCount")).isZero();
    }

    /** The user's stats counters, visit rows and check-in rows as one comparable text. */
    private String visitState(TestUser user) {
        return jdbc.queryForList("SELECT checkin_count, unique_place_count FROM user_stats WHERE user_id = ?", user.id())
                + "|" + jdbc.queryForList(
                        "SELECT place_id, visit_count, first_visit_at, last_visit_at FROM user_place_visit WHERE user_id = ? ORDER BY place_id",
                        user.id())
                + "|" + jdbc.queryForObject("SELECT count(*) FROM checkin WHERE user_id = ?", Long.class, user.id());
    }

    private static List<String> names(GraphQlResponse response) {
        if (response.value("$.data.nearbyPlaces") != null) {
            return response.path("$.data.nearbyPlaces[*].place.name");
        }
        return response.path("$.data.searchPlaces[*].place.name");
    }

    private static void assertValidation(GraphQlResponse response) {
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCodeOrNull()).isEqualTo("VALIDATION_FAILED");
    }
}
