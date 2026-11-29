package com.gezgin.common.geo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** ARCHITECTURE section 3.4: the one Java distance helper, tested against known distances. */
class GeoDistanceTest {

    @Test
    void samePointIsZero() {
        assertThat(GeoDistance.meters(41.0086, 28.9802, 41.0086, 28.9802)).isZero();
        assertThat(GeoDistance.metersRoundedUp(41.0086, 28.9802, 41.0086, 28.9802)).isZero();
    }

    @Test
    void oneDegreeOfLatitudeIsMeanRadiusTimesPiOver180() {
        // 6 371 008.8 m * pi / 180 = 111 195.08 m
        assertThat(GeoDistance.meters(0, 0, 1, 0)).isCloseTo(111_195.08, within(0.01));
        assertThat(GeoDistance.meters(40, 30, 41, 30)).isCloseTo(111_195.08, within(0.01));
    }

    @Test
    void oneDegreeOfLongitudeAtTheEquatorEqualsOneDegreeOfLatitude() {
        assertThat(GeoDistance.meters(0, 10, 0, 11)).isCloseTo(111_195.08, within(0.01));
    }

    @Test
    void antipodesAreHalfTheCircumference() {
        assertThat(GeoDistance.meters(0, 0, 0, 180))
                .isCloseTo(Math.PI * GeoDistance.EARTH_RADIUS_METERS, within(0.01));
        assertThat(GeoDistance.meters(90, 0, -90, 0))
                .isCloseTo(Math.PI * GeoDistance.EARTH_RADIUS_METERS, within(0.01));
    }

    @Test
    void knownCityDistances() {
        // Istanbul (41.0082, 28.9784) to Ankara (39.9334, 32.8597): about 349.6 km great circle.
        assertThat(GeoDistance.meters(41.0082, 28.9784, 39.9334, 32.8597)).isBetween(349_000.0, 350_500.0);
        // London (51.5074, -0.1278) to Paris (48.8566, 2.3522): about 343.5 km.
        assertThat(GeoDistance.meters(51.5074, -0.1278, 48.8566, 2.3522)).isBetween(343_000.0, 344_500.0);
        // New York (40.7128, -74.0060) to London: about 5 570 km.
        assertThat(GeoDistance.meters(40.7128, -74.0060, 51.5074, -0.1278)).isBetween(5_560_000.0, 5_580_000.0);
    }

    @Test
    void shortDistancesAreExact() {
        // 0.001 degree of latitude is 111.19 m.
        assertThat(GeoDistance.meters(41.0, 29.0, 41.001, 29.0)).isCloseTo(111.195, within(0.01));
        assertThat(GeoDistance.metersRoundedUp(41.0, 29.0, 41.001, 29.0)).isEqualTo(112);
    }

    @Test
    void acrossTheAntimeridianTakesTheShortWay() {
        assertThat(GeoDistance.meters(0, 179.5, 0, -179.5)).isCloseTo(111_195.08, within(0.01));
    }

    @Test
    void isSymmetric() {
        Random random = new Random(7);
        for (int i = 0; i < 200; i++) {
            double lat1 = random.nextDouble() * 180 - 90;
            double lng1 = random.nextDouble() * 360 - 180;
            double lat2 = random.nextDouble() * 180 - 90;
            double lng2 = random.nextDouble() * 360 - 180;
            assertThat(GeoDistance.meters(lat1, lng1, lat2, lng2))
                    .isCloseTo(GeoDistance.meters(lat2, lng2, lat1, lng1), within(1e-6));
        }
    }
}
