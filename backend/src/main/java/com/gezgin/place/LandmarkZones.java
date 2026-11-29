package com.gezgin.place;

import com.gezgin.common.geo.GeoDistance;
import java.util.List;

/**
 * The landmark zone rule behind {@code Place.grantsBadge} (D-017, PLC-2): a place grants a badge when it lies inside the
 * zone of at least one seeded landmark, that is within the landmark's zone radius (its check-in radius override) of the
 * landmark position. A landmark is inside its own zone. P5-03 builds the badge catalog on the same zones.
 */
final class LandmarkZones {

    private LandmarkZones() {}

    /** One landmark zone. */
    record Zone(double latitude, double longitude, int radiusMeters) {}

    static boolean contains(List<Zone> zones, double latitude, double longitude) {
        for (Zone zone : zones) {
            if (GeoDistance.meters(zone.latitude(), zone.longitude(), latitude, longitude) <= zone.radiusMeters()) {
                return true;
            }
        }
        return false;
    }
}
