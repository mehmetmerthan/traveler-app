package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.place.PlaceProviderException.Kind;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * BR-18.1, BR-18.3, BR-18.4 to BR-18.6 with a remote adapter: a scripted fake plays the provider, everything else (service,
 * store, SQL, GraphQL) is real. Covers upsert with {@code last_synced_at}, de-duplication within 150 m, the refresh of
 * stale data, provider failures and the uniqueness of the provider reference under concurrent upserts.
 */
@Import(PlaceRemoteProviderIT.FakeProviderConfig.class)
class PlaceRemoteProviderIT extends PlaceTestBase {

    /** A scriptable remote provider. */
    static final class FakeProvider implements PlaceProvider {
        List<ProviderPlace> nearbyAnswer = new ArrayList<>();
        List<ProviderPlace> searchAnswer = new ArrayList<>();
        Optional<ProviderPlace> detailsAnswer = Optional.empty();
        PlaceProviderException failure;
        int calls;
        int detailCalls;

        void reset() {
            nearbyAnswer = new ArrayList<>();
            searchAnswer = new ArrayList<>();
            detailsAnswer = Optional.empty();
            failure = null;
            calls = 0;
            detailCalls = 0;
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
            calls++;
            if (failure != null) {
                throw failure;
            }
            return nearbyAnswer;
        }

        @Override
        public List<ProviderPlace> search(TextSearch search) {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return searchAnswer;
        }

        @Override
        public Optional<ProviderPlace> details(String externalId) {
            detailCalls++;
            if (failure != null) {
                throw failure;
            }
            return detailsAnswer;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeProviderConfig {
        @Bean
        @Primary
        FakeProvider fakeProvider() {
            return new FakeProvider();
        }
    }

    @Autowired
    private FakeProvider provider;

    @Autowired
    private PlaceStore store;

    @BeforeEach
    void resetProvider() {
        provider.reset();
    }

    private static ProviderPlace google(String ref, String name, double lat, double lng) {
        return new ProviderPlace("GOOGLE", ref, null, name, PlaceCategoryCode.CAFE, lat, lng, name + " Sok. 1",
                "Fatih", "İstanbul", null, "TR");
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void nearbyStoresWhatTheProviderReturnsAndEveryResultHasAnId_D056() {
        TestUser user = createSignedInUser();
        provider.nearbyAnswer = List.of(google("g-1", "Karakoy Cafe", 41.0060, 28.9770),
                google("g-2", "Bahce Cafe", 41.0070, 28.9780));

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(response.<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .containsExactly("Sultanahmet Camii", "Karakoy Cafe", "Bahce Cafe", "Ayasofya");
        List<String> ids = response.path("$.data.nearbyPlaces[*].place.id");
        ids.forEach(id -> assertThat(UUID.fromString(id)).isNotNull());
        assertThat(count("SELECT count(*) FROM place WHERE provider = 'GOOGLE'")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT last_synced_at FROM place WHERE external_id = 'g-1'",
                java.time.OffsetDateTime.class).toInstant()).isEqualTo(clock.instant());
        assertThat(provider.calls).isEqualTo(1);
    }

    @Test
    void regionFieldsAndTheProvinceCodeAreStored_BR18_5() {
        TestUser user = createSignedInUser();
        provider.nearbyAnswer = List.of(
                google("g-tr", "Region Cafe", 41.0060, 28.9770),
                new ProviderPlace("GOOGLE", "g-fr", null, "Paris Cafe", PlaceCategoryCode.CAFE, 41.0061, 28.9771,
                        "Rue 1", "Paris", "Île-de-France", null, "FR"));

        nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        var turkish = jdbc.queryForMap("SELECT * FROM place WHERE external_id = 'g-tr'");
        assertThat(turkish.get("country_code")).isEqualTo("TR");
        assertThat(turkish.get("admin_area")).isEqualTo("İstanbul");
        assertThat(turkish.get("province_code")).isEqualTo("34");
        assertThat(turkish.get("locality")).isEqualTo("Fatih");
        assertThat(turkish.get("category_code")).isEqualTo("CAFE");
        var french = jdbc.queryForMap("SELECT * FROM place WHERE external_id = 'g-fr'");
        assertThat(french.get("country_code")).isEqualTo("FR");
        assertThat(french.get("province_code")).isNull();
    }

    @Test
    void theSameProviderPlaceIsUpdatedNotStoredTwiceAndItsSyncTimeMoves_BR18_1() {
        TestUser user = createSignedInUser();
        provider.nearbyAnswer = List.of(google("g-1", "Karakoy Cafe", 41.0060, 28.9770));
        nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);
        clock.advance(Duration.ofMinutes(5));
        provider.nearbyAnswer = List.of(google("g-1", "Karakoy Cafe Renamed", 41.0060, 28.9770));

        GraphQlResponse second = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(count("SELECT count(*) FROM place WHERE external_id = 'g-1'")).isEqualTo(1);
        assertThat(second.<List<String>>path("$.data.nearbyPlaces[*].place.name")).contains("Karakoy Cafe Renamed");
        assertThat(jdbc.queryForObject("SELECT last_synced_at FROM place WHERE external_id = 'g-1'",
                java.time.OffsetDateTime.class).toInstant()).isEqualTo(clock.instant());
        assertThat(jdbc.queryForObject("SELECT name_normalized FROM place WHERE external_id = 'g-1'", String.class))
                .isEqualTo("karakoy cafe renamed");
    }

    @Test
    void aProviderPlaceWithAnUnknownReferenceNearAStoredPlaceOfTheSameNameIsReused_BR18_6() {
        TestUser user = createSignedInUser();
        UUID ayasofya = seededPlaceId("LM_AYASOFYA");
        // About 100 m from the seeded Hagia Sophia (41.0086, 28.9802), same name once folded.
        provider.nearbyAnswer = List.of(google("g-aya", "AYASOFYA", 41.0095, 28.9802));

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(count("SELECT count(*) FROM place WHERE external_id = 'g-aya'")).isZero();
        assertThat(response.<List<String>>path("$.data.nearbyPlaces[*].place.id"))
                .containsOnlyOnce(ayasofya.toString());
        assertThat(count("SELECT count(*) FROM place WHERE provider = 'GOOGLE'")).isZero();
    }

    @Test
    void aSameNamePlaceBeyond150MetersOrAPlaceWithAnotherNameIsAddedAsNew_BR18_6() {
        TestUser user = createSignedInUser();
        // 200 m from the seed: too far to be the same place. 100 m away with another name: another place.
        provider.nearbyAnswer = List.of(google("far", "Ayasofya", 41.0104, 28.9802),
                google("other", "Ayasofya Pastanesi", 41.0095, 28.9802));

        nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(count("SELECT count(*) FROM place WHERE external_id IN ('far', 'other')")).isEqualTo(2);
    }

    @Test
    void theReferenceStaysUniqueUnderConcurrentUpserts_BR18_1() throws Exception {
        ProviderPlace place = google("race", "Race Cafe", 40.5, 30.5);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Optional<PlaceRow>>> futures = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                Callable<Optional<PlaceRow>> task = () -> store.store(place);
                futures.add(pool.submit(task));
            }
            for (Future<Optional<PlaceRow>> future : futures) {
                assertThat(future.get()).isPresent();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(count("SELECT count(*) FROM place WHERE provider = 'GOOGLE' AND external_id = 'race'")).isEqualTo(1);
    }

    @Test
    void unusableProviderPlacesAreIgnored() {
        TestUser user = createSignedInUser();
        provider.nearbyAnswer = List.of(
                new ProviderPlace("GOOGLE", " ", null, "No ref", PlaceCategoryCode.CAFE, 41.0, 29.0, null, null, null,
                        null, "TR"),
                new ProviderPlace("GOOGLE", "x", null, " ", PlaceCategoryCode.CAFE, 41.0, 29.0, null, null, null, null, "TR"),
                new ProviderPlace("GOOGLE", "y", null, "No country", PlaceCategoryCode.CAFE, 41.0, 29.0, null, null, null,
                        null, null));

        GraphQlResponse response = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(response.errorCodeOrNull()).isNull();
        assertThat(count("SELECT count(*) FROM place WHERE provider = 'GOOGLE'")).isZero();
    }

    @Test
    void aProviderFailureFallsBackToStoredPlacesWithoutAnError() {
        TestUser user = createSignedInUser();
        provider.failure = new PlaceProviderException(Kind.QUOTA_EXCEEDED, "Google Places answered HTTP 429");

        GraphQlResponse nearby = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);
        GraphQlResponse search = search(user.accessToken(), "ayasofya", null, null, null);

        assertThat(nearby.errorCodeOrNull()).isNull();
        assertThat(nearby.<List<String>>path("$.data.nearbyPlaces[*].place.name")).containsExactly("Sultanahmet Camii", "Ayasofya");
        assertThat(search.errorCodeOrNull()).isNull();
        assertThat(search.<List<String>>path("$.data.searchPlaces[*].place.name")).containsExactly("Ayasofya");
        assertThat(provider.calls).isEqualTo(2);
    }

    @Test
    void searchPutsTheProviderResultsFirstInTheProviderOrderAndStoresThem() {
        TestUser user = createSignedInUser();
        provider.searchAnswer = List.of(google("s-1", "Blue Mosque Souvenirs", 41.0055, 28.9769),
                google("s-2", "Mosque Garden", 41.0050, 28.9760));

        GraphQlResponse response = search(user.accessToken(), "blue mosque", SULTANAHMET_LAT, SULTANAHMET_LNG, null);

        assertThat(response.<List<String>>path("$.data.searchPlaces[*].place.name"))
                .containsExactly("Blue Mosque Souvenirs", "Mosque Garden", "Sultanahmet Camii");
        assertThat(count("SELECT count(*) FROM place WHERE external_id IN ('s-1', 's-2')")).isEqualTo(2);
        assertThat(response.<Integer>path("$.data.searchPlaces[0].distanceMeters")).isPositive();
    }

    @Test
    void storedProviderDataOlderThanTheRefreshWindowIsRefreshedWhenTheDetailIsRead_BR18_3() {
        TestUser user = createSignedInUser();
        UUID old = insertPlace("GOOGLE", "stale-1", "Old Name", null, 41.1, 29.1, "CAFE",
                clock.instant().minus(Duration.ofDays(45)));
        provider.detailsAnswer = Optional.of(google("stale-1", "New Name", 41.1002, 29.1002));

        GraphQlResponse response = place(user.accessToken(), old.toString());

        assertThat(provider.detailCalls).isEqualTo(1);
        assertThat(response.<String>path("$.data.place.name")).isEqualTo("New Name");
        assertThat(jdbc.queryForObject("SELECT last_synced_at FROM place WHERE id = ?",
                java.time.OffsetDateTime.class, old).toInstant()).isEqualTo(clock.instant());
        assertThat(count("SELECT count(*) FROM place WHERE external_id = 'stale-1'")).isEqualTo(1);
    }

    @Test
    void freshDataIsNotRefreshedAndAFailedRefreshStillServesTheStoredPlace() {
        TestUser user = createSignedInUser();
        UUID fresh = insertPlace("GOOGLE", "fresh-1", "Fresh Name", null, 41.1, 29.1, "CAFE",
                clock.instant().minus(Duration.ofDays(5)));
        UUID stale = insertPlace("GOOGLE", "stale-2", "Stale Name", null, 41.2, 29.2, "CAFE",
                clock.instant().minus(Duration.ofDays(45)));
        provider.failure = new PlaceProviderException(Kind.UNAVAILABLE, "Google Places could not be reached");

        GraphQlResponse freshResponse = place(user.accessToken(), fresh.toString());
        int callsAfterFresh = provider.detailCalls;
        GraphQlResponse staleResponse = place(user.accessToken(), stale.toString());

        assertThat(callsAfterFresh).isZero();
        assertThat(freshResponse.<String>path("$.data.place.name")).isEqualTo("Fresh Name");
        assertThat(provider.detailCalls).isEqualTo(1);
        assertThat(staleResponse.errorCodeOrNull()).isNull();
        assertThat(staleResponse.<String>path("$.data.place.name")).isEqualTo("Stale Name");
    }

    @Test
    void seededLandmarksAreNeverRefreshedAtTheProvider() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE place SET last_synced_at = ? WHERE external_id = 'LM_GALATA'",
                java.time.OffsetDateTime.ofInstant(clock.instant().minus(Duration.ofDays(400)), java.time.ZoneOffset.UTC));

        GraphQlResponse response;
        try {
            response = place(user.accessToken(), seededPlaceId("LM_GALATA").toString());
        } finally {
            jdbc.update("UPDATE place SET last_synced_at = NULL WHERE external_id = 'LM_GALATA'");
        }

        assertThat(response.<String>path("$.data.place.name")).isEqualTo("Galata Kulesi");
        assertThat(provider.detailCalls).isZero();
    }
}
