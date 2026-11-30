package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** ADM-5, BR-20.3, D-057: edits of places and categories through the admin API, and what a provider refresh does to them. */
class AdminPlaceIT extends PlaceTestBase {

    static final String UPDATE = """
            mutation($i: AdminUpdatePlaceInput!) { adminUpdatePlace(input: $i) { id provider name category latitude longitude
                address locality adminArea provinceCode countryCode active adminEdited lastSyncedAt } }""";
    static final String CATEGORY = """
            mutation($i: AdminUpdatePlaceCategoryInput!) { adminUpdatePlaceCategory(input: $i) {
                code nameTr nameEn iconKey active checkInRadiusMeters sortOrder placeCount } }""";

    @Autowired
    PlaceStore store;

    private TestUser admin;
    private List<Map<String, Object>> categoryBackup;

    @BeforeEach
    void setUpAdministrator() {
        admin = createSignedInUser("ADMIN");
        categoryBackup = jdbc.queryForList("SELECT code, name_tr, name_en, icon_key, active FROM place_category");
    }

    @AfterEach
    void restoreCategories() {
        for (Map<String, Object> row : categoryBackup) {
            jdbc.update("UPDATE place_category SET name_tr = ?, name_en = ?, icon_key = ?, active = ? WHERE code = ?",
                    row.get("name_tr"), row.get("name_en"), row.get("icon_key"), row.get("active"), row.get("code"));
        }
    }

    private String adminToken() {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", admin.id(), admin.sessionId(), "ADMIN",
                clock.instant().plus(Duration.ofMinutes(15)));
    }

    private String userToken(TestUser user) {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", user.id(), user.sessionId(), "USER",
                clock.instant().plus(Duration.ofMinutes(15)));
    }

    private GraphQlResponse edit(Map<String, Object> input) {
        return graphql(UPDATE, Map.of("i", input), adminToken());
    }

    private GraphQlResponse editOk(Map<String, Object> input) {
        GraphQlResponse response = edit(input);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    private static ProviderPlace google(String ref, String name, double lat, double lng) {
        return new ProviderPlace("GOOGLE", ref, null, name, PlaceCategoryCode.CAFE, lat, lng, name + " Sok. 1", "Fatih",
                "Istanbul", null, "TR");
    }

    private int audits(String action) {
        return jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE action = ?", Integer.class, action);
    }

    // ---- places -----------------------------------------------------------------------------------

    @Test
    void thePlaceFieldsAreEditedAndSearchAndNearbyFollowTheEdit_ADM5() {
        TestUser viewer = createSignedInUser();
        UUID id = insertPlace("Old Name Cafe", 41.0000, 29.0000);

        Map<String, Object> input = new HashMap<>();
        input.put("id", id.toString());
        input.put("name", "Yeni Kafe");
        input.put("category", "CAFE");
        input.put("latitude", 41.0500);
        input.put("longitude", 29.0500);
        input.put("address", "Moda Cad. 5");
        input.put("locality", "Kadikoy");
        input.put("adminArea", "Istanbul");
        input.put("provinceCode", "34");
        GraphQlResponse response = editOk(input);
        assertThat(response.<Map<String, Object>>path("$.data.adminUpdatePlace")).containsEntry("name", "Yeni Kafe")
                .containsEntry("category", "CAFE").containsEntry("latitude", 41.05).containsEntry("longitude", 29.05)
                .containsEntry("address", "Moda Cad. 5").containsEntry("locality", "Kadikoy")
                .containsEntry("provinceCode", "34").containsEntry("active", true).containsEntry("adminEdited", true);
        assertThat(audits("PLACE_UPDATE")).isEqualTo(1);

        assertThat(search(userToken(viewer), "yeni kafe", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .containsExactly("Yeni Kafe");
        assertThat(search(userToken(viewer), "old name", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .isEmpty();
        assertThat(nearby(userToken(viewer), 41.0500, 29.0500).<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .contains("Yeni Kafe");
        assertThat(nearby(userToken(viewer), 41.0000, 29.0000).<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .doesNotContain("Yeni Kafe");
        // An empty text clears a nullable field.
        Map<String, Object> clear = new HashMap<>();
        clear.put("id", id.toString());
        clear.put("address", "");
        assertThat(editOk(clear).<String>path("$.data.adminUpdatePlace.address")).isNull();
        // The audit row holds the changed fields only.
        String after = jdbc.queryForObject("SELECT after_json::text FROM admin_audit_log WHERE action = 'PLACE_UPDATE' ORDER BY"
                + " jsonb_exists(after_json, 'name') DESC LIMIT 1", String.class);
        assertThat(after).contains("\"name\": \"Yeni Kafe\"").doesNotContain("provider");
    }

    @Test
    void onlyTheFieldsAnAdministratorEditedSurviveAProviderRefresh_D057() {
        provider("ref-edit-1", "Provider Name", 41.0100, 29.0100);
        UUID id = jdbc.queryForObject("SELECT id FROM place WHERE external_id = 'ref-edit-1'", UUID.class);
        provider("ref-plain-1", "Plain Provider", 41.0200, 29.0200);
        UUID plain = jdbc.queryForObject("SELECT id FROM place WHERE external_id = 'ref-plain-1'", UUID.class);

        Map<String, Object> input = new HashMap<>();
        input.put("id", id.toString());
        input.put("name", "Corrected Name");
        input.put("latitude", 41.0111);
        editOk(input);
        clock.advance(Duration.ofDays(31));

        // The provider is read again with different data for both places.
        provider("ref-edit-1", "Provider Name Changed", 41.0900, 29.0900);
        provider("ref-plain-1", "Plain Provider Changed", 41.0900, 29.0900);

        Map<String, Object> edited = jdbc.queryForMap("SELECT name, latitude, longitude, address, last_synced_at, admin_edited,"
                + " array_to_string(admin_fields, ',') AS fields FROM place WHERE id = ?", id);
        // Only the edited fields are frozen: the name and the latitude stay, the longitude and the address follow the provider.
        assertThat(edited).containsEntry("name", "Corrected Name").containsEntry("latitude", 41.0111)
                .containsEntry("longitude", 29.0900).containsEntry("admin_edited", true).containsEntry("fields", "latitude,name");
        assertThat(edited.get("address")).isEqualTo("Provider Name Changed Sok. 1");
        assertThat(jdbc.queryForObject("SELECT search_text FROM place WHERE id = ?", String.class, id))
                .contains("corrected name").contains("provider name changed sok");
        assertThat(((java.sql.Timestamp) edited.get("last_synced_at")).toInstant()).as("still fresh").isEqualTo(clock.instant());
        Map<String, Object> untouched = jdbc.queryForMap("SELECT name, latitude FROM place WHERE id = ?", plain);
        assertThat(untouched).containsEntry("name", "Plain Provider Changed").containsEntry("latitude", 41.09);
    }

    private void provider(String ref, String name, double lat, double lng) {
        store.store(google(ref, name, lat, lng));
    }

    @Test
    void hidingAPlaceTakesItOutOfSearchAndExploreAndCheckInsButKeepsItsHistory_ADM5() {
        TestUser viewer = createSignedInUser();
        UUID id = insertPlace("Hide Me Museum", 41.0000, 29.0000);
        assertThat(search(userToken(viewer), "hide me", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .containsExactly("Hide Me Museum");

        GraphQlResponse hidden = editOk(Map.of("id", id.toString(), "active", false));
        assertThat((Boolean) hidden.path("$.data.adminUpdatePlace.active")).isFalse();
        assertThat((Boolean) hidden.path("$.data.adminUpdatePlace.adminEdited")).as("active alone is not an edit of provider data")
                .isFalse();
        assertThat(search(userToken(viewer), "hide me", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .isEmpty();
        assertThat(nearby(userToken(viewer), 41.0000, 29.0000).<List<String>>path("$.data.nearbyPlaces[*].place.name"))
                .doesNotContain("Hide Me Museum");
        GraphQlResponse explore = graphql("{ exploreSections { kind places { place { name } } } }", Map.of(), userToken(viewer));
        assertThat(explore.<List<String>>path("$.data.exploreSections[*].places[*].place.name")).doesNotContain("Hide Me Museum");
        // No new check-in at it.
        Map<String, Object> position = Map.of("latitude", 41.0, "longitude", 29.0, "accuracyMeters", 10.0, "isMocked", false);
        GraphQlResponse checkIn = graphql("mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) { checkIn { id } } }",
                Map.of("i", Map.of("clientRequestId", UUID.randomUUID().toString(), "placeId", id.toString(), "position", position,
                        "mediaIds", List.of())), userToken(viewer));
        assertThat(checkIn.errorCode()).isEqualTo("PLACE_NOT_FOUND");
        // History still names it.
        assertThat(place(userToken(viewer), id.toString()).<String>path("$.data.place.name")).isEqualTo("Hide Me Museum");

        editOk(Map.of("id", id.toString(), "active", true));
        assertThat(search(userToken(viewer), "hide me", null, null, null).<List<String>>path("$.data.searchPlaces[*].place.name"))
                .containsExactly("Hide Me Museum");
    }

    @Test
    void placeInputIsValidated_ADM5() {
        UUID id = insertPlace("Valid Place", 41.0, 29.0);
        assertThat(violationsOf(edit(Map.of("id", id.toString(), "latitude", 91.0)))).containsExactly("latitude/Range");
        assertThat(violationsOf(edit(Map.of("id", id.toString(), "longitude", -181.0)))).containsExactly("longitude/Range");
        assertThat(violationsOf(edit(Map.of("id", id.toString(), "name", "   ")))).containsExactly("name/NotBlank");
        assertThat(violationsOf(edit(Map.of("id", id.toString(), "name", "x".repeat(256))))).containsExactly("name/Size");
        assertThat(violationsOf(edit(Map.of("id", id.toString(), "provinceCode", "99")))).containsExactly("provinceCode/Unknown");
        assertThat(violationsOf(edit(Map.of("id", id.toString(), "address", "a".repeat(501))))).containsExactly("address/Size");
        assertThat(edit(Map.of("id", UUID.randomUUID().toString(), "name", "x")).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(edit(Map.of("id", "nope", "name", "x")).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(jdbc.queryForObject("SELECT name FROM place WHERE id = ?", String.class, id)).isEqualTo("Valid Place");
        assertThat(audits("PLACE_UPDATE")).isZero();
    }

    private static List<String> violationsOf(GraphQlResponse response) {
        assertThat(response.errorCode()).as(response.body()).isEqualTo("VALIDATION_FAILED");
        List<Map<String, String>> fields = response.path("$.errors[0].extensions.fields");
        return fields.stream().map(f -> f.get("field") + "/" + f.get("rule")).toList();
    }

    @Test
    void theAdminListFindsPlacesIncludingHiddenOnes_ADM5() {
        UUID shown = insertPlace("Listed Alpha", 41.0, 29.0);
        UUID hidden = insertPlace("Listed Beta", 41.1, 29.1);
        jdbc.update("UPDATE place SET active = FALSE WHERE id = ?", hidden);
        String query = """
                query($s: String, $a: Boolean) { adminPlaces(search: $s, active: $a) { edges { node { id name active } } } }""";
        Map<String, Object> variables = new HashMap<>();
        variables.put("s", "listed");
        assertThat(graphql(query, variables, adminToken()).<List<String>>path("$.data.adminPlaces.edges[*].node.id"))
                .containsExactlyInAnyOrder(shown.toString(), hidden.toString());
        variables.put("a", false);
        assertThat(graphql(query, variables, adminToken()).<List<String>>path("$.data.adminPlaces.edges[*].node.id"))
                .containsExactly(hidden.toString());
    }

    // ---- categories -------------------------------------------------------------------------------

    @Test
    void categoriesAreListedAndTheirNamesIconAndActiveFlagAreEditable_ADM5() {
        TestUser viewer = createSignedInUser();
        UUID cafe = insertPlace("A Cafe", 41.0, 29.0);
        jdbc.update("UPDATE place SET category_code = 'CAFE' WHERE id = ?", cafe);
        GraphQlResponse list = graphql("{ adminPlaceCategories { code nameTr nameEn iconKey active checkInRadiusMeters sortOrder placeCount } }",
                Map.of(), adminToken());
        assertThat(list.<List<String>>path("$.data.adminPlaceCategories[*].code")).hasSize(16).startsWith("HISTORIC_SITE", "MUSEUM");
        assertThat(list.<Integer>path("$.data.adminPlaceCategories[8].placeCount")).isEqualTo(1);
        assertThat(list.<List<Integer>>path("$.data.adminPlaceCategories[?(@.code == 'PARK')].checkInRadiusMeters")).containsExactly(1000);
        assertThat(list.<List<Integer>>path("$.data.adminPlaceCategories[?(@.code == 'CAFE')].checkInRadiusMeters")).containsExactly(200);
        settings.set(com.gezgin.common.settings.Settings.CHECKIN_WIDE_AREA_RADIUS_METERS, 1500, null);
        GraphQlResponse widened = graphql("{ adminPlaceCategories { code checkInRadiusMeters } }", Map.of(), adminToken());
        assertThat(widened.<List<Integer>>path("$.data.adminPlaceCategories[?(@.code == 'PARK')].checkInRadiusMeters")).containsExactly(1500);
        assertThat(widened.<List<Integer>>path("$.data.adminPlaceCategories[?(@.code == 'CAFE')].checkInRadiusMeters")).containsExactly(200);

        GraphQlResponse changed = graphql(CATEGORY, Map.of("i", Map.of("code", "CAFE", "nameTr", "Kahve Evi", "nameEn", "Coffee House",
                "iconKey", "coffee-cup")), adminToken());
        assertThat(changed.value("$.errors")).as(changed.body()).isNull();
        assertThat(changed.<Map<String, Object>>path("$.data.adminUpdatePlaceCategory")).containsEntry("nameTr", "Kahve Evi")
                .containsEntry("iconKey", "coffee-cup").containsEntry("active", true);
        GraphQlResponse categories = graphql("{ placeCategories { code name iconKey } }", Map.of(), userToken(viewer));
        List<Map<String, Object>> rows = categories.path("$.data.placeCategories");
        assertThat(rows).anySatisfy(row -> assertThat(row).containsEntry("code", "CAFE").containsEntry("iconKey", "coffee-cup"));
        // The place carries the category's icon key and name.
        GraphQlResponse detail = place(userToken(viewer), cafe.toString());
        assertThat(detail.<String>path("$.data.place.category.iconKey")).isEqualTo("coffee-cup");

        // An inactive category is left out of the picker list; the places in it keep it.
        graphql(CATEGORY, Map.of("i", Map.of("code", "CAFE", "active", false)), adminToken());
        assertThat(graphql("{ placeCategories { code } }", Map.of(), userToken(viewer)).<List<String>>path("$.data.placeCategories[*].code"))
                .hasSize(15).doesNotContain("CAFE");
        assertThat(place(userToken(viewer), cafe.toString()).<String>path("$.data.place.category.code")).isEqualTo("CAFE");
        assertThat(audits("CATEGORY_UPDATE")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT entity_key FROM admin_audit_log WHERE action = 'CATEGORY_UPDATE' LIMIT 1", String.class))
                .isEqualTo("CAFE");
    }

    @Test
    void categoryInputIsValidatedAndNoCategoryCanBeCreated_ADM5() {
        assertThat(violationsOf(graphql(CATEGORY, Map.of("i", Map.of("code", "CAFE", "iconKey", "Not Valid")), adminToken())))
                .containsExactly("iconKey/Format");
        assertThat(violationsOf(graphql(CATEGORY, Map.of("i", Map.of("code", "CAFE", "nameEn", " ")), adminToken())))
                .containsExactly("nameEn/NotBlank");
        assertThat(violationsOf(graphql(CATEGORY, Map.of("i", Map.of("code", "CAFE", "nameTr", "x".repeat(81))), adminToken())))
                .containsExactly("nameTr/Size");
        // The code is an enum of the contract: a new code is a schema error, not data.
        assertThat(graphql(CATEGORY, Map.of("i", Map.of("code", "NIGHT_CLUB")), adminToken()).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(audits("CATEGORY_UPDATE")).isZero();
    }
}
