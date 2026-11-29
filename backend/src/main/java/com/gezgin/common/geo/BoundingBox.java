package com.gezgin.common.geo;

/**
 * A latitude/longitude rectangle that contains the whole circle of a given radius around a position: the cheap
 * prefilter in front of the exact haversine test (ARCHITECTURE section 3.4). It may contain points slightly
 * outside the circle, never the other way round.
 *
 * @param minLatitude southern edge in degrees
 * @param maxLatitude northern edge in degrees
 * @param minLongitude western edge in degrees, in [-180, 180]
 * @param maxLongitude eastern edge in degrees, in [-180, 180]
 * @param crossesAntimeridian true when the box wraps over longitude 180: a point matches when its longitude is
 *     {@code >= minLongitude} OR {@code <= maxLongitude}
 * @param allLongitudes true when the box spans every longitude (a pole is inside the circle)
 */
public record BoundingBox(
        double minLatitude,
        double maxLatitude,
        double minLongitude,
        double maxLongitude,
        boolean crossesAntimeridian,
        boolean allLongitudes) {

    /** The box around the position with the given radius in meters (must be positive). */
    public static BoundingBox around(double latitude, double longitude, double radiusMeters) {
        double angular = radiusMeters / GeoDistance.EARTH_RADIUS_METERS;
        double latDelta = Math.toDegrees(angular);
        double minLat = Math.max(-90.0, latitude - latDelta);
        double maxLat = Math.min(90.0, latitude + latDelta);
        if (latitude + latDelta >= 90.0 || latitude - latDelta <= -90.0) {
            return new BoundingBox(minLat, maxLat, -180.0, 180.0, false, true);
        }
        // The widest longitude span of the circle: asin(sin(d / R) / cos(lat)).
        double ratio = Math.sin(angular) / Math.cos(Math.toRadians(latitude));
        if (ratio >= 1.0) {
            return new BoundingBox(minLat, maxLat, -180.0, 180.0, false, true);
        }
        double lngDelta = Math.toDegrees(Math.asin(ratio));
        double minLng = longitude - lngDelta;
        double maxLng = longitude + lngDelta;
        if (minLng < -180.0) {
            return new BoundingBox(minLat, maxLat, minLng + 360.0, maxLng, true, false);
        }
        if (maxLng > 180.0) {
            return new BoundingBox(minLat, maxLat, minLng, maxLng - 360.0, true, false);
        }
        return new BoundingBox(minLat, maxLat, minLng, maxLng, false, false);
    }

    /** True when the position lies inside the box (the SQL predicate of {@link GeoSql} means the same). */
    public boolean contains(double latitude, double longitude) {
        if (latitude < minLatitude || latitude > maxLatitude) {
            return false;
        }
        if (allLongitudes) {
            return true;
        }
        return crossesAntimeridian
                ? longitude >= minLongitude || longitude <= maxLongitude
                : longitude >= minLongitude && longitude <= maxLongitude;
    }
}
