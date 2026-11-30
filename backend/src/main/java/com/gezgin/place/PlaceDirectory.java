package com.gezgin.place;

import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import java.util.Collection;
import java.util.List;
import java.util.Map;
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
     * @param effectiveRadiusMeters place override, else the category value, else the setting of its radius class (BR-2)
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
    private final PlaceService service;
    private final ExploreService explore;

    PlaceDirectory(PlaceRepository repository, RuntimeSettings settings, PlaceService service, ExploreService explore) {
        this.repository = repository;
        this.settings = settings;
        this.service = service;
        this.explore = explore;
    }

    /**
     * The API views of the places with these ids as {@code viewerId} sees them (with the viewer's visit fields), for
     * modules that embed a place in their own types. Unknown ids are absent from the result.
     */
    public Map<UUID, PlaceViews.PlaceView> views(UUID viewerId, Collection<UUID> placeIds) {
        return placeIds.isEmpty() ? Map.of() : service.viewsOf(viewerId, placeIds);
    }

    /** The names of the places with these ids (a place that does not exist is absent), for modules that label their own rows. */
    public Map<UUID, String> names(Collection<UUID> placeIds) {
        Map<UUID, String> names = new java.util.HashMap<>();
        repository.findAll(placeIds).forEach(row -> names.put(row.id(), row.name()));
        return names;
    }

    /** The place categories with names in the request language (for the condition of a category badge). */
    public List<PlaceViews.CategoryView> categories() {
        return service.allCategories();
    }

    /** The id of the seeded landmark place with this code (provider SEED, external id = landmark code), if it exists. */
    public Optional<UUID> seedPlaceId(String landmarkCode) {
        return repository.findByReference("SEED", landmarkCode).map(PlaceRow::id);
    }

    /** The city with this key (a plate code in Turkey), as the city page shows it, or empty when there is none. */
    public Optional<ExploreViews.CityView> city(String code) {
        return code == null || code.isBlank() ? Optional.empty() : explore.findCity(code.strip());
    }

    /** The place when it exists and is active: the place of a new check-in (callers answer PLACE_NOT_FOUND). */
    public Optional<PlaceInfo> findActive(UUID id) {
        return repository.findActive(id).map(this::info);
    }

    /** The place, or empty when no place has this id (callers answer PLACE_NOT_FOUND). */
    public Optional<PlaceInfo> find(UUID id) {
        return repository.find(id).map(this::info);
    }

    private PlaceInfo info(PlaceRow row) {
        return new PlaceInfo(row.id(), row.name(), row.category(), row.latitude(), row.longitude(), row.countryCode(),
                row.adminArea(), row.provinceCode(), row.locality(), EffectiveRadius.resolve(row.radiusOverrideMeters(),
                        row.categoryRadiusMeters(), row.categoryRadiusClass(),
                        settings.get(Settings.CHECKIN_DEFAULT_RADIUS_METERS),
                        settings.get(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS)));
    }
}
