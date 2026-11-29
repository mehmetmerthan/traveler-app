package com.gezgin.place;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.error.PlaceNotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.i18n.Language;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.common.text.TextFolding;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.place.LandmarkZones.Zone;
import com.gezgin.place.PlaceInputs.PositionInput;
import com.gezgin.place.PlaceProvider.NearbySearch;
import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.place.PlaceProvider.TextSearch;
import com.gezgin.place.PlaceRepository.CategoryRow;
import com.gezgin.place.PlaceRepository.NearbyCriteria;
import com.gezgin.place.PlaceRepository.TextCriteria;
import com.gezgin.place.PlaceRepository.VisitRow;
import com.gezgin.place.PlaceViews.CategoryView;
import com.gezgin.place.PlaceViews.NearbyPlaceView;
import com.gezgin.place.PlaceViews.PlacePhotoView;
import com.gezgin.place.PlaceViews.PlaceSearchResultView;
import com.gezgin.place.PlaceViews.PlaceView;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Place queries (PRD sections 7.1 to 7.3 and 11, BR-18, BR-19.2): categories, nearby search, text search and place
 * detail. With a remote provider the provider is asked first and what it returns is stored (BR-18.3, BR-18.6); the
 * answer is then always read from the stored places, so every returned place has an id (D-056) and a provider outage
 * only shrinks the result to what is stored. Nothing here is user content, so the visibility policy is not involved
 * (BR-13.5); the viewer only contributes the visit fields.
 */
@Service
class PlaceService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    static final int MIN_TEXT_LENGTH = 2;
    static final int MAX_SEARCH_TEXT_LENGTH = 100;

    private static final Logger LOG = LoggerFactory.getLogger(PlaceService.class);
    private static final Duration LIMIT_WINDOW = Duration.ofMinutes(1);

    private final PlaceRepository repository;
    private final PlaceProvider provider;
    private final PlaceStore store;
    private final RuntimeSettings settings;
    private final RateLimiter limiter;
    private final PlaceProperties properties;
    private final GezginProperties gezgin;
    private final Clock clock;

    PlaceService(PlaceRepository repository, PlaceProvider provider, PlaceStore store, RuntimeSettings settings,
            RateLimiter limiter, PlaceProperties properties, GezginProperties gezgin, Clock clock) {
        this.repository = repository;
        this.provider = provider;
        this.store = store;
        this.settings = settings;
        this.limiter = limiter;
        this.properties = properties;
        this.gezgin = gezgin;
        this.clock = clock;
    }

    // ---- categories ------------------------------------------------------------------------------

    /** The categories of the pickers: the active ones (an administrator can switch one off, P6-01). */
    List<CategoryView> categories() {
        Language language = language();
        return repository.categories(true).stream().map(row -> category(row, language)).toList();
    }

    /** Every category, active or not: what names a category in the condition of a badge. */
    List<CategoryView> allCategories() {
        Language language = language();
        return repository.categories(false).stream().map(row -> category(row, language)).toList();
    }

    private static CategoryView category(CategoryRow row, Language language) {
        return new CategoryView(row.code(), language == Language.EN ? row.nameEn() : row.nameTr(), row.iconKey());
    }

    private Language language() {
        return ClientRequest.preferredLanguage().orElse(gezgin.defaultLanguage());
    }

    // ---- nearby ------------------------------------------------------------------------------------

    List<NearbyPlaceView> nearby(UUID viewer, PositionInput position, String query, Integer limit) {
        validate(position, "position");
        String filter = null;
        if (query != null) {
            String trimmed = query.strip();
            filter = TextFolding.fold(trimmed);
            if (trimmed.codePointCount(0, trimmed.length()) < MIN_TEXT_LENGTH || filter.isEmpty()) {
                throw new ValidationFailedException("query", "Size");
            }
        }
        int count = limit(limit);
        count(viewer);

        int radius = settings.get(Settings.PLACES_NEARBY_RADIUS_METERS);
        if (provider.remote()) {
            ingest(() -> provider.nearby(new NearbySearch(position.latitude(), position.longitude(), radius,
                    GooglePlacesProvider.MAX_RESULTS, null)));
        }
        List<PlaceRow> rows = repository.nearby(new NearbyCriteria(position.latitude(), position.longitude(), radius,
                count, filter, freshAfter()));

        record Measured(PlaceRow row, int meters) {}
        List<Measured> measured = new ArrayList<>(rows.size());
        for (PlaceRow row : rows) {
            measured.add(new Measured(row, GeoDistance.metersRoundedUp(
                    position.latitude(), position.longitude(), row.latitude(), row.longitude())));
        }
        // Ties by name, then id, on the distance the client sees (rounded up).
        measured.sort(Comparator.<Measured>comparingInt(Measured::meters)
                .thenComparing(m -> m.row().name(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(m -> m.row().id()));
        Map<UUID, PlaceView> views = views(viewer, measured.stream().map(Measured::row).toList());
        return measured.stream().map(m -> new NearbyPlaceView(views.get(m.row().id()), m.meters())).toList();
    }

    /** Asks the remote provider (when one is configured) for the places around the position and stores them (BR-18.3). */
    void ingestNearby(PositionInput position, int radius) {
        if (provider.remote()) {
            ingest(() -> provider.nearby(new NearbySearch(position.latitude(), position.longitude(), radius,
                    GooglePlacesProvider.MAX_RESULTS, null)));
        }
    }

    // ---- text search -------------------------------------------------------------------------------

    List<PlaceSearchResultView> search(UUID viewer, String text, PositionInput near, Integer limit) {
        String trimmed = text == null ? "" : text.strip();
        int length = trimmed.codePointCount(0, trimmed.length());
        String folded = TextFolding.fold(trimmed);
        if (length < MIN_TEXT_LENGTH || length > MAX_SEARCH_TEXT_LENGTH || folded.isEmpty()) {
            throw new ValidationFailedException("text", "Size");
        }
        if (near != null) {
            validate(near, "near");
        }
        int count = limit(limit);
        count(viewer);

        Double latitude = near == null ? null : near.latitude();
        Double longitude = near == null ? null : near.longitude();
        Map<UUID, PlaceRow> ordered = new LinkedHashMap<>();
        if (provider.remote()) {
            for (PlaceRow row : ingest(() -> provider.search(new TextSearch(trimmed, latitude, longitude, count)))) {
                ordered.putIfAbsent(row.id(), row);
            }
        }
        for (PlaceRow row : repository.search(new TextCriteria(folded, latitude, longitude, count, freshAfter()))) {
            ordered.putIfAbsent(row.id(), row);
        }
        List<PlaceRow> rows = ordered.values().stream().limit(count).toList();
        Map<UUID, PlaceView> views = views(viewer, rows);
        List<PlaceSearchResultView> results = new ArrayList<>(rows.size());
        for (PlaceRow row : rows) {
            Integer meters = near == null ? null : GeoDistance.metersRoundedUp(
                    near.latitude(), near.longitude(), row.latitude(), row.longitude());
            results.add(new PlaceSearchResultView(views.get(row.id()), meters));
        }
        return results;
    }

    // ---- detail ------------------------------------------------------------------------------------

    PlaceView detail(UUID viewer, String id) {
        UUID placeId;
        try {
            placeId = UUID.fromString(id == null ? "" : id.strip());
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("id", "Format");
        }
        PlaceRow row = repository.find(placeId).orElseThrow(PlaceNotFoundException::new);
        row = refreshedIfStale(row);
        return views(viewer, List.of(row)).get(row.id());
    }

    /** BR-18.3: provider data older than {@code places.cacheRefreshDays} is refreshed when it is used. */
    private PlaceRow refreshedIfStale(PlaceRow row) {
        if (!provider.remote() || !provider.name().equals(row.provider()) || row.externalId() == null
                || row.lastSyncedAt() == null || !row.lastSyncedAt().isBefore(freshAfter())) {
            return row;
        }
        try {
            Optional<ProviderPlace> fresh = provider.details(row.externalId());
            if (fresh.isPresent()) {
                return store.store(fresh.get()).orElse(row);
            }
        } catch (PlaceProviderException e) {
            LOG.warn("Place refresh failed ({}): {}", e.kind(), e.getMessage());
        }
        return row;
    }

    // ---- helpers -----------------------------------------------------------------------------------

    Instant freshAfter() {
        return clock.instant().minus(Duration.ofDays(settings.get(Settings.PLACES_CACHE_REFRESH_DAYS)));
    }

    private void count(UUID viewer) {
        limiter.hit("places-search:" + viewer, properties.limits().searchesPerUserPerMinute(), LIMIT_WINDOW);
    }

    /** Asks the remote provider and stores its places; a failure is logged and the stored places answer alone. */
    private List<PlaceRow> ingest(java.util.function.Supplier<List<ProviderPlace>> call) {
        try {
            // An inactive (hidden) place is never returned, however it came back from the store (P6-01).
            return store.store(call.get()).stream().filter(PlaceRow::active).toList();
        } catch (PlaceProviderException e) {
            LOG.warn("Place provider call failed ({}): {}", e.kind(), e.getMessage());
            return List.of();
        }
    }

    static int limit(Integer limit) {
        int value = limit == null ? DEFAULT_LIMIT : limit;
        if (value < 1 || value > MAX_LIMIT) {
            throw new ValidationFailedException("limit", "Range");
        }
        return value;
    }

    static void validate(PositionInput position, String field) {
        if (position == null) {
            throw new ValidationFailedException(field, "NotNull");
        }
        double lat = position.latitude();
        double lng = position.longitude();
        if (Double.isNaN(lat) || lat < -90 || lat > 90) {
            throw new ValidationFailedException(field + ".latitude", "Range");
        }
        if (Double.isNaN(lng) || lng < -180 || lng > 180) {
            throw new ValidationFailedException(field + ".longitude", "Range");
        }
    }

    /** The API views of the stored places with these ids for {@code viewer}; unknown ids are absent. */
    Map<UUID, PlaceView> viewsOf(UUID viewer, java.util.Collection<UUID> ids) {
        return views(viewer, repository.findAll(ids));
    }

    /** The API views of the rows, with the viewer's visits and the landmark rule filled in with two queries. */
    Map<UUID, PlaceView> views(UUID viewer, List<PlaceRow> rows) {
        Map<UUID, PlaceView> result = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            return result;
        }
        Language language = language();
        List<Zone> zones = repository.landmarkZones();
        Map<UUID, VisitRow> visits = repository.visits(viewer, rows.stream().map(PlaceRow::id).toList());
        for (PlaceRow row : rows) {
            VisitRow visit = visits.get(row.id());
            result.put(row.id(), new PlaceView(
                    row.id(), row.name(),
                    new CategoryView(row.category(),
                            language == Language.EN ? row.categoryNameEn() : row.categoryNameTr(),
                            row.categoryIconKey()),
                    row.address(), row.locality(), row.adminArea(), row.provinceCode(), row.countryCode(),
                    row.latitude(), row.longitude(),
                    row.photoUrl() == null ? null : new PlacePhotoView(row.photoUrl(), row.photoAttribution()),
                    LandmarkZones.contains(zones, row.latitude(), row.longitude()),
                    visit == null ? 0 : visit.visitCount(),
                    visit == null ? null : visit.firstVisitAt(),
                    visit == null ? null : visit.lastVisitAt()));
        }
        return result;
    }
}
