package com.gezgin.place;

import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.place.PlaceViews.PlaceView;
import java.util.List;

/** GraphQL output types of the search and explore contract (API_CONTRACT section 10, "Search, explore and city"). */
public final class ExploreViews {

    private ExploreViews() {}

    /** {@code CityPlaceGroup}: the groups of a city page, in the order a place is assigned to them (BR-19.5). */
    public enum CityPlaceGroup {
        LANDMARKS,
        HISTORIC_TOURIST,
        OTHER
    }

    /** {@code ExploreSectionKind} (BR-19.4). */
    public enum ExploreSectionKind {
        NEARBY,
        POPULAR,
        BADGE_PLACES
    }

    /** {@code PlaceEdge}. */
    public record PlaceEdgeView(String cursor, PlaceView node) {}

    /** {@code PlaceConnection}. */
    public record PlaceConnectionView(List<PlaceEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code CityPlaceGroupInfo}. */
    public record CityPlaceGroupInfoView(CityPlaceGroup group, int placesCount) {}

    /**
     * {@code City}. {@code badge}, {@code placeGroups} and {@code places} are resolved by {@link ExploreController}
     * (the badge by the gamification module).
     */
    public record CityView(String code, String name, String provinceCode, String countryCode, int placesCount) {}

    /** {@code CityEdge}. */
    public record CityEdgeView(String cursor, CityView node) {}

    /** {@code CityConnection}. */
    public record CityConnectionView(List<CityEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code ExplorePlace}. */
    public record ExplorePlaceView(PlaceView place, Integer distanceMeters, int recentCheckInCount) {}

    /** {@code ExplorePlaceEdge}. */
    public record ExplorePlaceEdgeView(String cursor, ExplorePlaceView node) {}

    /** {@code ExplorePlaceConnection}. */
    public record ExplorePlaceConnectionView(List<ExplorePlaceEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code ExploreSection}. */
    public record ExploreSectionView(ExploreSectionKind kind, List<ExplorePlaceView> places, boolean hasMore) {}
}
