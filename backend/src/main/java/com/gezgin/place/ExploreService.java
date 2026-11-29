package com.gezgin.place;

import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.geo.BoundingBox;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.RankCursor;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.common.text.TextFolding;
import com.gezgin.place.ExploreRepository.CityHit;
import com.gezgin.place.ExploreRepository.CityRow;
import com.gezgin.place.ExploreRepository.ExploreRow;
import com.gezgin.place.ExploreRepository.Query;
import com.gezgin.place.ExploreViews.CityConnectionView;
import com.gezgin.place.ExploreViews.CityEdgeView;
import com.gezgin.place.ExploreViews.CityPlaceGroup;
import com.gezgin.place.ExploreViews.CityPlaceGroupInfoView;
import com.gezgin.place.ExploreViews.CityView;
import com.gezgin.place.ExploreViews.ExplorePlaceConnectionView;
import com.gezgin.place.ExploreViews.ExplorePlaceEdgeView;
import com.gezgin.place.ExploreViews.ExplorePlaceView;
import com.gezgin.place.ExploreViews.ExploreSectionKind;
import com.gezgin.place.ExploreViews.ExploreSectionView;
import com.gezgin.place.ExploreViews.PlaceConnectionView;
import com.gezgin.place.ExploreViews.PlaceEdgeView;
import com.gezgin.place.PlaceInputs.PositionInput;
import com.gezgin.place.PlaceViews.PlaceView;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explore, city search and the city page (PRD section 10, BR-19.3 to BR-19.6). Nothing here is user content: a place, a city and
 * the number of recent check-ins at a place carry no identity (BR-13.5), so the visibility policy is not involved; the viewer
 * only contributes the visit fields of the places. The preview of {@code exploreSections} and the full list of {@code
 * exploreSection} are the same query, so a preview is always the first rows of "see all".
 */
@Service
class ExploreService {

    /** The preview of a section never shows more than this many places, whatever the setting says (API_CONTRACT section 11). */
    static final int MAX_PREVIEW = 10;

    private static final Duration LIMIT_WINDOW = Duration.ofMinutes(1);

    private final ExploreRepository repository;
    private final PlaceService places;
    private final RuntimeSettings settings;
    private final RateLimiter limiter;
    private final PlaceProperties properties;
    private final Clock clock;

    ExploreService(ExploreRepository repository, PlaceService places, RuntimeSettings settings, RateLimiter limiter,
            PlaceProperties properties, Clock clock) {
        this.repository = repository;
        this.places = places;
        this.settings = settings;
        this.limiter = limiter;
        this.properties = properties;
        this.clock = clock;
    }

    // ---- explore ------------------------------------------------------------------------------

    /** The sections in the order NEARBY (with a position), POPULAR, BADGE_PLACES, each with a preview. */
    @Transactional
    List<ExploreSectionView> sections(UUID viewer, PositionInput position) {
        if (position != null) {
            PlaceService.validate(position, "position");
        }
        int preview = Math.max(1, Math.min(MAX_PREVIEW, settings.get(Settings.EXPLORE_PREVIEW_SIZE)));
        List<ExploreSectionView> sections = new ArrayList<>();
        List<ExploreSectionKind> kinds = position == null
                ? List.of(ExploreSectionKind.POPULAR, ExploreSectionKind.BADGE_PLACES)
                : List.of(ExploreSectionKind.NEARBY, ExploreSectionKind.POPULAR, ExploreSectionKind.BADGE_PLACES);
        for (ExploreSectionKind kind : kinds) {
            List<ExploreRow> rows = rows(kind, position, null, preview + 1);
            boolean more = rows.size() > preview;
            sections.add(new ExploreSectionView(kind,
                    views(viewer, position, more ? rows.subList(0, preview) : rows), more));
        }
        return sections;
    }

    /** One page of the full list of a section ("see all"). */
    @Transactional
    ExplorePlaceConnectionView section(UUID viewer, ExploreSectionKind kind, PositionInput position, Integer first,
            String after) {
        if (kind == ExploreSectionKind.NEARBY && position == null) {
            throw new ValidationFailedException("position", "Required");
        }
        if (position != null) {
            PlaceService.validate(position, "position");
        }
        int size = pageSize(first);
        RankCursor cursor = RankCursor.decode(after);
        if (cursor != null) {
            cursor.tieAsId();
        }
        if (kind == ExploreSectionKind.NEARBY) {
            // The same budget as nearbyPlaces and searchPlaces: it asks the same provider.
            limiter.hit("places-search:" + viewer, properties.limits().searchesPerUserPerMinute(), LIMIT_WINDOW);
        } else {
            limiter.hit("explore-list:" + viewer, properties.limits().searchesPerUserPerMinute(), LIMIT_WINDOW);
        }
        List<ExploreRow> rows = rows(kind, position, cursor, size + 1);
        boolean more = rows.size() > size;
        List<ExploreRow> page = more ? rows.subList(0, size) : rows;
        List<ExplorePlaceView> views = views(viewer, position, page);
        List<ExplorePlaceEdgeView> edges = new ArrayList<>(views.size());
        for (int i = 0; i < views.size(); i++) {
            edges.add(new ExplorePlaceEdgeView(cursorOf(page.get(i)), views.get(i)));
        }
        return new ExplorePlaceConnectionView(edges, pageInfo(edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor(), more));
    }

    private List<ExploreRow> rows(ExploreSectionKind kind, PositionInput position, RankCursor after, int limit) {
        boolean located = position != null;
        Double lat = located ? position.latitude() : null;
        Double lng = located ? position.longitude() : null;
        int radius = settings.get(Settings.PLACES_NEARBY_RADIUS_METERS);
        Query query;
        UnaryOperator<StatementSpec> binder;
        switch (kind) {
            case NEARBY -> {
                places.ingestNearby(position, radius);
                BoundingBox box = BoundingBox.around(lat, lng, radius);
                query = ExploreRepository.nearby(box);
                binder = spec -> PlaceRepository.bindBox(spec, lat, lng, box).param("radius", radius);
            }
            case POPULAR -> {
                query = ExploreRepository.popular(located);
                binder = spec -> spec;
            }
            default -> {
                query = ExploreRepository.badgePlaces(located);
                binder = spec -> spec;
            }
        }
        return repository.list(query, places.freshAfter(), clock.instant(), lat, lng, binder, after, limit);
    }

    private List<ExplorePlaceView> views(UUID viewer, PositionInput position, List<ExploreRow> rows) {
        Map<UUID, PlaceView> placeViews = places.views(viewer, rows.stream().map(ExploreRow::place).toList());
        List<ExplorePlaceView> result = new ArrayList<>(rows.size());
        for (ExploreRow row : rows) {
            Integer meters = null;
            if (position != null && row.place().distanceMeters() != null) {
                meters = (int) Math.ceil(row.place().distanceMeters());
            }
            result.add(new ExplorePlaceView(placeViews.get(row.place().id()), meters, row.recentCount()));
        }
        return result;
    }

    // ---- cities -------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    CityConnectionView searchCities(UUID viewer, String text, Integer first, String after) {
        String trimmed = text == null ? "" : text.strip();
        int length = trimmed.codePointCount(0, trimmed.length());
        String folded = TextFolding.fold(trimmed);
        if (length < PlaceService.MIN_TEXT_LENGTH || length > PlaceService.MAX_SEARCH_TEXT_LENGTH || folded.isEmpty()) {
            throw new ValidationFailedException("text", "Size");
        }
        int size = pageSize(first);
        RankCursor cursor = RankCursor.decode(after);
        limiter.hit("cities-search:" + viewer, properties.limits().searchesPerUserPerMinute(), LIMIT_WINDOW);

        List<CityHit> rows = repository.searchCities(TextFolding.escapeLike(folded), places.freshAfter(), cursor, size + 1);
        boolean more = rows.size() > size;
        List<CityHit> page = more ? rows.subList(0, size) : rows;
        List<CityEdgeView> edges = new ArrayList<>(page.size());
        for (CityHit hit : page) {
            edges.add(new CityEdgeView(new RankCursor(hit.rank(), hit.key(), hit.city().code()).encode(), view(hit.city())));
        }
        return new CityConnectionView(edges, pageInfo(edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor(), more));
    }

    /** The city with this key (BR-19.5); an unknown key is NOT_FOUND. */
    @Transactional(readOnly = true)
    CityView city(String code) {
        String key = code == null ? "" : code.strip();
        if (key.isEmpty()) {
            throw new ValidationFailedException("code", "NotBlank");
        }
        return findCity(key).orElseThrow(() -> new NotFoundException("No such city"));
    }

    /** The city with this key, or empty; never an exception, so a caller inside its own transaction is not marked rollback-only. */
    @Transactional(readOnly = true)
    Optional<CityView> findCity(String key) {
        return repository.findCity(key, places.freshAfter()).map(ExploreService::view);
    }

    @Transactional(readOnly = true)
    List<CityPlaceGroupInfoView> groups(CityView city) {
        Map<CityPlaceGroup, Integer> counts = repository.groupCounts(row(city), places.freshAfter());
        List<CityPlaceGroupInfoView> groups = new ArrayList<>();
        for (CityPlaceGroup group : CityPlaceGroup.values()) {
            groups.add(new CityPlaceGroupInfoView(group, counts.getOrDefault(group, 0)));
        }
        return groups;
    }

    @Transactional(readOnly = true)
    PlaceConnectionView cityPlaces(UUID viewer, CityView city, CityPlaceGroup group, Integer first, String after) {
        int size = pageSize(first);
        RankCursor cursor = RankCursor.decode(after);
        if (cursor != null) {
            cursor.tieAsId();
        }
        CityRow row = row(city);
        List<ExploreRow> rows = repository.list(ExploreRepository.cityGroup(row, group), places.freshAfter(),
                clock.instant(), null, null, spec -> ExploreRepository.bindCity(spec, row), cursor, size + 1);
        boolean more = rows.size() > size;
        List<ExploreRow> page = more ? rows.subList(0, size) : rows;
        Map<UUID, PlaceView> views = places.views(viewer, page.stream().map(ExploreRow::place).toList());
        List<PlaceEdgeView> edges = new ArrayList<>(page.size());
        for (ExploreRow r : page) {
            edges.add(new PlaceEdgeView(cursorOf(r), views.get(r.place().id())));
        }
        return new PlaceConnectionView(edges, pageInfo(edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor(), more));
    }

    private static CityView view(CityRow row) {
        return new CityView(row.code(), row.name(), row.provinceCode(), row.countryCode(), row.placesCount());
    }

    private static CityRow row(CityView city) {
        return new CityRow(city.code(), city.name(), city.provinceCode(), city.countryCode(), city.placesCount());
    }

    // ---- helpers ------------------------------------------------------------------------------

    private static String cursorOf(ExploreRow row) {
        return new RankCursor(row.rank(), row.sortName(), row.place().id().toString()).encode();
    }

    private static PageInfoView pageInfo(String endCursor, boolean more) {
        return new PageInfoView(more && endCursor != null, endCursor);
    }

    private static int pageSize(Integer first) {
        int size = first == null ? PlaceService.DEFAULT_LIMIT : first;
        if (size < 1 || size > PlaceService.MAX_LIMIT) {
            throw new ValidationFailedException("first", "Range");
        }
        return size;
    }
}
