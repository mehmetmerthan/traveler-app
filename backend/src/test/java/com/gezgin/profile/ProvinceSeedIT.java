package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** BR-8.1, BR-8.4, SEED_CATALOG section 4: the migration seeds exactly the 81 provinces of the catalog. */
class ProvinceSeedIT extends IntegrationTestBase {

    private static final Path CATALOG = Path.of("..", "docs", "product", "SEED_CATALOG.md");
    private static final Pattern CELL = Pattern.compile("\\|\\s*(\\d{2})\\s+([^|]+?)\\s*(?=\\|)");

    /** The table of section 4 of the catalog, read from the document itself. */
    private static Map<String, String> catalog() throws IOException {
        String text = Files.readString(CATALOG, StandardCharsets.UTF_8);
        int start = text.indexOf("## 4.");
        int end = text.indexOf("## 5.");
        Map<String, String> provinces = new LinkedHashMap<>();
        Matcher matcher = CELL.matcher(text.substring(start, end));
        while (matcher.find()) {
            provinces.put(matcher.group(1), matcher.group(2));
        }
        return provinces;
    }

    @Test
    void theCatalogItselfHas81ProvincesWithCodes01To81() throws IOException {
        Map<String, String> catalog = catalog();

        assertThat(catalog).hasSize(81);
        assertThat(catalog.keySet()).containsExactlyElementsOf(
                java.util.stream.IntStream.rangeClosed(1, 81).mapToObj(i -> String.format("%02d", i)).toList());
    }

    @Test
    void theProvinceTableHasExactlyTheCatalogRowsWithCodesNamesAndArtworkKeys_BR8_1() throws IOException {
        Map<String, String> catalog = catalog();

        List<Map<String, Object>> rows = jdbc.queryForList("SELECT code, name, artwork_key FROM province ORDER BY code");

        assertThat(rows).hasSize(81);
        Map<String, String> names = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String code = (String) row.get("code");
            names.put(code, (String) row.get("name"));
            assertThat(row.get("artwork_key")).as("artwork key of %s", code).isEqualTo("hometown-" + code);
        }
        assertThat(names).isEqualTo(catalog);
    }

    @Test
    void provincesOutsideThePlateRangeCannotBeInserted_BR8_1() {
        for (String code : new String[] {"00", "82", "ab", "1"}) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                    "INSERT INTO province (code, name, artwork_key) VALUES (?, 'Nowhere', 'hometown-x')", code))
                    .as(code).isInstanceOf(org.springframework.dao.DataAccessException.class);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM province", Integer.class)).isEqualTo(81);
    }

    @Test
    void provincesSurviveTheTestCleanup_BR8_1() {
        cleanDatabase();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM province", Integer.class)).isEqualTo(81);
    }
}
