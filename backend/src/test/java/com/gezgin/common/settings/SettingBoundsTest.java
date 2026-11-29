package com.gezgin.common.settings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** ADM-4, BR-2: the bounds the admin API enforces are sane for every registered key. */
class SettingBoundsTest {

    @Test
    void everyDefaultLiesInsideItsBoundsAndNoBoundIsNegative() {
        for (SettingKey<?> key : Settings.all()) {
            int value = Integer.parseInt(String.valueOf(key.defaultValue()));
            assertThat(key.minimum()).as(key.name()).isGreaterThanOrEqualTo(0).isLessThanOrEqualTo(key.maximum());
            assertThat(value).as(key.name() + " default").isBetween(key.minimum(), key.maximum());
        }
    }

    @Test
    void theBoundsOfTheKeysTheAppClampsMatchTheClamp() {
        assertThat(Settings.EXPLORE_PREVIEW_SIZE.minimum()).isEqualTo(1);
        assertThat(Settings.EXPLORE_PREVIEW_SIZE.maximum()).isEqualTo(10);
        assertThat(Settings.LEADERBOARD_PAGE_SIZE.minimum()).isEqualTo(1);
        assertThat(Settings.LEADERBOARD_PAGE_SIZE.maximum()).isEqualTo(50);
        assertThat(Settings.REPORT_MAX_PER_HOUR.minimum()).isZero();
    }
}
