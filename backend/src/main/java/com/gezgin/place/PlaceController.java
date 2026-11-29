package com.gezgin.place;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.place.PlaceInputs.PositionInput;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Contract stubs of the places operations (API_CONTRACT section 10, "Places and check-ins"). Every operation answers
 * NOT_IMPLEMENTED until P3-02 replaces the body; none is public, so the deny-by-default check answers UNAUTHENTICATED
 * to anonymous callers first.
 */
@Controller
class PlaceController {

    @QueryMapping
    List<Object> placeCategories() {
        throw new NotImplementedException("placeCategories");
    }

    @QueryMapping
    List<Object> nearbyPlaces(@Argument PositionInput position, @Argument String query, @Argument Integer limit) {
        throw new NotImplementedException("nearbyPlaces");
    }

    @QueryMapping
    List<Object> searchPlaces(@Argument String text, @Argument PositionInput near, @Argument Integer limit) {
        throw new NotImplementedException("searchPlaces");
    }

    @QueryMapping
    Object place(@Argument String id) {
        throw new NotImplementedException("place");
    }
}
