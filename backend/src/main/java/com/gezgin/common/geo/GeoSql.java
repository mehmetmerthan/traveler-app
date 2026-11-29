package com.gezgin.common.geo;

/**
 * SQL twin of {@link GeoDistance} for PostgreSQL: the haversine expression and the bounding-box predicate used by
 * the nearby search. {@code GeoSqlAgreementIT} proves the expression returns the Java value.
 */
public final class GeoSql {

    private GeoSql() {}

    /**
     * The distance in meters between the row position (two column expressions) and the two named parameters
     * {@code :lat} and {@code :lng}. The arguments are SQL fragments written by the code, never user input.
     */
    public static String distanceMeters(String latitudeColumn, String longitudeColumn) {
        return "(2 * " + GeoDistance.EARTH_RADIUS_METERS + " * asin(least(1.0, sqrt("
                + "power(sin(radians(" + latitudeColumn + " - :lat) / 2), 2)"
                + " + cos(radians(:lat)) * cos(radians(" + latitudeColumn + "))"
                + " * power(sin(radians(" + longitudeColumn + " - :lng) / 2), 2)))))";
    }

    /**
     * The prefilter predicate over the named parameters {@code :minLat}, {@code :maxLat}, {@code :minLng} and
     * {@code :maxLng}; the longitude part depends on the box shape.
     */
    public static String boxPredicate(String latitudeColumn, String longitudeColumn, BoundingBox box) {
        String latitude = latitudeColumn + " BETWEEN :minLat AND :maxLat";
        if (box.allLongitudes()) {
            return latitude;
        }
        String longitude = box.crossesAntimeridian()
                ? "(" + longitudeColumn + " >= :minLng OR " + longitudeColumn + " <= :maxLng)"
                : longitudeColumn + " BETWEEN :minLng AND :maxLng";
        return latitude + " AND " + longitude;
    }
}
