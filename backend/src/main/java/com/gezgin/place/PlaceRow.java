package com.gezgin.place;

import java.time.Instant;
import java.util.UUID;

/**
 * A stored place joined with its category.
 *
 * @param categoryIconKey the icon key of the category (data, editable by an administrator)
 * @param categoryRadiusMeters the fixed radius of the category (null when it has none, as for every seeded category)
 * @param categoryRadiusClass the radius class of the category (BR-2)
 * @param radiusOverrideMeters the radius of the place itself (null when it has none)
 * @param active false when an administrator hid the place (P6-01)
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
        String categoryIconKey,
        Integer categoryRadiusMeters,
        RadiusClass categoryRadiusClass,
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
        boolean active,
        Double distanceMeters) {}
