package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The effective check-in radius (BR-2) as the check-in pipeline of P3-03 will read it, from stored data and settings. */
class PlaceDirectoryIT extends PlaceTestBase {

    @Autowired
    private PlaceDirectory directory;

    @Test
    void aLandmarkUsesItsOwnZoneRadius() {
        PlaceDirectory.PlaceInfo topkapi = directory.find(seededPlaceId("LM_TOPKAPI")).orElseThrow();

        assertThat(topkapi.effectiveRadiusMeters()).isEqualTo(400);
        assertThat(topkapi.provinceCode()).isEqualTo("34");
        assertThat(topkapi.category()).isEqualTo(PlaceCategoryCode.HISTORIC_SITE);
        assertThat(topkapi.latitude()).isEqualTo(41.0130);
    }

    @Test
    void aPlaceWithoutOverrideUsesItsCategoryRadius() {
        UUID park = insertPlace("GOOGLE", "p1", "Some Park", null, 40.0, 30.0, "PARK", clock.instant());
        UUID cafe = insertPlace("GOOGLE", "p2", "Some Cafe", null, 40.0, 30.0, "CAFE", clock.instant());

        assertThat(directory.find(park).orElseThrow().effectiveRadiusMeters())
                .isEqualTo(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS.defaultValue());
        assertThat(directory.find(cafe).orElseThrow().effectiveRadiusMeters())
                .isEqualTo(Settings.CHECKIN_DEFAULT_RADIUS_METERS.defaultValue());
    }

    @Test
    void aPlaceOverrideBeatsTheCategoryAndTheCategoryClassFollowsTheSettings_BR2() {
        UUID park = insertPlace("GOOGLE", "p3", "Tiny Park", null, 40.0, 30.0, "PARK", clock.instant());
        jdbc.update("UPDATE place SET checkin_radius_m = 75 WHERE id = ?", park);
        UUID bigPark = insertPlace("GOOGLE", "p5", "Big Park", null, 40.0, 30.0, "PARK", clock.instant());
        UUID other = insertPlace("GOOGLE", "p4", "Odd Place", null, 40.0, 30.0, "OTHER", clock.instant());
        settings.set(Settings.CHECKIN_DEFAULT_RADIUS_METERS, 321, null);
        settings.set(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS, 1234, null);

        assertThat(directory.find(park).orElseThrow().effectiveRadiusMeters()).isEqualTo(75);
        assertThat(directory.find(bigPark).orElseThrow().effectiveRadiusMeters()).isEqualTo(1234);
        assertThat(directory.find(other).orElseThrow().effectiveRadiusMeters()).isEqualTo(321);
    }

    @Test
    void aFixedCategoryRadiusBeatsTheClassSetting_BR2() {
        UUID other = insertPlace("GOOGLE", "p6", "Fixed Place", null, 40.0, 30.0, "OTHER", clock.instant());
        jdbc.update("UPDATE place_category SET checkin_radius_m = 90 WHERE code = 'OTHER'");
        try {
            settings.set(Settings.CHECKIN_DEFAULT_RADIUS_METERS, 321, null);

            assertThat(directory.find(other).orElseThrow().effectiveRadiusMeters()).isEqualTo(90);
        } finally {
            jdbc.update("UPDATE place_category SET checkin_radius_m = NULL WHERE code = 'OTHER'");
        }
    }

    @Test
    void anUnknownPlaceIsEmpty() {
        assertThat(directory.find(UUID.randomUUID())).isEmpty();
    }
}
