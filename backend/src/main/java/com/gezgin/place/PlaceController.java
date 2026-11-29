package com.gezgin.place;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.place.PlaceInputs.PositionInput;
import com.gezgin.place.PlaceViews.CategoryView;
import com.gezgin.place.PlaceViews.NearbyPlaceView;
import com.gezgin.place.PlaceViews.PlaceSearchResultView;
import com.gezgin.place.PlaceViews.PlaceView;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the places operations (API_CONTRACT section 10, "Places and check-ins"). Thin by design: the rules are in
 * {@link PlaceService}. None of them is public, so anonymous callers are answered UNAUTHENTICATED before a resolver runs.
 */
@Controller
class PlaceController {

    private final PlaceService places;

    PlaceController(PlaceService places) {
        this.places = places;
    }

    @QueryMapping
    List<CategoryView> placeCategories() {
        CurrentUser.require();
        return places.categories();
    }

    @QueryMapping
    List<NearbyPlaceView> nearbyPlaces(@Argument PositionInput position, @Argument String query,
            @Argument Integer limit) {
        return places.nearby(CurrentUser.require().userId(), position, query, limit);
    }

    @QueryMapping
    List<PlaceSearchResultView> searchPlaces(@Argument String text, @Argument PositionInput near,
            @Argument Integer limit) {
        return places.search(CurrentUser.require().userId(), text, near, limit);
    }

    @QueryMapping
    PlaceView place(@Argument String id) {
        return places.detail(CurrentUser.require().userId(), id);
    }
}
