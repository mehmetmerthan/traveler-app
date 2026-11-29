package com.gezgin.place;

import java.time.Instant;
import java.util.UUID;

/** GraphQL output types of the places contract (API_CONTRACT section 10, "Places and check-ins"). */
final class PlaceViews {

    private PlaceViews() {}

    /** {@code PlaceCategory}. */
    record CategoryView(PlaceCategoryCode code, String name, String iconKey) {}

    /** {@code PlacePhoto}. */
    record PlacePhotoView(String url, String attribution) {}

    /** {@code Place}; {@code obtainableBadges} is resolved by the gamification module. */
    record PlaceView(
            UUID id,
            String name,
            CategoryView category,
            String address,
            String locality,
            String adminArea,
            String provinceCode,
            String countryCode,
            double latitude,
            double longitude,
            PlacePhotoView photo,
            boolean grantsBadge,
            int viewerVisitCount,
            Instant viewerFirstVisitAt,
            Instant viewerLastVisitAt) {}

    /** {@code NearbyPlace}. */
    record NearbyPlaceView(PlaceView place, int distanceMeters) {}

    /** {@code PlaceSearchResult}. */
    record PlaceSearchResultView(PlaceView place, Integer distanceMeters) {}
}
