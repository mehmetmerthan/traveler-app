package com.gezgin.common.geo;

/**
 * Great-circle distance on the WGS 84 mean sphere (ARCHITECTURE section 3.4, D-021): the haversine formula with the
 * Earth radius {@value #EARTH_RADIUS_METERS} m. The single Java implementation for check-in radius checks, landmark
 * zones, speed checks and nearby search; {@link GeoSql} holds the SQL twin and a test keeps both in agreement.
 */
public final class GeoDistance {

    /** Mean Earth radius in meters (IUGG), as fixed by ARCHITECTURE section 3.4. */
    public static final double EARTH_RADIUS_METERS = 6_371_008.8;

    private GeoDistance() {}

    /** Distance in meters between two positions given in degrees. */
    public static double meters(double latitude1, double longitude1, double latitude2, double longitude2) {
        double lat1 = Math.toRadians(latitude1);
        double lat2 = Math.toRadians(latitude2);
        double sinHalfLat = Math.sin((lat2 - lat1) / 2);
        double sinHalfLng = Math.sin(Math.toRadians(longitude2 - longitude1) / 2);
        double a = sinHalfLat * sinHalfLat + Math.cos(lat1) * Math.cos(lat2) * sinHalfLng * sinHalfLng;
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /** Distance rounded up to a whole meter, as the API reports it (never negative). */
    public static int metersRoundedUp(double latitude1, double longitude1, double latitude2, double longitude2) {
        return (int) Math.ceil(meters(latitude1, longitude1, latitude2, longitude2));
    }
}
