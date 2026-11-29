package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * ADM-5, D-057 with a remote provider: a hidden place is never returned by any path that stores provider results, and an
 * administrator's edit freezes only the edited fields over a refresh.
 */
@Import(PlaceRemoteProviderIT.FakeProviderConfig.class)
class AdminPlaceRemoteIT extends PlaceTestBase {

    @Autowired
    private PlaceRemoteProviderIT.FakeProvider provider;

    private TestUser admin;

    @BeforeEach
    void setUp() {
        provider.reset();
        admin = createSignedInUser("ADMIN");
    }

    private String adminToken() {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", admin.id(), admin.sessionId(), "ADMIN",
                clock.instant().plus(Duration.ofMinutes(15)));
    }

    private String userToken(TestUser user) {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", user.id(), user.sessionId(), "USER",
                clock.instant().plus(Duration.ofMinutes(15)));
    }

    private static ProviderPlace google(String ref, String name, double lat, double lng, String address) {
        return new ProviderPlace("GOOGLE", ref, null, name, PlaceCategoryCode.CAFE, lat, lng, address, "Fatih", "Istanbul", null,
                "TR");
    }

    private void edit(UUID id, Map<String, Object> fields) {
        Map<String, Object> input = new HashMap<>(fields);
        input.put("id", id.toString());
        GraphQlResponse response = graphql("mutation($i: AdminUpdatePlaceInput!) { adminUpdatePlace(input: $i) { id active } }",
                Map.of("i", input), adminToken());
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void aHiddenProviderPlaceIsNotReturnedByARemoteSearchNearbyOrExplore_ADM5() {
        TestUser viewer = createSignedInUser();
        ProviderPlace hidden = google("g-hidden", "Hidden Remote Cafe", 41.0100, 29.0100, "Gizli Sok. 1");
        ProviderPlace shown = google("g-shown", "Shown Remote Cafe", 41.0101, 29.0101, "Acik Sok. 2");
        provider.searchAnswer = List.of(hidden, shown);
        provider.nearbyAnswer = List.of(hidden, shown);
        assertThat(search(userToken(viewer), "remote cafe", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .containsExactlyInAnyOrder("Hidden Remote Cafe", "Shown Remote Cafe");
        UUID id = jdbc.queryForObject("SELECT id FROM place WHERE external_id = 'g-hidden'", UUID.class);

        edit(id, Map.of("active", false));

        // The provider still returns it: the stored row answers, and it is hidden.
        assertThat(search(userToken(viewer), "remote cafe", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .containsExactly("Shown Remote Cafe");
        assertThat(nearby(userToken(viewer), 41.0100, 29.0100).<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .contains("Shown Remote Cafe").doesNotContain("Hidden Remote Cafe");
        GraphQlResponse explore = graphql(
                "{ exploreSections(position: {latitude: 41.0100, longitude: 29.0100}) { places { place { name } } } }",
                Map.of(), userToken(viewer));
        assertThat(explore.<List<String>>path("$.data.exploreSections[*].places[*].place.name")).doesNotContain("Hidden Remote Cafe");
        // A new provider reference that is the same place by name and position (BR-18.6) reuses the hidden row: still hidden.
        provider.searchAnswer = List.of(google("g-hidden-2", "Hidden Remote Cafe", 41.0100, 29.0100, "Gizli Sok. 1"));
        assertThat(search(userToken(viewer), "hidden remote", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .isEmpty();
        assertThat(count("SELECT count(*) FROM place WHERE external_id = 'g-hidden-2'")).isZero();
        // History still resolves the place by id.
        assertThat(place(userToken(viewer), id.toString()).<String>path("$.data.place.name")).isEqualTo("Hidden Remote Cafe");
    }

    @Test
    void aRefreshFreezesOnlyTheEditedFieldsAndTheRestFollowsTheProvider_D057() {
        provider.nearbyAnswer = List.of(google("g-edit", "Provider Name", 41.0100, 29.0100, "Old Sok. 1"));
        TestUser viewer = createSignedInUser();
        nearby(userToken(viewer), 41.0100, 29.0100);
        UUID id = jdbc.queryForObject("SELECT id FROM place WHERE external_id = 'g-edit'", UUID.class);

        edit(id, Map.of("name", "Edited Name"));
        clock.advance(Duration.ofDays(5));
        provider.nearbyAnswer = List.of(google("g-edit", "Provider Name 2", 41.0150, 29.0150, "New Sok. 9"));
        nearby(userToken(viewer), 41.0150, 29.0150);

        Map<String, Object> row = jdbc.queryForMap("SELECT name, latitude, longitude, address, last_synced_at FROM place WHERE id = ?",
                id);
        assertThat(row).containsEntry("name", "Edited Name").containsEntry("latitude", 41.015).containsEntry("longitude", 29.015)
                .containsEntry("address", "New Sok. 9");
        assertThat(((java.sql.Timestamp) row.get("last_synced_at")).toInstant()).isEqualTo(clock.instant());

        // Editing the coordinates later freezes them as well; the name stays frozen, the address still follows.
        edit(id, Map.of("latitude", 41.0200, "longitude", 29.0200));
        provider.nearbyAnswer = List.of(google("g-edit", "Provider Name 3", 41.0300, 29.0300, "Newest Sok. 3"));
        nearby(userToken(viewer), 41.0300, 29.0300);
        row = jdbc.queryForMap("SELECT name, latitude, longitude, address FROM place WHERE id = ?", id);
        assertThat(row).containsEntry("name", "Edited Name").containsEntry("latitude", 41.02).containsEntry("longitude", 29.02)
                .containsEntry("address", "Newest Sok. 3");
        assertThat(jdbc.queryForObject("SELECT array_to_string(admin_fields, ',') FROM place WHERE id = ?", String.class, id))
                .isEqualTo("latitude,longitude,name");
    }
}
