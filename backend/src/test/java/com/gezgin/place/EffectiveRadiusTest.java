package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** BR-2: effective radius = place override, else category fixed radius, else the setting of the category's radius class. */
class EffectiveRadiusTest {

    @Test
    void placeOverrideWinsOverEverything() {
        assertThat(EffectiveRadius.resolve(400, 900, RadiusClass.WIDE, 200, 1000)).isEqualTo(400);
        assertThat(EffectiveRadius.resolve(50, null, RadiusClass.DEFAULT, 200, 1000)).isEqualTo(50);
        assertThat(EffectiveRadius.resolve(50, null, RadiusClass.WIDE, 200, 1000)).isEqualTo(50);
    }

    @Test
    void aFixedCategoryRadiusBeatsTheClassSettings() {
        assertThat(EffectiveRadius.resolve(null, 900, RadiusClass.WIDE, 200, 1000)).isEqualTo(900);
        assertThat(EffectiveRadius.resolve(null, 300, RadiusClass.DEFAULT, 200, 1000)).isEqualTo(300);
    }

    @Test
    void theWideClassFollowsTheWideAreaSetting() {
        assertThat(EffectiveRadius.resolve(null, null, RadiusClass.WIDE, 200, 1000)).isEqualTo(1000);
        assertThat(EffectiveRadius.resolve(null, null, RadiusClass.WIDE, 200, 1500)).isEqualTo(1500);
        assertThat(EffectiveRadius.resolve(null, null, RadiusClass.WIDE, 350, 1500)).isEqualTo(1500);
    }

    @Test
    void theDefaultClassFollowsTheDefaultSetting() {
        assertThat(EffectiveRadius.resolve(null, null, RadiusClass.DEFAULT, 200, 1000)).isEqualTo(200);
        assertThat(EffectiveRadius.resolve(null, null, RadiusClass.DEFAULT, 350, 1000)).isEqualTo(350);
        assertThat(EffectiveRadius.resolve(null, null, RadiusClass.DEFAULT, 350, 1500)).isEqualTo(350);
    }

    @Test
    void noClassCountsAsTheDefaultClass() {
        assertThat(EffectiveRadius.resolve(null, null, null, 250, 1000)).isEqualTo(250);
    }
}
