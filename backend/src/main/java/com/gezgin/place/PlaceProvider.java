package com.gezgin.place;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Port to the place data source (BR-18.2, ARCHITECTURE section 7): nearby search, text search and details. Two adapters
 * exist: {@link DatabasePlaceProvider} over the stored places (default, needs no key) and {@link GooglePlacesProvider}
 * (selected by configuration, needs a key). Adapters never write to the database; the service stores what a remote
 * provider returns through {@link PlaceStore} (BR-18.3, BR-18.6).
 */
public interface PlaceProvider {

    /** The adapter name, for logs. */
    String name();

    /** True when the adapter reaches an external service: its results must be stored before they are returned. */
    boolean remote();

    /** Places inside the circle, nearest first, at most {@code search.limit()}. */
    List<ProviderPlace> nearby(NearbySearch search);

    /** Places matching the text, best first, at most {@code search.limit()}. */
    List<ProviderPlace> search(TextSearch search);

    /** The current data of one provider place, empty when the provider does not know it any more. */
    Optional<ProviderPlace> details(String externalId);

    /** A nearby search. {@code nameFilter} is the folded name filter (null for none); a remote adapter may ignore it. */
    record NearbySearch(double latitude, double longitude, int radiusMeters, int limit, String nameFilter) {}

    /** A text search with an optional position that biases the ranking. */
    record TextSearch(String text, Double latitude, Double longitude, int limit) {}

    /**
     * A place as a provider describes it.
     *
     * @param provider {@code SEED} or {@code GOOGLE}
     * @param externalId the provider's id of the place
     * @param storedId the internal id when the place is already stored (the database adapter), otherwise null
     * @param category the category after type mapping (BR-18.4)
     * @param provinceCode plate code when the provider knows it, otherwise resolved from {@code adminArea}
     */
    record ProviderPlace(
            String provider,
            String externalId,
            UUID storedId,
            String name,
            PlaceCategoryCode category,
            double latitude,
            double longitude,
            String address,
            String locality,
            String adminArea,
            String provinceCode,
            String countryCode) {}
}
