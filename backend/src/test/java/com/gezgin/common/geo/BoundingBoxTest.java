package com.gezgin.common.geo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The prefilter must never lose a point of the circle (ARCHITECTURE section 3.4). */
class BoundingBoxTest {

    @Test
    void containsEveryPointOfTheCircle() {
        Random random = new Random(11);
        double[][] centers = {{41.0086, 28.9802}, {0, 0}, {-33.9, 151.2}, {69.6, 18.9}, {1.3, 103.8}, {64.1, -21.9}};
        for (double[] center : centers) {
            for (double radius : new double[] {50, 1000, 25_000, 400_000}) {
                BoundingBox box = BoundingBox.around(center[0], center[1], radius);
                for (int i = 0; i < 500; i++) {
                    double bearing = random.nextDouble() * 2 * Math.PI;
                    double distance = radius * Math.sqrt(random.nextDouble());
                    double[] point = destination(center[0], center[1], bearing, distance);
                    assertThat(box.contains(point[0], point[1]))
                            .as("center %s radius %s point %s", center[0] + "," + center[1], radius,
                                    point[0] + "," + point[1])
                            .isTrue();
                }
            }
        }
    }

    @Test
    void wrapsAroundTheAntimeridian() {
        BoundingBox box = BoundingBox.around(0, 179.99, 5_000);

        assertThat(box.crossesAntimeridian()).isTrue();
        assertThat(box.contains(0, -179.99)).isTrue();
        assertThat(box.contains(0, 179.97)).isTrue();
        assertThat(box.contains(0, 0)).isFalse();
    }

    @Test
    void coversEveryLongitudeWhenThePoleIsInside() {
        BoundingBox box = BoundingBox.around(89.99, 10, 5_000);

        assertThat(box.allLongitudes()).isTrue();
        assertThat(box.contains(89.99, -170)).isTrue();
    }

    @Test
    void isSmallForASmallRadius() {
        BoundingBox box = BoundingBox.around(41.0086, 28.9802, 1_000);

        assertThat(box.maxLatitude() - box.minLatitude()).isBetween(0.017, 0.019);
        assertThat(box.contains(41.0086, 28.9802)).isTrue();
        assertThat(box.contains(41.1, 28.9802)).isFalse();
    }

    private static double[] destination(double latDeg, double lngDeg, double bearing, double meters) {
        double angular = meters / GeoDistance.EARTH_RADIUS_METERS;
        double lat1 = Math.toRadians(latDeg);
        double lng1 = Math.toRadians(lngDeg);
        double lat2 = Math.asin(
                Math.sin(lat1) * Math.cos(angular) + Math.cos(lat1) * Math.sin(angular) * Math.cos(bearing));
        double lng2 = lng1 + Math.atan2(Math.sin(bearing) * Math.sin(angular) * Math.cos(lat1),
                Math.cos(angular) - Math.sin(lat1) * Math.sin(lat2));
        double lng = ((Math.toDegrees(lng2) + 540) % 360) - 180;
        return new double[] {Math.toDegrees(lat2), lng};
    }
}
