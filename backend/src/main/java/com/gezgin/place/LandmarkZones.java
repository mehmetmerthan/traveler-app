package com.gezgin.place;

import com.gezgin.common.geo.GeoDistance;
import java.util.List;

/**
 * The landmark zone rule behind {@code Place.grantsBadge} (D-017, PLC-2): a place grants a badge when it lies inside the
 * zone of at least one landmark, that is within the zone radius of the zone centre. The zones are the {@code LANDMARK_ZONE} rules of the
 * active badges (D-080, P6-01), the same rows the badge engine reads, so a landmark is inside its own zone and an administrator's
 * zone edit changes both at once.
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
