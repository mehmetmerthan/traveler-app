package com.gezgin.place;

import com.gezgin.common.text.TextFolding;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Finds the plate code of a Turkish province from the first-level administrative area a provider returns (BR-18.5,
 * BR-1.3). Names are compared folded (case, accents, Turkish letters) and a trailing "province" or "ili" is ignored.
 * The 81 provinces never change at runtime, so the table is read once.
 */
@Component
class ProvinceLookup {

    private final JdbcClient jdbc;
    private volatile Map<String, String> byFoldedName;

    ProvinceLookup(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The plate code {@code 01} to {@code 81}, or empty when the name matches no province. */
    Optional<String> codeOf(String adminArea) {
        if (adminArea == null || adminArea.isBlank()) {
            return Optional.empty();
        }
        String folded = TextFolding.fold(adminArea);
        for (String suffix : new String[] {" province", " ili"}) {
            if (folded.endsWith(suffix)) {
                folded = folded.substring(0, folded.length() - suffix.length());
            }
        }
        return Optional.ofNullable(names().get(folded));
    }

    private Map<String, String> names() {
        Map<String, String> loaded = byFoldedName;
        if (loaded == null) {
            Map<String, String> map = new HashMap<>();
            jdbc.sql("SELECT code, name FROM province")
                    .query((rs, n) -> map.put(TextFolding.fold(rs.getString("name")), rs.getString("code")))
                    .list();
            byFoldedName = loaded = Map.copyOf(map);
        }
        return loaded;
    }
}
