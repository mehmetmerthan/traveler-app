package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** BR-2: effective radius = place override, else category value, else checkin.defaultRadiusMeters. */
class EffectiveRadiusTest {

    @Test
    void placeOverrideWins() {
        assertThat(EffectiveRadius.resolve(400, 1000, 200)).isEqualTo(400);
        assertThat(EffectiveRadius.resolve(50, null, 200)).isEqualTo(50);
    }

    @Test
    void categoryValueIsUsedWithoutOverride() {
        assertThat(EffectiveRadius.resolve(null, 1000, 200)).isEqualTo(1000);
    }

    @Test
    void defaultRadiusIsTheLastResort() {
        assertThat(EffectiveRadius.resolve(null, null, 200)).isEqualTo(200);
        assertThat(EffectiveRadius.resolve(null, null, 350)).isEqualTo(350);
    }
}
