package com.gezgin.checkin;

import com.gezgin.checkin.CheckInInputs.CreateCheckInInput;
import com.gezgin.checkin.CheckInInputs.DeleteCheckInInput;
import com.gezgin.checkin.CheckInInputs.UpdateCheckInInput;
import com.gezgin.checkin.CheckInViews.CheckInConnectionView;
import com.gezgin.checkin.CheckInViews.CheckInResultView;
import com.gezgin.checkin.CheckInViews.CheckInRulesView;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.checkin.CheckInViews.DeleteCheckInPayloadView;
import com.gezgin.checkin.CheckInViews.PointsBreakdownView;
import com.gezgin.checkin.CheckInViews.UpdateCheckInPayloadView;
import com.gezgin.checkin.VisitMapQueries.VisitedPlaceView;
import com.gezgin.checkin.VisitMapQueries.VisitedRegionsView;
import com.gezgin.common.security.CurrentUser;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the check-in contract (API_CONTRACT section 10, "Places and check-ins"). Thin by design: the rules are in
 * {@link CheckInService} and {@link CheckInQueries}. None of the operations is public, so anonymous callers are
 * answered UNAUTHENTICATED before a resolver runs. The visit map is in {@link VisitMapQueries}.
 */
@Controller
class CheckInController {

    private final CheckInService service;
    private final CheckInQueries queries;
    private final VisitMapQueries visitMap;

    CheckInController(CheckInService service, CheckInQueries queries, VisitMapQueries visitMap) {
        this.service = service;
        this.queries = queries;
        this.visitMap = visitMap;
    }

    @QueryMapping
    CheckInRulesView checkInRules() {
        CurrentUser.require();
        return queries.rules();
    }

    @QueryMapping
    CheckInView checkIn(@Argument String id) {
        return queries.checkIn(CurrentUser.require().userId(), id);
    }

    @QueryMapping
    CheckInConnectionView userCheckIns(
            @Argument String userId, @Argument String placeId, @Argument Integer first, @Argument String after) {
        return queries.userCheckIns(CurrentUser.require().userId(), userId, placeId, first, after);
    }

    @QueryMapping
    CheckInConnectionView placeCheckIns(@Argument String placeId, @Argument Integer first, @Argument String after) {
        return queries.placeCheckIns(CurrentUser.require().userId(), placeId, first, after);
    }

    @MutationMapping
    CheckInResultView createCheckIn(@Argument CreateCheckInInput input) {
        return service.create(CurrentUser.require().userId(), input);
    }

    @MutationMapping
    UpdateCheckInPayloadView updateCheckIn(@Argument UpdateCheckInInput input) {
        return new UpdateCheckInPayloadView(service.update(CurrentUser.require().userId(), input));
    }

    @MutationMapping
    DeleteCheckInPayloadView deleteCheckIn(@Argument DeleteCheckInInput input) {
        return service.delete(CurrentUser.require().userId(), input);
    }

    /** {@code CheckInResult.points}: the lines the Phase 5 listeners added and their sum (empty before Phase 5). */
    @SchemaMapping(typeName = "CheckInResult", field = "points")
    PointsBreakdownView points(CheckInResultView result) {
        return new PointsBreakdownView(result.awards().pointLines(), result.awards().pointsTotal());
    }

    @QueryMapping
    List<VisitedPlaceView> visitedPlaces(@Argument String userId) {
        return visitMap.places(CurrentUser.require().userId(), userId);
    }

    @QueryMapping
    VisitedRegionsView visitedRegions(@Argument String userId) {
        return visitMap.regions(CurrentUser.require().userId(), userId);
    }
}
