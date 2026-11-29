package com.gezgin.common.admin;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The outcome of one admin write as the module that owns the entity reports it: what changed, in a form the audit log (BR-20.4)
 * stores, and the entity as the admin API returns it. The owning module never writes the log itself; the admin module records
 * it in the same transaction.
 *
 * <p>{@code before} and {@code after} hold the changed fields only (for a creation {@code before} is null and {@code after}
 * holds every field), as plain JSON values, and never a name or an email of a person (DATA_MODEL section 9).
 *
 * @param entityId the id of the entity, null for an entity that has none (a configuration key)
 * @param entityKey the key or code of an entity without an id, otherwise null
 * @param result what the API answers
 */
public record AdminChange<T>(UUID entityId, String entityKey, Map<String, Object> before, Map<String, Object> after, T result) {

    /** An update: the snapshots before and after are reduced to the fields whose value differs. */
    public static <T> AdminChange<T> update(UUID entityId, String entityKey, Map<String, Object> beforeSnapshot,
            Map<String, Object> afterSnapshot, T result) {
        Map<String, Object> before = new LinkedHashMap<>();
        Map<String, Object> after = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : afterSnapshot.entrySet()) {
            Object old = beforeSnapshot.get(entry.getKey());
            if (!Objects.equals(old, entry.getValue())) {
                before.put(entry.getKey(), old);
                after.put(entry.getKey(), entry.getValue());
            }
        }
        return new AdminChange<>(entityId, entityKey, before, after, result);
    }

    /** A creation: nothing before, the whole snapshot after. */
    public static <T> AdminChange<T> create(UUID entityId, String entityKey, Map<String, Object> snapshot, T result) {
        return new AdminChange<>(entityId, entityKey, null, new LinkedHashMap<>(snapshot), result);
    }

    /** The same change with another API result (the admin module may assemble the answer from several sources). */
    public <R> AdminChange<R> withResult(R other) {
        return new AdminChange<>(entityId, entityKey, before, after, other);
    }
}
