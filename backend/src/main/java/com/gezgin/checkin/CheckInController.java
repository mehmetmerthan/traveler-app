package com.gezgin.checkin;

import com.gezgin.checkin.CheckInInputs.CreateCheckInInput;
import com.gezgin.checkin.CheckInInputs.DeleteCheckInInput;
import com.gezgin.checkin.CheckInInputs.UpdateCheckInInput;
import com.gezgin.common.error.NotImplementedException;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Contract stubs of the check-in and visit-map operations (API_CONTRACT section 10, "Places and check-ins"). Every
 * operation answers NOT_IMPLEMENTED until P3-03 (check-ins) and P3-07 (visited places and regions) replace the
 * bodies; none is public, so the deny-by-default check answers UNAUTHENTICATED to anonymous callers first.
 */
@Controller
class CheckInController {

    @QueryMapping
    Object checkInRules() {
        throw new NotImplementedException("checkInRules");
    }

    @QueryMapping
    Object checkIn(@Argument String id) {
        throw new NotImplementedException("checkIn");
    }

    @QueryMapping
    Object userCheckIns(
            @Argument String userId, @Argument String placeId, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("userCheckIns");
    }

    @QueryMapping
    Object placeCheckIns(@Argument String placeId, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("placeCheckIns");
    }

    @MutationMapping
    Object createCheckIn(@Argument CreateCheckInInput input) {
        throw new NotImplementedException("createCheckIn");
    }

    @MutationMapping
    Object updateCheckIn(@Argument UpdateCheckInInput input) {
        throw new NotImplementedException("updateCheckIn");
    }

    @MutationMapping
    Object deleteCheckIn(@Argument DeleteCheckInInput input) {
        throw new NotImplementedException("deleteCheckIn");
    }

    @QueryMapping
    List<Object> visitedPlaces(@Argument String userId) {
        throw new NotImplementedException("visitedPlaces");
    }

    @QueryMapping
    Object visitedRegions(@Argument String userId) {
        throw new NotImplementedException("visitedRegions");
    }
}
