package com.gezgin.notification;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Push preferences per notification type (BR-15.5, SET-2). Only overrides are stored; a type without a row has push
 * enabled (SEED_CATALOG section 6). In-app notifications are recorded whatever the preference says.
 */
@Service
public class NotificationPreferenceService {

    /** One entry of the {@code NotificationPreference} GraphQL type. */
    public record Preference(NotificationType type, boolean pushEnabled) {}

    private final JdbcClient jdbc;
    private final Clock clock;

    NotificationPreferenceService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** All eight types in enum order, defaults applied. */
    @Transactional(readOnly = true)
    public List<Preference> all(UUID userId) {
        Map<NotificationType, Boolean> stored = new EnumMap<>(NotificationType.class);
        jdbc.sql("SELECT type, push_enabled FROM notification_preference WHERE user_id = :user")
                .param("user", userId)
                .query((rs, n) -> stored.put(NotificationType.valueOf(rs.getString("type")),
                        rs.getBoolean("push_enabled")))
                .list();
        List<Preference> preferences = new ArrayList<>();
        for (NotificationType type : NotificationType.values()) {
            preferences.add(new Preference(type, stored.getOrDefault(type, true)));
        }
        return List.copyOf(preferences);
    }

    /** Whether push messages of the type are delivered to the user; Phase 4 asks this before sending. */
    @Transactional(readOnly = true)
    public boolean isPushEnabled(UUID userId, NotificationType type) {
        return jdbc.sql("SELECT push_enabled FROM notification_preference WHERE user_id = :user AND type = :type")
                .param("user", userId).param("type", type.name()).query(Boolean.class).optional().orElse(true);
    }

    /** Stores the preference (idempotent) and returns all eight. */
    @Transactional
    public List<Preference> set(UUID userId, NotificationType type, boolean pushEnabled) {
        jdbc.sql("""
                INSERT INTO notification_preference (user_id, type, push_enabled, updated_at)
                VALUES (:user, :type, :enabled, :now)
                ON CONFLICT (user_id, type) DO UPDATE SET push_enabled = EXCLUDED.push_enabled,
                                                         updated_at = EXCLUDED.updated_at
                """)
                .param("user", userId).param("type", type.name()).param("enabled", pushEnabled)
                .param("now", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)).update();
        return all(userId);
    }

    /** Deletes every preference of the user (account deletion). */
    void erase(UUID userId) {
        jdbc.sql("DELETE FROM notification_preference WHERE user_id = :user").param("user", userId).update();
    }
}
