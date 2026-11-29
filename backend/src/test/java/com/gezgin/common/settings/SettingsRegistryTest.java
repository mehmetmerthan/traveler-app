package com.gezgin.common.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** BR-2: the registry must contain exactly the keys of the BR-2 table with exactly its defaults. */
class SettingsRegistryTest {

    private static final Path BUSINESS_RULES = Path.of("..", "docs", "product", "BUSINESS_RULES.md");
    private static final Pattern ROW = Pattern.compile("^\\| `([A-Za-z.]+)` \\| (\\d+) \\|");

    @Test
    void registryEqualsTheBr2Table() throws IOException {
        Map<String, Integer> documented = readBr2Table();
        Map<String, Object> registered = new LinkedHashMap<>();
        for (SettingKey<?> key : Settings.all()) {
            registered.put(key.name(), key.defaultValue());
        }
        assertThat(documented).as("BR-2 table was found and parsed").hasSize(23);
        assertThat(registered).containsExactlyInAnyOrderEntriesOf(Map.copyOf(documented));
    }

    @Test
    void everyKeyIsRegisteredOnceAndNamesAreUnique() {
        assertThat(Settings.all().stream().map(SettingKey::name)).doesNotHaveDuplicates();
    }

    /** Reads the rows between the "## BR-2 Configuration" heading and the next heading. */
    private static Map<String, Integer> readBr2Table() throws IOException {
        Map<String, Integer> rows = new LinkedHashMap<>();
        boolean inSection = false;
        for (String line : Files.readAllLines(BUSINESS_RULES)) {
            if (line.startsWith("## ")) {
                inSection = line.startsWith("## BR-2 ");
                continue;
            }
            Matcher m = ROW.matcher(line);
            if (inSection && m.find()) {
                rows.put(m.group(1), Integer.valueOf(m.group(2)));
            }
        }
        return rows;
    }
}
