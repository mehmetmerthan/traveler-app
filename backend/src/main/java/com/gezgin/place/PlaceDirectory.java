package com.gezgin.place;

import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The public interface of the place module for other modules (the check-in pipeline of P3-03, badges of P5-03): a
 * place by id with its position, region fields and the effective check-in radius of BR-2.
 */
@Component
public class PlaceDirectory {

    /**
     * What other modules may know about a place.
     *
     * @param effectiveRadiusMeters place override, else category value, else {@code checkin.defaultRadiusMeters}
     * @param provinceCode plate code in Turkey, otherwise null (BR-18.5)
     */
    public record PlaceInfo(
            UUID id,
            String name,
            PlaceCategoryCode category,
            double latitude,
            double longitude,
            String countryCode,
            String adminArea,
            String provinceCode,
            String locality,
            int effectiveRadiusMeters) {}

    private final PlaceRepository repository;
    private final RuntimeSettings settings;

    PlaceDirectory(PlaceRepository repository, RuntimeSettings settings) {
        this.repository = repository;
        this.settings = settings;
    }

    /** The place, or empty when no place has this id (callers answer PLACE_NOT_FOUND). */
    public Optional<PlaceInfo> find(UUID id) {
        return repository.find(id).map(row -> new PlaceInfo(row.id(), row.name(), row.category(), row.latitude(),
                row.longitude(), row.countryCode(), row.adminArea(), row.provinceCode(), row.locality(),
                EffectiveRadius.resolve(row.radiusOverrideMeters(), row.categoryRadiusMeters(),
                        settings.get(Settings.CHECKIN_DEFAULT_RADIUS_METERS))));
    }
}
