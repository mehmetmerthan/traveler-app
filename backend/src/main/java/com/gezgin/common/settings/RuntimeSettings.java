package com.gezgin.common.settings;

import com.gezgin.common.error.ValidationFailedException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;

/**
 * Typed access to the runtime settings of BR-2. A row in {@code app_config} overrides the default
 * declared in {@link Settings}. Overrides are cached in memory as one snapshot; every write through
 * this class invalidates it once the transaction has committed. Rows changed by other means (manual
 * SQL) are picked up after {@link #invalidate()} or a restart.
 */
@Service
public class RuntimeSettings {

    private static final Logger LOG = LoggerFactory.getLogger(RuntimeSettings.class);

    private final AppConfigRepository repository;
    private final Clock clock;
    private volatile Map<String, String> overrides;

    RuntimeSettings(AppConfigRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** The effective value: the stored override if any, otherwise the key's default. */
    public <T> T get(SettingKey<T> key) {
        String stored = snapshot().get(key.name());
        if (stored == null) {
            return key.defaultValue();
        }
        try {
            return key.parse(stored);
        } catch (IllegalArgumentException e) {
            LOG.warn("Ignoring malformed stored value for setting {}; using the default", key.name());
            return key.defaultValue();
        }
    }

    /**
     * Stores an override. Used by the admin API and by tests.
     *
     * @param updatedBy the admin making the change, or {@code null} for system changes
     * @throws ValidationFailedException when the value is not acceptable for the key
     */
    @Transactional
    public <T> void set(SettingKey<T> key, T value, UUID updatedBy) {
        if (value == null || !key.isValid(value)) {
            throw new ValidationFailedException(key.name(), "Invalid");
        }
        repository.save(new AppConfigEntry(key.name(), key.format(value), updatedBy, clock.instant()));
        invalidateAfterCommit();
    }

    /** Removes the override so the default applies again. */
    @Transactional
    public void reset(SettingKey<?> key) {
        repository.deleteById(key.name());
        invalidateAfterCommit();
    }

    /** Drops the cached snapshot; the next read reloads it from the database. */
    public void invalidate() {
        overrides = null;
    }

    private void invalidateAfterCommit() {
        invalidate();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    invalidate();
                }
            });
        }
    }

    private Map<String, String> snapshot() {
        Map<String, String> current = overrides;
        if (current == null) {
            Map<String, String> loaded = new HashMap<>();
            repository.findAll().forEach(row -> loaded.put(row.getKey(), row.getValue()));
            current = Map.copyOf(loaded);
            overrides = current;
        }
        return current;
    }
}
