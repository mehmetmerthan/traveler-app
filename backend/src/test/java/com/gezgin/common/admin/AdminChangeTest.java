package com.gezgin.common.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The audit documents hold the changed fields only (BR-20.4). */
class AdminChangeTest {

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    void anUpdateKeepsOnlyTheFieldsWhoseValueChanged() {
        AdminChange<String> change = AdminChange.update(UUID.randomUUID(), null, map("a", 1, "b", "x", "c", null),
                map("a", 1, "b", "y", "c", 5), "result");

        assertThat(change.before()).hasSize(2).containsEntry("b", "x").containsEntry("c", null);
        assertThat(change.after()).hasSize(2).containsEntry("b", "y").containsEntry("c", 5);
        assertThat(change.result()).isEqualTo("result");
    }

    @Test
    void anUpdateThatChangesNothingHasEmptyDocuments() {
        AdminChange<String> change = AdminChange.update(null, "key", map("a", 1), map("a", 1), "r");

        assertThat(change.before()).isEmpty();
        assertThat(change.after()).isEmpty();
        assertThat(change.entityKey()).isEqualTo("key");
    }

    @Test
    void aCreationHasNothingBeforeAndTheWholeSnapshotAfter() {
        AdminChange<String> change = AdminChange.create(UUID.randomUUID(), null, map("a", 1, "b", null), "r");

        assertThat(change.before()).isNull();
        assertThat(change.after()).containsEntry("a", 1).containsKey("b");
    }
}
