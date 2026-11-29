package com.gezgin.common.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** BR-2: the registry must contain exactly the keys of the BR-2 table with exactly its defaults and its Min and Max. */
class SettingsRegistryTest {

    private static final Path BUSINESS_RULES = Path.of("..", "docs", "product", "BUSINESS_RULES.md");
    private static final Pattern ROW = Pattern.compile("^\\| `([A-Za-z.]+)` \\| (\\d+) \\| (\\d+) \\| (\\d+) \\|");

    @Test
    void registryEqualsTheBr2Table() throws IOException {
        Map<String, List<Integer>> documented = readBr2Table();
        Map<String, Object> registered = new LinkedHashMap<>();
        Map<String, Object> documentedDefaults = new LinkedHashMap<>();
        for (SettingKey<?> key : Settings.all()) {
            registered.put(key.name(), key.defaultValue());
        }
        documented.forEach((name, values) -> documentedDefaults.put(name, values.get(0)));
        assertThat(documented).as("BR-2 table was found and parsed").hasSize(24);
        assertThat(registered).containsExactlyInAnyOrderEntriesOf(documentedDefaults);
    }

    @Test
    void theBoundsOfEveryKeyEqualTheMinAndMaxOfTheBr2Table_ADM4() throws IOException {
        Map<String, List<Integer>> documented = readBr2Table();
        for (SettingKey<?> key : Settings.all()) {
            List<Integer> row = documented.get(key.name());
            assertThat(row).as(key.name() + " has a row").isNotNull();
            assertThat(key.minimum()).as(key.name() + " min").isEqualTo(row.get(1));
            assertThat(key.maximum()).as(key.name() + " max").isEqualTo(row.get(2));
        }
    }

    @Test
    void everyKeyIsRegisteredOnceAndNamesAreUnique() {
        assertThat(Settings.all().stream().map(SettingKey::name)).doesNotHaveDuplicates();
    }

    /** Reads the rows between the "## BR-2 Configuration" heading and the next heading: default, min, max. */
    private static Map<String, List<Integer>> readBr2Table() throws IOException {
        Map<String, List<Integer>> rows = new LinkedHashMap<>();
        boolean inSection = false;
        for (String line : Files.readAllLines(BUSINESS_RULES)) {
            if (line.startsWith("## ")) {
                inSection = line.startsWith("## BR-2 ");
                continue;
            }
            Matcher m = ROW.matcher(line);
            if (inSection && m.find()) {
                rows.put(m.group(1), List.of(Integer.valueOf(m.group(2)), Integer.valueOf(m.group(3)),
                        Integer.valueOf(m.group(4))));
            }
        }
        return rows;
    }
}
