package com.gezgin.common.settings;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.ValidationFailedException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of the runtime settings (BR-2, ADM-4, ADM-9): lists every registered key with its type, default, current value
 * and bounds, and changes a value with the registry's validation. A change goes through {@link RuntimeSettings}, whose snapshot
 * is dropped after the commit (D-036), so it is effective for the next read on every request without a restart. The caller
 * (the admin module) checks the role and writes the audit row.
 */
@Service
public class AdminSettings {

    /** One setting as the admin API shows it; values are in their stored text form. */
    public record Entry(String key, String type, String defaultValue, String value, boolean overridden, int minimum,
            int maximum) {}

    private final RuntimeSettings settings;
    private final AppConfigRepository repository;

    AdminSettings(RuntimeSettings settings, AppConfigRepository repository) {
        this.settings = settings;
        this.repository = repository;
    }

    /** Every registered key in BR-2 order. */
    @Transactional(readOnly = true)
    public List<Entry> list() {
        Map<String, String> overrides = new LinkedHashMap<>();
        repository.findAll().forEach(row -> overrides.put(row.getKey(), row.getValue()));
        return Settings.all().stream().map(key -> entry(key, overrides.containsKey(key.name()))).toList();
    }

    /**
     * Sets or clears a value.
     *
     * @param value the new value; null removes the override so the default applies again
     * @throws ValidationFailedException {@code key/Unknown}, {@code value/Format} (not a number), {@code value/Range}
     *     (outside the bounds)
     */
    @Transactional
    public AdminChange<Entry> update(String key, String value, UUID adminId) {
        SettingKey<?> setting = Settings.all().stream().filter(candidate -> candidate.name().equals(key)).findFirst()
                .orElseThrow(() -> new ValidationFailedException("key", "Unknown"));
        Entry before = entry(setting, repository.existsById(key));
        write(setting, value, adminId);
        Entry after = entry(setting, value != null);
        return AdminChange.update(null, key, snapshot(before), snapshot(after), after);
    }

    private <T> void write(SettingKey<T> setting, String value, UUID adminId) {
        if (value == null) {
            settings.reset(setting);
            return;
        }
        T parsed;
        try {
            parsed = setting.parse(value.strip());
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("value", "Format");
        }
        if (!setting.withinBounds(parsed)) {
            throw new ValidationFailedException("value", "Range");
        }
        settings.set(setting, parsed, adminId);
    }

    private <T> Entry entry(SettingKey<T> key, boolean overridden) {
        return new Entry(key.name(), key.type(), key.formatValue(key.defaultValue()), key.formatValue(settings.get(key)),
                overridden, key.minimum(), key.maximum());
    }

    private static Map<String, Object> snapshot(Entry entry) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("value", entry.value());
        snapshot.put("overridden", entry.overridden());
        return snapshot;
    }
}
