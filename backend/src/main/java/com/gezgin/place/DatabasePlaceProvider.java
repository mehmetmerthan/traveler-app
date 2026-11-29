package com.gezgin.place;

import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.place.PlaceRepository.NearbyCriteria;
import com.gezgin.place.PlaceRepository.TextCriteria;
import com.gezgin.common.text.TextFolding;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The database-backed adapter (BR-18.2): serves the seeded landmarks and every place stored earlier. It is the default
 * and needs no key. It is not a Spring bean on its own: {@link PlaceProviderConfig} picks the adapter.
 */
class DatabasePlaceProvider implements PlaceProvider {

    private final PlaceRepository repository;
    private final RuntimeSettings settings;
    private final Clock clock;

    DatabasePlaceProvider(PlaceRepository repository, RuntimeSettings settings, Clock clock) {
        this.repository = repository;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "DATABASE";
    }

    @Override
    public boolean remote() {
        return false;
    }

    @Override
    public List<ProviderPlace> nearby(NearbySearch search) {
        return repository.nearby(new NearbyCriteria(search.latitude(), search.longitude(), search.radiusMeters(),
                search.limit(), search.nameFilter(), freshAfter())).stream().map(DatabasePlaceProvider::toProvider).toList();
    }

    @Override
    public List<ProviderPlace> search(TextSearch search) {
        return repository.search(new TextCriteria(TextFolding.fold(search.text()), search.latitude(),
                search.longitude(), search.limit(), freshAfter())).stream().map(DatabasePlaceProvider::toProvider).toList();
    }

    @Override
    public Optional<ProviderPlace> details(String externalId) {
        return repository.findByReference("SEED", externalId).map(DatabasePlaceProvider::toProvider);
    }

    /** The oldest {@code last_synced_at} a stored provider place may have to be served (BR-18.3). */
    private Instant freshAfter() {
        return clock.instant().minus(Duration.ofDays(settings.get(Settings.PLACES_CACHE_REFRESH_DAYS)));
    }

    private static ProviderPlace toProvider(PlaceRow row) {
        return new ProviderPlace(row.provider(), row.externalId(), row.id(), row.name(), row.category(),
                row.latitude(), row.longitude(), row.address(), row.locality(), row.adminArea(), row.provinceCode(),
                row.countryCode());
    }
}
