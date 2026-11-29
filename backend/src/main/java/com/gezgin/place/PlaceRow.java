package com.gezgin.place;

import java.time.Instant;
import java.util.UUID;

/**
 * A stored place joined with its category.
 *
 * @param categoryRadiusMeters the radius of the category (null when it has none)
 * @param radiusOverrideMeters the radius of the place itself (null when it has none)
 * @param distanceMeters the exact distance from the search position when the query had one, otherwise null
 */
record PlaceRow(
        UUID id,
        String provider,
        String externalId,
        String name,
        PlaceCategoryCode category,
        String categoryNameTr,
        String categoryNameEn,
        Integer categoryRadiusMeters,
        double latitude,
        double longitude,
        String address,
        String locality,
        String adminArea,
        String provinceCode,
        String countryCode,
        String photoUrl,
        String photoAttribution,
        Integer radiusOverrideMeters,
        Instant lastSyncedAt,
        Double distanceMeters) {}
