package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.media.MediaStorage;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-6.1 to BR-6.3, BR-6.7, CHK-15, CHK-16: soft delete, its effects, and that deleted check-ins vanish from every read. */
class CheckInDeleteIT extends CheckInTestBase {

    @Autowired
    MediaStorage storage;

    private GraphQlResponse placeQuery(TestUser viewer, UUID place) {
        return graphql("query($id: ID!) { place(id: $id) { viewerVisitCount viewerFirstVisitAt viewerLastVisitAt } }",
                Map.of("id", place.toString()), token(viewer));
    }

    // ---- effects -------------------------------------------------------------------------------------

    @Test
    void deletingReturnsEveryCounterToItsPreviousValue_BR6_7() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        Map<String, Object> before = stats(user.id());
        UUID ankara = placeAnkara();
        clock.advance(Duration.ofHours(3));
        UUID checkIn = createOk(user, ankara);
        assertThat(stats(user.id())).isNotEqualTo(before);

        GraphQlResponse response = delete(user, checkIn);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Boolean) response.path("$.data.deleteCheckIn.success")).isTrue();
        assertThat((Integer) response.path("$.data.deleteCheckIn.user.checkInsCount")).isEqualTo(1);
        assertThat((Integer) response.path("$.data.deleteCheckIn.user.uniquePlacesCount")).isEqualTo(1);
        assertThat(stats(user.id())).isEqualTo(before);
        assertThat(rows("SELECT count(*) FROM user_place_visit WHERE user_id = ? AND place_id = ?", user.id(), ankara))
                .isZero();
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void theVisitIsRecountedFromTheRemainingCheckIns_BR6_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        clock.advance(Duration.ofHours(13));
        UUID second = createOk(user, place);
        clock.advance(Duration.ofHours(13));
        UUID third = createOk(user, place);
        assertThat(rows("SELECT visit_count FROM user_place_visit WHERE user_id = ?", user.id())).isEqualTo(3);

        assertThat(delete(user, second).value("$.errors")).isNull();
        assertThat(rows("SELECT visit_count FROM user_place_visit WHERE user_id = ?", user.id())).isEqualTo(2);
        assertThat(stats(user.id())).containsEntry("checkin_count", 2).containsEntry("unique_place_count", 1);

        // The newest goes: the last visit moves back to the remaining one.
        assertThat(delete(user, third).value("$.errors")).isNull();
        Map<String, Object> visit = jdbc.queryForMap(
                "SELECT visit_count, first_visit_at, last_visit_at FROM user_place_visit WHERE user_id = ?", user.id());
        assertThat(visit.get("visit_count")).isEqualTo(1);
        assertThat(visit.get("first_visit_at")).isEqualTo(visit.get("last_visit_at"));
        GraphQlResponse detail = placeQuery(user, place);
        assertThat((Integer) detail.path("$.data.place.viewerVisitCount")).isEqualTo(1);
        assertThat((String) detail.path("$.data.place.viewerLastVisitAt")).isEqualTo("2026-01-15T10:00:00.000Z");

        assertThat(delete(user, first).value("$.errors")).isNull();
        assertThat(rows("SELECT count(*) FROM user_place_visit WHERE user_id = ?", user.id())).isZero();
        assertThat((Integer) placeQuery(user, place).path("$.data.place.viewerVisitCount")).isZero();
        assertThat(placeQuery(user, place).value("$.data.place.viewerFirstVisitAt")).isNull();
        assertThat(stats(user.id())).containsEntry("checkin_count", 0).containsEntry("unique_place_count", 0)
                .containsEntry("city_count", 0).containsEntry("country_count", 0);
    }

    @Test
    void cityAndCountryDropOnlyWhenNothingRemainsInThem_BR6_3_BR6_7() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID north = placeNorth();
        UUID ankara = placeAnkara();
        UUID berlin = placeBerlin();
        UUID inIstanbul = createOk(user, istanbul);
        UUID inNorth = createOk(user, north);
        clock.advance(Duration.ofHours(5));
        UUID inAnkara = createOk(user, ankara);
        clock.advance(Duration.ofHours(10));
        UUID inBerlin = createOk(user, berlin);
        assertThat(stats(user.id())).containsEntry("unique_place_count", 4).containsEntry("city_count", 3)
                .containsEntry("country_count", 2);

        // Two places share the province: deleting one keeps the city.
        assertThat(delete(user, inNorth).value("$.errors")).isNull();
        assertThat(stats(user.id())).containsEntry("unique_place_count", 3).containsEntry("city_count", 3);
        // The last one in the province takes the city with it.
        assertThat(delete(user, inIstanbul).value("$.errors")).isNull();
        assertThat(stats(user.id())).containsEntry("unique_place_count", 2).containsEntry("city_count", 2)
                .containsEntry("country_count", 2);
        // Turkey still has Ankara; Germany goes with Berlin.
        assertThat(delete(user, inBerlin).value("$.errors")).isNull();
        assertThat(stats(user.id())).containsEntry("unique_place_count", 1).containsEntry("city_count", 1)
                .containsEntry("country_count", 1);
        assertThat(delete(user, inAnkara).value("$.errors")).isNull();
        assertThat(stats(user.id())).containsEntry("checkin_count", 0).containsEntry("city_count", 0)
                .containsEntry("country_count", 0);
        assertCountersMatchTheCheckIns(user.id());

        // The events said which of the three no longer holds.
        assertThat(events.deleted).hasSize(4);
        CheckInDeleted north1 = events.deleted.get(0);
        assertThat(north1.placeNoLongerVisited()).isTrue();
        assertThat(north1.cityNoLongerVisited()).isFalse();
        assertThat(north1.countryNoLongerVisited()).isFalse();
        CheckInDeleted lastInIstanbul = events.deleted.get(1);
        assertThat(lastInIstanbul.cityNoLongerVisited()).isTrue();
        assertThat(lastInIstanbul.countryNoLongerVisited()).isFalse();
        assertThat(lastInIstanbul.cityKey()).isEqualTo("34");
        CheckInDeleted germany = events.deleted.get(2);
        assertThat(germany.cityKey()).isEqualTo("DE:Berlin");
        assertThat(germany.countryNoLongerVisited()).isTrue();
        assertThat(events.deleted.get(3).countryNoLongerVisited()).isTrue();
    }

    @Test
    void deletingOneOfTwoVisitsToAPlaceKeepsThePlaceCityAndCountry_BR6_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        clock.advance(Duration.ofHours(13));
        createOk(user, place);

        assertThat(delete(user, first).value("$.errors")).isNull();

        assertThat(stats(user.id())).containsEntry("checkin_count", 1).containsEntry("unique_place_count", 1)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);
        CheckInDeleted event = events.deleted.get(0);
        assertThat(event.placeNoLongerVisited()).isFalse();
        assertThat(event.cityNoLongerVisited()).isFalse();
        assertThat(event.countryNoLongerVisited()).isFalse();
        assertThat(event.wasScoringEligible()).isTrue();
        assertThat(event.checkInId()).isEqualTo(first);
        assertThat(event.createdAt()).isEqualTo(Instant.parse("2026-01-15T10:00:00Z"));
    }

    @Test
    void aVisitAfterTheDeletionIsAFirstVisitAgain_BR6_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        assertThat(delete(user, first).value("$.errors")).isNull();
        clock.advance(Duration.ofHours(13));

        createOk(user, place);

        CheckInCreated again = events.created.get(1);
        assertThat(again.firstVisitToPlace()).isTrue();
        assertThat(again.firstVisitToCity()).isTrue();
        assertThat(again.firstVisitToCountry()).isTrue();
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void theDeletedCheckInsPhotosAreDeletedAtOnce_BR6_2() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID photo = idOf(uploadJpeg(token(user)));
        Map<String, Object> input = input(placeIstanbul());
        input.put("mediaIds", List.of(photo.toString()));
        UUID checkIn = createOk(user, input);
        String url = checkIn(other, checkIn).path("$.data.checkIn.photos[0].url");
        Map<String, Object> keys = jdbc.queryForMap("SELECT storage_key, thumb_key FROM media_object WHERE id = ?", photo);
        assertThat(download(token(other), url).status()).isEqualTo(200);

        assertThat(delete(user, checkIn).value("$.errors")).isNull();

        assertThat(rows("SELECT count(*) FROM media_object WHERE id = ?", photo)).isZero();
        assertThat(rows("SELECT count(*) FROM checkin_photo WHERE checkin_id = ?", checkIn)).isZero();
        assertThat(storage.get((String) keys.get("storage_key"))).isEmpty();
        assertThat(storage.get((String) keys.get("thumb_key"))).isEmpty();
        assertThat(download(token(other), url).status()).isEqualTo(404);
        assertThat(download(token(user), url).status()).isEqualTo(404);
    }

    @Test
    void theRowStaysSoftDeleted_BR6_2() {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        clock.advance(Duration.ofMinutes(9));

        assertThat(delete(user, checkIn).value("$.errors")).isNull();

        assertThat(jdbc.queryForObject("SELECT deleted_at FROM checkin WHERE id = ?", java.sql.Timestamp.class, checkIn)
                .toInstant()).isEqualTo(Instant.parse("2026-01-15T10:09:00Z"));
    }

    // ---- reads ---------------------------------------------------------------------------------------

    @Test
    void aDeletedCheckInVanishesFromEveryRead_BR6_2() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID place = placeIstanbul();
        UUID kept = createOk(user, place);
        clock.advance(Duration.ofHours(1));
        UUID gone = createOk(user, place);

        assertThat(delete(user, gone).value("$.errors")).isNull();

        for (TestUser viewer : List.of(user, other)) {
            assertThat(checkIn(viewer, gone).errorCode()).isEqualTo("NOT_FOUND");
            assertThat(userCheckIns(viewer, user.id(), null, null, null).<List<String>>path("$.data.userCheckIns.edges[*].node.id"))
                    .containsExactly(kept.toString());
            assertThat(userCheckIns(viewer, user.id(), place, null, null).<List<String>>path("$.data.userCheckIns.edges[*].node.id"))
                    .containsExactly(kept.toString());
            assertThat(placeCheckIns(viewer, place, null, null).<List<String>>path("$.data.placeCheckIns.edges[*].node.id"))
                    .containsExactly(kept.toString());
        }
    }

    // ---- permissions and idempotency ---------------------------------------------------------------------

    @Test
    void anotherUserCannotDeleteAVisibleCheckIn_BR6_1_CHK16() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = createOk(owner, placeIstanbul());

        assertThat(delete(other, checkIn).errorCode()).isEqualTo("FORBIDDEN");

        assertThat(rows("SELECT count(*) FROM checkin WHERE id = ? AND deleted_at IS NULL", checkIn)).isEqualTo(1);
        assertThat(stats(owner.id())).containsEntry("checkin_count", 1);
    }

    @Test
    void unknownHiddenAndForeignDeletedCheckInsAreNotFound_BR6_1() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = createOk(owner, placeIstanbul());
        assertThat(delete(owner, UUID.randomUUID()).errorCode()).isEqualTo("NOT_FOUND");

        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", owner.id());
        assertThat(delete(other, checkIn).errorCode()).isEqualTo("NOT_FOUND");
        jdbc.update("UPDATE user_profile SET is_private = false WHERE user_id = ?", owner.id());

        assertThat(delete(owner, checkIn).value("$.errors")).isNull();
        assertThat(delete(other, checkIn).errorCode()).isEqualTo("NOT_FOUND");
        GraphQlResponse malformed = graphql("""
                mutation { deleteCheckIn(input: { checkInId: "x" }) { success } }""", token(owner));
        assertThat(malformed.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void deletingTwiceIsIdempotentForTheOwner_BR6_2() {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        UUID second = createOk(user, placeNorth());
        assertThat(delete(user, checkIn).value("$.errors")).isNull();
        Map<String, Object> afterFirst = stats(user.id());

        GraphQlResponse again = delete(user, checkIn);

        assertThat(again.value("$.errors")).as(again.body()).isNull();
        assertThat((Boolean) again.path("$.data.deleteCheckIn.success")).isTrue();
        assertThat(stats(user.id())).isEqualTo(afterFirst);
        assertThat(events.deleted).as("no second event").hasSize(1);
        assertThat(rows("SELECT count(*) FROM checkin WHERE id = ? AND deleted_at IS NULL", second)).isEqualTo(1);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void deletedCheckInsStillCountForTheCooldownAndTheLimits_BR6_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        assertThat(delete(user, first).value("$.errors")).isNull();

        GraphQlResponse again = create(user, input(place));

        assertThat((Boolean) again.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat((String) again.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
    }
}
