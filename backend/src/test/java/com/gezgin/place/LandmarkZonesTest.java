package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.place.LandmarkZones.Zone;
import java.util.List;
import org.junit.jupiter.api.Test;

/** D-017: a place grants a badge when it lies inside a landmark zone. */
class LandmarkZonesTest {

    private static final List<Zone> ZONES = List.of(new Zone(41.0256, 28.9741, 200), new Zone(41.0086, 28.9802, 250));

    @Test
    void theLandmarkIsInsideItsOwnZone() {
        assertThat(LandmarkZones.contains(ZONES, 41.0256, 28.9741)).isTrue();
    }

    @Test
    void aPlaceInsideTheRadiusIsInside() {
        // about 111 m north of the first landmark
        assertThat(LandmarkZones.contains(ZONES, 41.0266, 28.9741)).isTrue();
    }

    @Test
    void aPlaceOutsideEveryZoneIsOutside() {
        // about 330 m north of the first landmark
        assertThat(LandmarkZones.contains(ZONES, 41.0286, 28.9741)).isFalse();
        assertThat(LandmarkZones.contains(List.of(), 41.0256, 28.9741)).isFalse();
    }
}
