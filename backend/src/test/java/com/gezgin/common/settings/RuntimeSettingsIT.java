package com.gezgin.common.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.support.IntegrationTestBase;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ARCHITECTURE section 3.3 and BR-2: database values override code defaults. */
class RuntimeSettingsIT extends IntegrationTestBase {

    @Test
    void returnsTheDefaultWhenNoRowExists() {
        assertThat(settings.get(Settings.CHECKIN_DEFAULT_RADIUS_METERS)).isEqualTo(200);
        assertThat(settings.get(Settings.MEDIA_MAX_UPLOAD_BYTES)).isEqualTo(5_242_880);
    }

    @Test
    void aRowOverridesTheDefault() {
        jdbc.update("INSERT INTO app_config (key, value, updated_at) VALUES (?, ?, now())",
                "checkin.defaultRadiusMeters", "350");
        settings.invalidate();

        assertThat(settings.get(Settings.CHECKIN_DEFAULT_RADIUS_METERS)).isEqualTo(350);
        assertThat(settings.get(Settings.CHECKIN_MAX_PHOTOS)).isEqualTo(5);
    }

    @Test
    void writeThenReadReturnsTheNewValueAndStoresWhoAndWhen() {
        UUID admin = createSignedInUser("ADMIN").id();
        assertThat(settings.get(Settings.CHECKIN_MAX_PER_HOUR)).isEqualTo(10);

        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 25, admin);

        assertThat(settings.get(Settings.CHECKIN_MAX_PER_HOUR)).isEqualTo(25);
        var row = jdbc.queryForMap("SELECT value, updated_by, updated_at FROM app_config WHERE key = ?",
                "checkin.maxPerHour");
        assertThat(row.get("value")).isEqualTo("25");
        assertThat(row.get("updated_by")).isEqualTo(admin);
        assertThat(((java.sql.Timestamp) row.get("updated_at")).toInstant())
                .isEqualTo(Instant.parse("2026-01-15T10:00:00Z"));
    }

    @Test
    void secondWriteReplacesTheFirst() {
        settings.set(Settings.COMMENT_MAX_LENGTH, 100, null);
        settings.set(Settings.COMMENT_MAX_LENGTH, 120, null);

        assertThat(settings.get(Settings.COMMENT_MAX_LENGTH)).isEqualTo(120);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app_config", Integer.class)).isEqualTo(1);
    }

    @Test
    void resetRestoresTheDefault() {
        settings.set(Settings.COMMENT_MAX_LENGTH, 100, null);
        settings.reset(Settings.COMMENT_MAX_LENGTH);

        assertThat(settings.get(Settings.COMMENT_MAX_LENGTH)).isEqualTo(500);
    }

    @Test
    void negativeValuesAreRejectedAndNothingIsStored() {
        assertThatThrownBy(() -> settings.set(Settings.CHECKIN_MAX_PER_DAY, -1, null))
                .isInstanceOfSatisfying(GezginException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThat(settings.get(Settings.CHECKIN_MAX_PER_DAY)).isEqualTo(50);
    }

    @Test
    void aMalformedStoredValueFallsBackToTheDefault() {
        jdbc.update("INSERT INTO app_config (key, value, updated_at) VALUES (?, ?, now())",
                "auth.codeMaxAttempts", "not-a-number");
        settings.invalidate();

        assertThat(settings.get(Settings.AUTH_CODE_MAX_ATTEMPTS)).isEqualTo(5);
    }
}
