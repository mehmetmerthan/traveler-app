package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.text.TextFolding;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** BR-18.1, BR-18.7, SEED_CATALOG sections 1 and 3.1: the migrations seed the categories and the 25 landmark places. */
class PlaceSeedIT extends PlaceTestBase {

    @org.springframework.beans.factory.annotation.Autowired
    private PlaceDirectory directory;

    private static final Path CATALOG = Path.of("..", "docs", "product", "SEED_CATALOG.md");
    private static final Pattern CATEGORY_ROW =
            Pattern.compile("\\|\\s*`([A-Z_]+)`\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*(default|wide)\\s*\\|");
    private static final Pattern LANDMARK_ROW = Pattern.compile("\\|\\s*\\d+\\s*\\|\\s*`(LM_[A-Z_]+)`\\s*\\|\\s*([^|]+?)\\s*\\|"
            + "\\s*([^|]+?)\\s*\\|\\s*([A-Z_]+)\\s*\\|\\s*(\\d{2})\\s*\\|\\s*([\\d.]+)\\s*\\|\\s*([\\d.]+)\\s*\\|\\s*(\\d+)\\s*\\|");

    private static String catalogSection(String from, String to) throws IOException {
        String text = Files.readString(CATALOG, StandardCharsets.UTF_8);
        return text.substring(text.indexOf(from), text.indexOf(to));
    }

    @Test
    void sixteenCategoriesInCatalogOrderWithNamesAndRadiusClasses_SEED_1() throws IOException {
        Matcher matcher = CATEGORY_ROW.matcher(catalogSection("## 1. Place categories", "## 2. Point rules"));
        List<String[]> expected = new java.util.ArrayList<>();
        while (matcher.find()) {
            expected.add(new String[] {matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4)});
        }
        assertThat(expected).hasSize(16);

        List<Map<String, Object>> rows =
                jdbc.queryForList("SELECT code, name_tr, name_en, checkin_radius_m, radius_class FROM place_category ORDER BY sort_order");

        assertThat(rows).hasSize(16);
        for (int i = 0; i < 16; i++) {
            String[] want = expected.get(i);
            assertThat(rows.get(i).get("code")).isEqualTo(want[0]);
            assertThat(rows.get(i).get("name_tr")).as(want[0]).isEqualTo(want[1]);
            assertThat(rows.get(i).get("name_en")).as(want[0]).isEqualTo(want[2]);
            assertThat(rows.get(i).get("radius_class")).as(want[0] + " radius class")
                    .isEqualTo("wide".equals(want[3]) ? "WIDE" : "DEFAULT");
            assertThat(rows.get(i).get("checkin_radius_m")).as(want[0] + " has no fixed radius (BR-2)").isNull();
            int expectedRadius = "wide".equals(want[3])
                    ? 1000 // the radius before V19, kept by the default of checkin.wideAreaRadiusMeters
                    : 200; // likewise for checkin.defaultRadiusMeters
            UUID probe = insertPlace("GOOGLE", "seed-probe-" + want[0], "Probe " + want[0], null, 40.0, 30.0, want[0],
                    clock.instant());
            assertThat(directory.find(probe).orElseThrow().effectiveRadiusMeters())
                    .as(want[0] + " effective radius with default settings").isEqualTo(expectedRadius);
            assertThat(PlaceCategoryCode.valueOf(want[0]).name()).isEqualTo(want[0]);
        }
        assertThat(PlaceCategoryCode.values()).hasSize(16);
    }

    @Test
    void twentyFiveLandmarkPlacesMatchTheCatalogStrictly_BR18_7() throws IOException {
        Matcher matcher = LANDMARK_ROW.matcher(catalogSection("### 3.1", "### 3.2"));
        Map<String, Object[]> expected = new LinkedHashMap<>();
        while (matcher.find()) {
            expected.put(matcher.group(1), new Object[] {matcher.group(2), matcher.group(4), matcher.group(5),
                    Double.parseDouble(matcher.group(6)), Double.parseDouble(matcher.group(7)),
                    Integer.parseInt(matcher.group(8))});
        }
        assertThat(expected).hasSize(25);

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT external_id, name, category_code, province_code, latitude, longitude, checkin_radius_m,
                       country_code, admin_area, name_normalized, search_text, provider
                FROM place WHERE provider = 'SEED' ORDER BY external_id""");

        assertThat(rows).hasSize(25);
        for (Map<String, Object> row : rows) {
            String code = (String) row.get("external_id");
            Object[] want = expected.get(code);
            assertThat(want).as(code).isNotNull();
            assertThat(row.get("name")).as(code).isEqualTo(want[0]);
            assertThat(row.get("category_code")).as(code).isEqualTo(want[1]);
            assertThat(row.get("province_code")).as(code).isEqualTo(want[2]);
            assertThat((double) row.get("latitude")).as(code).isEqualTo((double) want[3]);
            assertThat((double) row.get("longitude")).as(code).isEqualTo((double) want[4]);
            assertThat(row.get("checkin_radius_m")).as(code + " zone radius").isEqualTo(want[5]);
            assertThat(row.get("country_code")).isEqualTo("TR");
            assertThat(row.get("admin_area")).as(code).isEqualTo(
                    jdbc.queryForObject("SELECT name FROM province WHERE code = ?", String.class, want[2]));
            assertThat(row.get("name_normalized")).as(code).isEqualTo(TextFolding.fold((String) row.get("name")));
            assertThat((String) row.get("search_text")).as(code).startsWith((String) row.get("name_normalized"));
        }
    }

    @Test
    void landmarkIdsAreDerivedFromTheirCodes() {
        UUID topkapi = jdbc.queryForObject(
                "SELECT id FROM place WHERE provider = 'SEED' AND external_id = 'LM_TOPKAPI'", UUID.class);

        assertThat(topkapi).isEqualTo(jdbc.queryForObject(
                "SELECT md5('gezgin-seed-place:LM_TOPKAPI')::uuid", UUID.class));
    }

    @Test
    void aDuplicateProviderReferenceCannotBeStored_BR18_1() {
        insertPlace("GOOGLE", "ChIJ-dup", "First", null, 41.0, 29.0, "OTHER", clock.instant());

        assertThatThrownBy(() -> insertPlace("GOOGLE", "ChIJ-dup", "Second", null, 41.1, 29.1, "OTHER", clock.instant()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertPlace("SEED", "LM_TOPKAPI", "Again", null, 41.1, 29.1, "OTHER", clock.instant()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place WHERE external_id = 'ChIJ-dup'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void theSameExternalIdUnderAnotherProviderOrNoExternalIdIsAllowed() {
        insertPlace("GOOGLE", "shared-ref", "One", null, 41.0, 29.0, "OTHER", clock.instant());
        insertPlace("SEED", "shared-ref", "Two", null, 41.0, 29.0, "OTHER", clock.instant());
        insertPlace("GOOGLE", null, "Three", null, 41.0, 29.0, "OTHER", clock.instant());
        insertPlace("GOOGLE", null, "Four", null, 41.0, 29.0, "OTHER", clock.instant());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM place WHERE name IN ('One', 'Two', 'Three', 'Four')",
                Integer.class)).isEqualTo(4);
    }

    @Test
    void placeRowsRejectInvalidCoordinatesAndLowerCaseCountryCodes() {
        assertThatThrownBy(() -> insertPlace("GOOGLE", "bad-lat", "Bad", null, 91, 29, "OTHER", clock.instant()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO place (id, provider, name, name_normalized, search_text, category_code, latitude, longitude,
                                   country_code, created_at)
                VALUES (?, 'GOOGLE', 'X', 'x', 'x', 'OTHER', 1, 1, 'tr', ?)""",
                UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingAnAccountRemovesItsVisitSummariesAndKeepsThePlace_D049() {
        TestUser user = createSignedInUser();
        UUID place = seededPlaceId("LM_GALATA");
        jdbc.update("INSERT INTO user_place_visit VALUES (?, ?, 2, ?, ?)", user.id(), place,
                OffsetDateTime.now(ZoneOffset.UTC), OffsetDateTime.now(ZoneOffset.UTC));

        jdbc.update("DELETE FROM user_account WHERE id = ?", user.id());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_place_visit WHERE place_id = ?", Integer.class, place))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place WHERE id = ?", Integer.class, place)).isEqualTo(1);
    }
}
