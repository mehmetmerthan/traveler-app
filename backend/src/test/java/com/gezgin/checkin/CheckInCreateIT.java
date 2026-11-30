package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-3.1 to BR-3.10 in order, with boundary values (TESTING section 3, "Check-in"): the pipeline of createCheckIn, what a saved
 * check-in looks like, and the BR-5 side effects it has in the same transaction.
 */
class CheckInCreateIT extends CheckInTestBase {

    /** This class is about the check-in pipeline and its points lines; the badge engine has its own suite (BadgesIT). */
    @org.junit.jupiter.api.BeforeEach
    void withoutBadges() {
        jdbc.update("UPDATE badge SET active = FALSE");
    }

    private static String code(GraphQlResponse response) {
        return response.errorCodeOrNull();
    }

    // ---- BR-3.1 authentication --------------------------------------------------------------------

    @Test
    void anonymousCallersAreUnauthenticated_BR3_1() {
        UUID place = placeIstanbul();

        GraphQlResponse response = graphql("mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { isReplay } }",
                Map.of("input", input(place)), null);

        assertThat(code(response)).isEqualTo("UNAUTHENTICATED");
        assertThat(rows("SELECT count(*) FROM checkin")).isZero();
    }

    @Test
    void aSuspendedAccountLosesAccessAtOnceAndCreatesNothing_BR3_1_D047() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                java.sql.Timestamp.from(clock.instant()), user.id());

        // D-047: a suspended account's sessions stop working on the next request, so BR-3.1 answers UNAUTHENTICATED.
        assertThat(code(create(user, input))).isEqualTo("UNAUTHENTICATED");
        assertThat(checkInRows(user.id())).isZero();
    }

    @Test
    void anUnverifiedAccountCreatesNothing_BR3_1() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE user_account SET email_verified_at = NULL WHERE id = ?", user.id());

        assertThat(code(create(user, input(placeIstanbul())))).isEqualTo("UNAUTHENTICATED");
        assertThat(checkInRows(user.id())).isZero();
    }

    // ---- a successful check-in --------------------------------------------------------------------

    @Test
    void aValidCheckInIsSavedWithItsSideEffects_BR5() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        input.put("caption", "  Lovely view  ");

        GraphQlResponse response = create(user, input);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Boolean) response.path("$.data.createCheckIn.isReplay")).isFalse();
        assertThat((Boolean) response.path("$.data.createCheckIn.scoringEligible")).isTrue();
        assertThat(response.value("$.data.createCheckIn.nonScoringReason")).isNull();
        assertThat((String) response.path("$.data.createCheckIn.checkIn.caption")).isEqualTo("Lovely view");
        assertThat((String) response.path("$.data.createCheckIn.checkIn.createdAt")).isEqualTo("2026-01-15T10:00:00.000Z");
        assertThat(response.value("$.data.createCheckIn.checkIn.editedAt")).isNull();
        assertThat((Boolean) response.path("$.data.createCheckIn.checkIn.viewerCanEdit")).isTrue();
        assertThat((Boolean) response.path("$.data.createCheckIn.checkIn.viewerCanDelete")).isTrue();
        assertThat((String) response.path("$.data.createCheckIn.checkIn.author.id")).isEqualTo(user.id().toString());
        assertThat((String) response.path("$.data.createCheckIn.checkIn.place.id")).isEqualTo(place.toString());
        assertThat((Integer) response.path("$.data.createCheckIn.checkIn.place.viewerVisitCount")).isEqualTo(1);
        // The first check-in at a new place in a new city and country (CHK-12, BR-4.4); PointsIT checks every award alone.
        assertThat((Integer) response.path("$.data.createCheckIn.points.total")).isEqualTo(175);
        assertThat(response.<List<String>>path("$.data.createCheckIn.points.lines[*].reason")).containsExactly(
                "CHECKIN_BASE", "FIRST_VISIT_PLACE", "FIRST_VISIT_CITY", "FIRST_VISIT_COUNTRY");
        assertThat((List<?>) response.path("$.data.createCheckIn.newBadges")).isEmpty();
        assertThat((List<?>) response.path("$.data.createCheckIn.completedChallenges")).isEmpty();
        assertThat((List<?>) response.path("$.data.createCheckIn.challengeProgress")).isEmpty();
        // The result carries the viewer's refreshed profile (counters of the same transaction).
        assertThat((Integer) response.path("$.data.createCheckIn.user.checkInsCount")).isEqualTo(1);
        assertThat((Integer) response.path("$.data.createCheckIn.user.uniquePlacesCount")).isEqualTo(1);
        assertThat(stats(user.id())).containsEntry("checkin_count", 1).containsEntry("unique_place_count", 1)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);
        assertThat(rows("SELECT visit_count FROM user_place_visit WHERE user_id = ? AND place_id = ?", user.id(), place))
                .isEqualTo(1);
        assertCountersMatchTheCheckIns(user.id());
        // The event of Phase 5 saw the first visits and the eligibility.
        assertThat(events.created).hasSize(1);
        CheckInCreated event = events.created.get(0);
        assertThat(event.scoringEligible()).isTrue();
        assertThat(event.firstVisitToPlace()).isTrue();
        assertThat(event.firstVisitToCity()).isTrue();
        assertThat(event.firstVisitToCountry()).isTrue();
        assertThat(event.cityKey()).isEqualTo("34");
        assertThat(event.countryCode()).isEqualTo("TR");
        assertThat(event.photoCount()).isZero();
    }

    @Test
    void anEmptyOrBlankCaptionIsNoCaption_BR3_3() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("caption", "   ");

        GraphQlResponse response = create(user, input);

        assertThat(response.value("$.data.createCheckIn.checkIn.caption")).isNull();
        assertThat(jdbc.queryForObject("SELECT caption FROM checkin WHERE user_id = ?", String.class, user.id())).isNull();
    }

    @Test
    void photosAreAttachedInTheGivenOrder_BR5_1() {
        TestUser user = createSignedInUser();
        UUID first = idOf(uploadJpeg(token(user)));
        UUID second = idOf(uploadJpeg(token(user)));
        UUID third = idOf(uploadJpeg(token(user)));
        Map<String, Object> input = input(placeIstanbul());
        input.put("mediaIds", List.of(second.toString(), third.toString(), first.toString()));

        GraphQlResponse response = create(user, input);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        List<String> photoIds = response.path("$.data.createCheckIn.checkIn.photos[*].id");
        assertThat(photoIds).containsExactly(second.toString(), third.toString(), first.toString());
        UUID checkIn = UUID.fromString(response.path("$.data.createCheckIn.checkIn.id"));
        for (UUID media : List.of(first, second, third)) {
            assertThat(jdbc.queryForMap("SELECT attached_to_type, attached_to_id FROM media_object WHERE id = ?", media))
                    .containsEntry("attached_to_type", "CHECKIN").containsEntry("attached_to_id", checkIn);
        }
        assertThat(jdbc.queryForList("SELECT media_id FROM checkin_photo WHERE checkin_id = ? ORDER BY position",
                UUID.class, checkIn)).containsExactly(second, third, first);
        assertThat(events.created.get(0).photoCount()).isEqualTo(3);
    }

    @Test
    void theDevicePositionIsStoredOnlyForAudit_BR3_11() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        input.put("position", position(41.00005, 29.00007, 12.34, false));

        UUID checkIn = createOk(user, input);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT device_lat, device_lng, device_accuracy_m, device_mocked, distance_m FROM checkin WHERE id = ?", checkIn);
        assertThat((double) row.get("device_lat")).isEqualTo(41.00005);
        assertThat((double) row.get("device_lng")).isEqualTo(29.00007);
        assertThat((double) row.get("device_accuracy_m")).isEqualTo(12.34);
        assertThat(row.get("device_mocked")).isEqualTo(false);
        assertThat((int) row.get("distance_m")).isEqualTo(
                GeoDistance.metersRoundedUp(41.00005, 29.00007, ISTANBUL_LAT, ISTANBUL_LNG));
    }

    @Test
    void noResponseEverContainsTheDevicePosition_BR3_11() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        input.put("position", position(41.00005, 29.00007, 12.34, false));
        input.put("caption", "first");

        List<GraphQlResponse> responses = new ArrayList<>();
        GraphQlResponse created = create(user, input);
        responses.add(created);
        UUID checkIn = UUID.fromString(created.path("$.data.createCheckIn.checkIn.id"));
        responses.add(create(user, input));
        responses.add(checkIn(user, checkIn));
        responses.add(checkIn(other, checkIn));
        responses.add(userCheckIns(user, user.id(), null, null, null));
        responses.add(userCheckIns(other, user.id(), place, null, null));
        responses.add(placeCheckIns(other, place, null, null));
        responses.add(update(user, Map.of("checkInId", checkIn.toString(), "caption", "second")));
        responses.add(delete(user, checkIn));

        for (GraphQlResponse response : responses) {
            assertThat(response.body()).doesNotContain("41.00005").doesNotContain("29.00007").doesNotContain("12.34")
                    .doesNotContain("deviceLat").doesNotContain("accuracy");
        }
    }

    // ---- BR-3.2 idempotency ------------------------------------------------------------------------

    @Test
    void aReplayReturnsTheOriginalResultAndChangesNothing_BR3_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        input.put("caption", "once");
        GraphQlResponse first = create(user, input);
        Map<String, Object> before = stats(user.id());
        int checkIns = checkInRows(user.id());

        clock.advance(Duration.ofMinutes(5));
        GraphQlResponse replay = create(user, input);

        assertThat(replay.value("$.errors")).as(replay.body()).isNull();
        assertThat((Boolean) first.path("$.data.createCheckIn.isReplay")).isFalse();
        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat((String) replay.path("$.data.createCheckIn.checkIn.id"))
                .isEqualTo(first.path("$.data.createCheckIn.checkIn.id"));
        assertThat((String) replay.path("$.data.createCheckIn.checkIn.createdAt"))
                .isEqualTo(first.path("$.data.createCheckIn.checkIn.createdAt"));
        assertThat((Boolean) replay.path("$.data.createCheckIn.scoringEligible")).isTrue();
        assertThat(checkInRows(user.id())).isEqualTo(checkIns);
        assertThat(stats(user.id())).isEqualTo(before);
        assertThat(rows("SELECT visit_count FROM user_place_visit WHERE user_id = ?", user.id())).isEqualTo(1);
        assertThat(events.created).hasSize(1);
    }

    @Test
    void aReplayReproducesTheSavedNonScoringReason_BR3_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofMinutes(5));
        Map<String, Object> input = input(place);
        GraphQlResponse first = create(user, input);
        assertThat((String) first.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");

        clock.advance(Duration.ofHours(13));
        GraphQlResponse replay = create(user, input);

        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat((Boolean) replay.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat((String) replay.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
    }

    @Test
    void aReplayIsAnsweredBeforeInputPlaceLocationAndRateChecks_BR3_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        createOk(user, input);
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1, null);
        // A retry that would now fail every later step still returns the stored result.
        Map<String, Object> retry = new HashMap<>(input);
        retry.put("placeId", "not-a-uuid");
        retry.put("position", null);
        retry.put("caption", "x".repeat(10_000));

        GraphQlResponse replay = create(user, retry);

        assertThat(replay.value("$.errors")).as(replay.body()).isNull();
        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        // A new request id at the same moment is rate limited (the limit is 1 per hour now).
        assertThat(code(create(user, input(place)))).isEqualTo("RATE_LIMITED");
    }

    @Test
    void aRequestIdIsPerUser_BR3_2() {
        TestUser one = createSignedInUser();
        TestUser two = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);

        UUID first = createOk(one, input);
        GraphQlResponse second = create(two, input);

        assertThat(second.value("$.errors")).isNull();
        assertThat((Boolean) second.path("$.data.createCheckIn.isReplay")).isFalse();
        assertThat((String) second.path("$.data.createCheckIn.checkIn.id")).isNotEqualTo(first.toString());
    }

    @Test
    void aReplayOfADeletedCheckInIsNotFoundAndCreatesNothing_BR3_2_BR6_2() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        UUID checkIn = createOk(user, input);
        assertThat(delete(user, checkIn).value("$.errors")).isNull();

        GraphQlResponse replay = create(user, input);

        assertThat(code(replay)).isEqualTo("NOT_FOUND");
        assertThat(checkInRows(user.id())).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM checkin WHERE user_id = ? AND deleted_at IS NULL", user.id())).isZero();
    }

    @Test
    void aMalformedRequestIdIsValidationFailed_BR3_2() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("clientRequestId", "nope");

        GraphQlResponse response = create(user, input);

        assertThat(code(response)).isEqualTo("VALIDATION_FAILED");
        assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("clientRequestId");
    }

    // ---- BR-3.3 input -----------------------------------------------------------------------------

    @Test
    void theCaptionLimitIsInclusiveAndComesFromConfiguration_BR3_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> atLimit = input(place);
        atLimit.put("caption", "a".repeat(500));
        Map<String, Object> over = input(place);
        over.put("caption", "a".repeat(501));

        assertThat(create(user, atLimit).value("$.errors")).isNull();
        GraphQlResponse rejected = create(user, over);
        assertThat(code(rejected)).isEqualTo("VALIDATION_FAILED");
        assertThat((String) rejected.path("$.errors[0].extensions.fields[0].field")).isEqualTo("caption");

        settings.set(Settings.CHECKIN_CAPTION_MAX_LENGTH, 20, null);
        Map<String, Object> twentyOne = input(place);
        twentyOne.put("caption", "b".repeat(21));
        Map<String, Object> twenty = input(place);
        twenty.put("caption", "b".repeat(20));
        assertThat(code(create(user, twentyOne))).isEqualTo("VALIDATION_FAILED");
        assertThat(create(user, twenty).value("$.errors")).isNull();
    }

    @Test
    void theCaptionIsCountedInCharactersAndTrimmedFirst_BR3_3() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_CAPTION_MAX_LENGTH, 3, null);
        UUID place = placeIstanbul();
        Map<String, Object> emojis = input(place);
        emojis.put("caption", "😀😀😀");
        Map<String, Object> padded = input(place);
        padded.put("caption", "  abc  ");
        Map<String, Object> tooLong = input(place);
        tooLong.put("caption", "😀😀😀😀");

        assertThat(create(user, emojis).value("$.errors")).isNull();
        assertThat(create(user, padded).value("$.errors")).isNull();
        assertThat(code(create(user, tooLong))).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void theNumberOfPhotosIsLimitedByConfiguration_BR3_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        List<String> six = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            six.add(idOf(uploadJpeg(token(user))).toString());
        }
        Map<String, Object> input = input(place);
        input.put("mediaIds", six);

        GraphQlResponse tooMany = create(user, input);

        assertThat(code(tooMany)).isEqualTo("VALIDATION_FAILED");
        assertThat((String) tooMany.path("$.errors[0].extensions.fields[0].field")).isEqualTo("mediaIds");
        assertThat(rows("SELECT count(*) FROM media_object WHERE attached_to_type IS NOT NULL")).isZero();

        Map<String, Object> five = input(place);
        five.put("mediaIds", six.subList(0, 5));
        assertThat(create(user, five).value("$.errors")).isNull();

        settings.set(Settings.CHECKIN_MAX_PHOTOS, 1, null);
        Map<String, Object> two = input(place);
        two.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString(), idOf(uploadJpeg(token(user))).toString()));
        assertThat(code(create(user, two))).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void duplicateMalformedAndForeignMediaIdsAreValidationFailed_BR3_3() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID place = placeIstanbul();
        String mine = idOf(uploadJpeg(token(user))).toString();
        String foreign = idOf(uploadJpeg(token(other))).toString();
        String unknown = UUID.randomUUID().toString();

        for (List<String> ids : List.of(List.of(mine, mine), List.of("junk"), List.of(foreign), List.of(unknown),
                List.of(mine, foreign))) {
            Map<String, Object> input = input(place);
            input.put("mediaIds", ids);
            GraphQlResponse response = create(user, input);
            assertThat(code(response)).as(ids.toString()).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("mediaIds");
        }
        assertThat(checkInRows(user.id())).isZero();
        assertThat(rows("SELECT count(*) FROM media_object WHERE attached_to_type IS NOT NULL")).isZero();
    }

    @Test
    void anAlreadyAttachedMediaIsValidationFailed_BR3_3() {
        TestUser user = createSignedInUser();
        String photo = idOf(uploadJpeg(token(user))).toString();
        Map<String, Object> first = input(placeIstanbul());
        first.put("mediaIds", List.of(photo));
        assertThat(create(user, first).value("$.errors")).isNull();

        Map<String, Object> second = input(placeNorth());
        second.put("mediaIds", List.of(photo));

        assertThat(code(create(user, second))).isEqualTo("VALIDATION_FAILED");
        assertThat(checkInRows(user.id())).isEqualTo(1);
    }

    @Test
    void aMalformedPlaceIdAndOutOfRangePositionsAreValidationFailed_BR3_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> badPlace = input(place);
        badPlace.put("placeId", "x");
        Map<String, Object> badLat = input(place);
        badLat.put("position", position(90.0001, 29.0, 10.0, false));
        Map<String, Object> badLng = input(place);
        badLng.put("position", position(41.0, -180.5, 10.0, false));
        Map<String, Object> badAccuracy = input(place);
        badAccuracy.put("position", position(41.0, 29.0, -1.0, false));

        assertThat((String) create(user, badPlace).path("$.errors[0].extensions.fields[0].field")).isEqualTo("placeId");
        assertThat((String) create(user, badLat).path("$.errors[0].extensions.fields[0].field"))
                .isEqualTo("position.latitude");
        assertThat((String) create(user, badLng).path("$.errors[0].extensions.fields[0].field"))
                .isEqualTo("position.longitude");
        assertThat((String) create(user, badAccuracy).path("$.errors[0].extensions.fields[0].field"))
                .isEqualTo("position.accuracyMeters");
        assertThat(checkInRows(user.id())).isZero();
    }

    @Test
    void inputIsCheckedBeforeThePlace_BR3_3_BR3_4() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("placeId", UUID.randomUUID().toString());
        input.put("caption", "c".repeat(501));

        assertThat(code(create(user, input))).isEqualTo("VALIDATION_FAILED");
    }

    // ---- BR-3.4 place ---------------------------------------------------------------------------------

    @Test
    void anUnknownPlaceIsPlaceNotFoundBeforeTheLocationIsLookedAt_BR3_4() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("placeId", UUID.randomUUID().toString());
        input.put("position", null);

        assertThat(code(create(user, input))).isEqualTo("PLACE_NOT_FOUND");
        assertThat(checkInRows(user.id())).isZero();
    }

    // ---- BR-3.5 location quality --------------------------------------------------------------------

    @Test
    void aMissingPositionIsLocationRequired_BR3_5() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("position", null);

        assertThat(code(create(user, input))).isEqualTo("LOCATION_REQUIRED");

        input.remove("position");
        assertThat(code(create(user, input))).isEqualTo("LOCATION_REQUIRED");
    }

    @Test
    void aMissingAccuracyIsInaccurate_BR3_5() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> input = input(place);
        input.put("position", position(ISTANBUL_LAT, ISTANBUL_LNG, null, false));

        GraphQlResponse response = create(user, input);

        assertThat(code(response)).isEqualTo("LOCATION_INACCURATE");
        assertThat((Integer) response.path("$.errors[0].extensions.maxAccuracyMeters")).isEqualTo(150);
    }

    @Test
    void theAccuracyLimitIsInclusiveAndComesFromConfiguration_BR3_5() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> exactly = input(place);
        exactly.put("position", position(ISTANBUL_LAT, ISTANBUL_LNG, 150.0, false));
        Map<String, Object> worse = input(place);
        worse.put("position", position(ISTANBUL_LAT, ISTANBUL_LNG, 150.01, false));

        assertThat(create(user, exactly).value("$.errors")).isNull();
        assertThat(code(create(user, worse))).isEqualTo("LOCATION_INACCURATE");

        settings.set(Settings.CHECKIN_MAX_ACCURACY_METERS, 50, null);
        Map<String, Object> over50 = input(place);
        over50.put("position", position(ISTANBUL_LAT, ISTANBUL_LNG, 50.5, false));
        GraphQlResponse response = create(user, over50);
        assertThat(code(response)).isEqualTo("LOCATION_INACCURATE");
        assertThat((Integer) response.path("$.errors[0].extensions.maxAccuracyMeters")).isEqualTo(50);
    }

    @Test
    void locationIsCheckedBeforeDistance_BR3_5_BR3_6() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("position", position(ANKARA_LAT, ANKARA_LNG, 500.0, false));

        assertThat(code(create(user, input))).isEqualTo("LOCATION_INACCURATE");
    }

    // ---- BR-3.6 distance --------------------------------------------------------------------------------

    @Test
    void exactlyAtTheRadiusPassesAndJustOutsideIsTooFar_BR3_6() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        double atRadius = latitudeAtRadius(ISTANBUL_LAT, ISTANBUL_LNG, 200);
        double distance = GeoDistance.meters(ISTANBUL_LAT, ISTANBUL_LNG, atRadius, ISTANBUL_LNG);
        assertThat(distance).isLessThanOrEqualTo(200.0).isGreaterThan(199.999);
        Map<String, Object> inside = input(place);
        inside.put("position", position(atRadius, ISTANBUL_LNG, 10.0, false));
        Map<String, Object> outside = input(place);
        outside.put("position", position(atRadius + 1e-7, ISTANBUL_LNG, 10.0, false));

        GraphQlResponse tooFar = create(user, outside);
        GraphQlResponse ok = create(user, inside);

        assertThat(code(tooFar)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) tooFar.path("$.errors[0].extensions.distanceMeters")).isEqualTo(201);
        assertThat((Integer) tooFar.path("$.errors[0].extensions.allowedMeters")).isEqualTo(200);
        assertThat(ok.value("$.errors")).as(ok.body()).isNull();
        assertThat(jdbc.queryForObject("SELECT distance_m FROM checkin WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(200);
    }

    @Test
    void thePlaceOverrideDecidesTheRadius_BR3_6() {
        TestUser user = createSignedInUser();
        UUID wide = place("Wide " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG, "TR", "Istanbul", "34", 1000);
        Map<String, Object> at900 = input(wide);
        at900.put("position", position(latitudeAtRadius(ISTANBUL_LAT, ISTANBUL_LNG, 900), ISTANBUL_LNG, 10.0, false));
        Map<String, Object> at1100 = input(wide);
        at1100.put("position", position(latitudeAtRadius(ISTANBUL_LAT, ISTANBUL_LNG, 1100), ISTANBUL_LNG, 10.0, false));

        assertThat(create(user, at900).value("$.errors")).isNull();
        GraphQlResponse tooFar = create(user, at1100);
        assertThat(code(tooFar)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) tooFar.path("$.errors[0].extensions.allowedMeters")).isEqualTo(1000);
    }


    private GraphQlResponse createAt(TestUser user, UUID place, int meters) {
        Map<String, Object> in = input(place);
        in.put("position", position(latitudeAtRadius(ISTANBUL_LAT, ISTANBUL_LNG, meters), ISTANBUL_LNG, 10.0, false));
        return create(user, in);
    }

    @Test
    void theDefaultRadiusSettingDecidesTheRadiusOfADefaultClassCategory_BR2_BR3_6() {
        TestUser user = createSignedInUser();
        UUID cafe = place("Cafe " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
        jdbc.update("UPDATE place SET category_code = 'CAFE' WHERE id = ?", cafe);

        GraphQlResponse refused = createAt(user, cafe, 300);
        assertThat(code(refused)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) refused.path("$.errors[0].extensions.allowedMeters")).isEqualTo(200);

        settings.set(Settings.CHECKIN_DEFAULT_RADIUS_METERS, 400, null);
        assertThat(createAt(user, cafe, 300).value("$.errors")).isNull();

        settings.set(Settings.CHECKIN_DEFAULT_RADIUS_METERS, 100, null);
        GraphQlResponse lowered = createAt(user, cafe, 150);
        assertThat(code(lowered)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) lowered.path("$.errors[0].extensions.allowedMeters")).isEqualTo(100);
        // The wide-area setting does not touch a default class category.
        settings.set(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS, 5000, null);
        assertThat(code(createAt(user, cafe, 150))).isEqualTo("TOO_FAR_FROM_PLACE");
    }

    @Test
    void theWideAreaRadiusSettingDecidesTheRadiusOfAWideClassCategory_BR2_BR3_6() {
        TestUser user = createSignedInUser();
        UUID park = place("Park " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
        jdbc.update("UPDATE place SET category_code = 'PARK' WHERE id = ?", park);

        GraphQlResponse refused = createAt(user, park, 1100);
        assertThat(code(refused)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) refused.path("$.errors[0].extensions.allowedMeters")).isEqualTo(1000);

        settings.set(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS, 1500, null);
        assertThat(createAt(user, park, 1100).value("$.errors")).isNull();

        settings.set(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS, 800, null);
        GraphQlResponse lowered = createAt(user, park, 900);
        assertThat(code(lowered)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) lowered.path("$.errors[0].extensions.allowedMeters")).isEqualTo(800);
        // The default radius setting does not touch a wide class category.
        settings.set(Settings.CHECKIN_DEFAULT_RADIUS_METERS, 5000, null);
        assertThat(code(createAt(user, park, 900))).isEqualTo("TOO_FAR_FROM_PLACE");
    }
    @Test
    void aSeededLandmarkUsesItsZoneRadius_BR3_6() {
        TestUser user = createSignedInUser();
        UUID topkapi = seededPlaceId("LM_TOPKAPI");
        double[] at = positionOf(topkapi);
        Map<String, Object> inside = input(topkapi);
        inside.put("position", position(latitudeAtRadius(at[0], at[1], 399), at[1], 10.0, false));
        Map<String, Object> outside = input(topkapi);
        outside.put("position", position(latitudeAtRadius(at[0], at[1], 401), at[1], 10.0, false));

        assertThat(create(user, inside).value("$.errors")).isNull();
        GraphQlResponse tooFar = create(user, outside);
        assertThat(code(tooFar)).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat((Integer) tooFar.path("$.errors[0].extensions.allowedMeters")).isEqualTo(400);
    }

    UUID seededPlaceId(String code) {
        return jdbc.queryForObject("SELECT id FROM place WHERE provider = 'SEED' AND external_id = ?", UUID.class, code);
    }

    @Test
    void distanceIsCheckedBeforeTheRateLimit_BR3_6_BR3_7() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1, null);
        createOk(user, place);
        Map<String, Object> far = input(place);
        far.put("position", position(ANKARA_LAT, ANKARA_LNG, 10.0, false));

        assertThat(code(create(user, far))).isEqualTo("TOO_FAR_FROM_PLACE");
        assertThat(code(create(user, input(place)))).isEqualTo("RATE_LIMITED");
    }

    // ---- BR-3.7 rate limits ---------------------------------------------------------------------------

    @Test
    void theHourlyLimitIsSlidingAndTheRetryTimeIsExact_BR3_7() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 3, null);
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofMinutes(10));
        createOk(user, place);
        clock.advance(Duration.ofMinutes(10));
        createOk(user, place);
        clock.advance(Duration.ofMinutes(10));

        GraphQlResponse limited = create(user, input(place));

        assertThat(code(limited)).isEqualTo("RATE_LIMITED");
        // The first check-in (30 minutes ago) leaves the window in 30 minutes.
        assertThat(((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).longValue()).isEqualTo(1800L);
        assertThat(checkInRows(user.id())).isEqualTo(3);

        clock.advance(Duration.ofMinutes(29).plusSeconds(59));
        GraphQlResponse almost = create(user, input(place));
        assertThat(code(almost)).isEqualTo("RATE_LIMITED");
        assertThat(((Number) almost.path("$.errors[0].extensions.retryAfterSeconds")).longValue()).isEqualTo(1L);

        clock.advance(Duration.ofSeconds(1));
        assertThat(create(user, input(place)).value("$.errors")).isNull();
    }

    @Test
    void theDailyLimitFollowsTheIstanbulCalendarDay_BR3_7_BR1_1() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 2, null);
        UUID place = placeIstanbul();
        // 23:00 in Istanbul on 15 January; the day ends at 21:00 UTC.
        clock.set(Instant.parse("2026-01-15T20:00:00Z"));
        createOk(user, place);
        clock.advance(Duration.ofMinutes(10));
        createOk(user, place);
        clock.advance(Duration.ofMinutes(20));

        GraphQlResponse limited = create(user, input(place));

        assertThat(code(limited)).isEqualTo("RATE_LIMITED");
        assertThat(((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).longValue())
                .isEqualTo(Duration.ofMinutes(30).toSeconds());

        clock.set(Instant.parse("2026-01-15T20:59:59Z"));
        GraphQlResponse lastSecond = create(user, input(place));
        assertThat(code(lastSecond)).isEqualTo("RATE_LIMITED");
        assertThat(((Number) lastSecond.path("$.errors[0].extensions.retryAfterSeconds")).longValue()).isEqualTo(1L);

        // Midnight in Istanbul: the two earlier check-ins belong to yesterday.
        clock.set(Instant.parse("2026-01-15T21:00:00Z"));
        assertThat(create(user, input(place)).value("$.errors")).isNull();
        assertThat(create(user, input(place)).value("$.errors")).isNull();
        assertThat(code(create(user, input(place)))).isEqualTo("RATE_LIMITED");
    }

    @Test
    void theDayIsNotTheUtcDay_BR1_1() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1, null);
        UUID place = placeIstanbul();
        // 00:30 in Istanbul on 16 January is 21:30 UTC on the 15th: a check-in at 22:00 UTC on the 15th (01:00 on the 16th)
        // follows one at 20:30 UTC (23:30 on the 15th) in a different Istanbul day, though the same UTC day.
        clock.set(Instant.parse("2026-01-15T20:30:00Z"));
        createOk(user, place);
        clock.set(Instant.parse("2026-01-15T22:00:00Z"));

        assertThat(create(user, input(place)).value("$.errors")).isNull();
    }

    @Test
    void whenBothLimitsApplyTheLongerWaitIsReported_BR3_7() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 2, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 2, null);
        UUID place = placeIstanbul();
        clock.set(Instant.parse("2026-01-15T19:50:00Z"));
        createOk(user, place);
        clock.set(Instant.parse("2026-01-15T20:10:00Z"));
        createOk(user, place);
        clock.set(Instant.parse("2026-01-15T20:20:00Z"));

        GraphQlResponse limited = create(user, input(place));

        // The hourly window frees at 20:50 (30 minutes), the day ends at 21:00 (40 minutes).
        assertThat(((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).longValue())
                .isEqualTo(Duration.ofMinutes(40).toSeconds());
    }

    @Test
    void deletedCheckInsCountForTheLimits_BR3_7_BR6_2() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 2, null);
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        UUID second = createOk(user, place);
        assertThat(delete(user, first).value("$.errors")).isNull();
        assertThat(delete(user, second).value("$.errors")).isNull();

        assertThat(code(create(user, input(place)))).isEqualTo("RATE_LIMITED");
    }

    @Test
    void aRateLimitedRequestSavesNothingAndLimitsAreForOneUser_BR3_7() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1, null);
        UUID place = placeIstanbul();
        createOk(user, place);

        assertThat(code(create(user, input(place)))).isEqualTo("RATE_LIMITED");
        assertThat(create(other, input(place)).value("$.errors")).isNull();
        assertThat(checkInRows(user.id())).isEqualTo(1);
        assertCountersMatchTheCheckIns(user.id());
    }

    // ---- BR-3.8 cooldown ---------------------------------------------------------------------------------

    @Test
    void aSecondCheckInInsideTheCooldownIsSavedButDoesNotScore_BR3_8() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofHours(11).plusMinutes(59).plusSeconds(59));

        GraphQlResponse second = create(user, input(place));

        assertThat(second.value("$.errors")).as(second.body()).isNull();
        assertThat((Boolean) second.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat((String) second.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
        assertThat((Integer) second.path("$.data.createCheckIn.points.total")).isZero();
        assertThat(checkInRows(user.id())).isEqualTo(2);
        // A cooldown is not suspicious: no moderation flag.
        assertThat(rows("SELECT count(*) FROM checkin WHERE moderation_flag IS NOT NULL")).isZero();
        // It still counts as a visit.
        assertThat(rows("SELECT visit_count FROM user_place_visit WHERE user_id = ?", user.id())).isEqualTo(2);
        assertThat(stats(user.id())).containsEntry("checkin_count", 2).containsEntry("unique_place_count", 1);
        assertThat(events.created.get(1).scoringEligible()).isFalse();
        assertThat(events.created.get(1).nonScoringReason()).isEqualTo(NonScoringReason.SAME_PLACE_COOLDOWN);
        assertThat(events.created.get(1).firstVisitToPlace()).isFalse();
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void exactlyAtTheEndOfTheCooldownTheCheckInScores_BR3_8() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofHours(12));

        GraphQlResponse second = create(user, input(place));

        assertThat((Boolean) second.path("$.data.createCheckIn.scoringEligible")).isTrue();
        assertThat(second.value("$.data.createCheckIn.nonScoringReason")).isNull();
    }

    @Test
    void theCooldownHoursComeFromConfigurationAndOtherPlacesAreNotAffected_BR3_8() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofHours(2));

        assertThat((Boolean) create(user, input(placeNorth())).path("$.data.createCheckIn.scoringEligible")).isTrue();
        assertThat((Boolean) create(user, input(place)).path("$.data.createCheckIn.scoringEligible")).isFalse();

        settings.set(Settings.CHECKIN_SAME_PLACE_COOLDOWN_HOURS, 1, null);
        assertThat((Boolean) create(user, input(place)).path("$.data.createCheckIn.scoringEligible"))
                .as("the cooldown is 1 hour and the last visit was 0 minutes ago").isFalse();
        clock.advance(Duration.ofHours(1));
        assertThat((Boolean) create(user, input(place)).path("$.data.createCheckIn.scoringEligible")).isTrue();
    }

    @Test
    void aDeletedCheckInStillStartsTheCooldown_BR3_8_BR6_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        assertThat(delete(user, first).value("$.errors")).isNull();
        clock.advance(Duration.ofHours(1));

        GraphQlResponse again = create(user, input(place));

        assertThat((Boolean) again.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat((String) again.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
        // The first-visit flags look at live check-ins only: the deleted one no longer counts as a visit.
        assertThat(events.created.get(1).firstVisitToPlace()).isTrue();
    }

    @Test
    void theCooldownIsPerUser_BR3_8() {
        TestUser one = createSignedInUser();
        TestUser two = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(one, place);

        assertThat((Boolean) create(two, input(place)).path("$.data.createCheckIn.scoringEligible")).isTrue();
    }

    // ---- BR-3.9 implausible travel ------------------------------------------------------------------------

    private double istanbulToAnkaraKm() {
        return GeoDistance.meters(ISTANBUL_LAT, ISTANBUL_LNG, ANKARA_LAT, ANKARA_LNG) / 1000.0;
    }

    @Test
    void anImpossibleSpeedIsSavedWithoutScoringAndFlaggedForModeration_BR3_9() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofMinutes(10));

        GraphQlResponse ankara = create(user, input(placeAnkara()));

        assertThat(ankara.value("$.errors")).as(ankara.body()).isNull();
        assertThat((Boolean) ankara.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat((String) ankara.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("IMPLAUSIBLE_TRAVEL");
        UUID id = UUID.fromString(ankara.path("$.data.createCheckIn.checkIn.id"));
        assertThat(jdbc.queryForObject("SELECT moderation_flag FROM checkin WHERE id = ?", String.class, id))
                .isEqualTo("IMPLAUSIBLE_TRAVEL");
        assertThat(jdbc.queryForObject("SELECT ineligible_reason FROM checkin WHERE id = ?", String.class, id))
                .isEqualTo("IMPLAUSIBLE_TRAVEL");
        // It is a real visit for the counters.
        assertThat(stats(user.id())).containsEntry("checkin_count", 2).containsEntry("unique_place_count", 2)
                .containsEntry("city_count", 2);
    }

    @Test
    void theSpeedLimitIsStrictlyGreaterAndComesFromConfiguration_BR3_9() {
        double km = istanbulToAnkaraKm();
        // 349.x km in one hour: 349.x km/h.
        for (int[] scenario : new int[][] {{(int) Math.floor(km), 1}, {(int) Math.ceil(km), 0}}) {
            TestUser user = createSignedInUser();
            settings.set(Settings.CHECKIN_MAX_SPEED_KMH, scenario[0], null);
            clock.reset();
            createOk(user, placeIstanbul());
            clock.advance(Duration.ofHours(1));

            GraphQlResponse ankara = create(user, input(placeAnkara()));

            assertThat((Boolean) ankara.path("$.data.createCheckIn.scoringEligible"))
                    .as("max speed %d km/h for %.1f km in one hour", scenario[0], km).isEqualTo(scenario[1] == 0);
        }
    }

    @Test
    void theSpeedCheckOnlyAppliesBeyondTheMinimumDistance_BR3_9() {
        double km = istanbulToAnkaraKm();
        TestUser near = createSignedInUser();
        settings.set(Settings.CHECKIN_MIN_DISTANCE_FOR_SPEED_CHECK_KM, (int) Math.ceil(km), null);
        createOk(near, placeIstanbul());
        clock.advance(Duration.ofMinutes(1));
        assertThat((Boolean) create(near, input(placeAnkara())).path("$.data.createCheckIn.scoringEligible"))
                .as("the distance is not above the minimum").isTrue();

        TestUser far = createSignedInUser();
        settings.set(Settings.CHECKIN_MIN_DISTANCE_FOR_SPEED_CHECK_KM, (int) Math.floor(km), null);
        createOk(far, placeIstanbul());
        clock.advance(Duration.ofMinutes(1));
        assertThat((Boolean) create(far, input(placeAnkara())).path("$.data.createCheckIn.scoringEligible"))
                .as("the distance is above the minimum").isFalse();
    }

    @Test
    void ashortHopIsNeverImplausible_BR3_9() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());

        // 1.1 km in no time at all is below the minimum distance.
        assertThat((Boolean) create(user, input(placeNorth())).path("$.data.createCheckIn.scoringEligible")).isTrue();
    }

    @Test
    void noElapsedTimeIsAnUnboundedSpeed_BR3_9() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());

        GraphQlResponse ankara = create(user, input(placeAnkara()));

        assertThat((String) ankara.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("IMPLAUSIBLE_TRAVEL");
    }

    @Test
    void theComparisonIncludesDeletedCheckIns_BR3_9_BR6_2() {
        TestUser user = createSignedInUser();
        UUID first = createOk(user, placeIstanbul());
        assertThat(delete(user, first).value("$.errors")).isNull();
        clock.advance(Duration.ofMinutes(10));

        assertThat((String) create(user, input(placeAnkara())).path("$.data.createCheckIn.nonScoringReason"))
                .isEqualTo("IMPLAUSIBLE_TRAVEL");
    }

    @Test
    void theComparisonUsesThePlacesNotTheDevicePositions_BR3_9() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        // 150 m from the place: accepted, but the place is what counts.
        Map<String, Object> first = input(istanbul);
        first.put("position", position(latitudeAtRadius(ISTANBUL_LAT, ISTANBUL_LNG, 150), ISTANBUL_LNG, 10.0, false));
        createOk(user, first);
        clock.advance(Duration.ofHours(1));

        assertThat((Boolean) create(user, input(placeAnkara())).path("$.data.createCheckIn.scoringEligible")).isTrue();
    }

    // ---- BR-3.10 mocked location -------------------------------------------------------------------------

    @Test
    void aMockedLocationIsSavedWithoutScoringAndFlagged_BR3_10() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("position", position(ISTANBUL_LAT, ISTANBUL_LNG, 5.0, true));

        GraphQlResponse response = create(user, input);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Boolean) response.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat((String) response.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("MOCKED_LOCATION");
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT device_mocked, moderation_flag, scoring_eligible FROM checkin WHERE user_id = ?", user.id());
        assertThat(row).containsEntry("device_mocked", true).containsEntry("moderation_flag", "MOCKED_LOCATION")
                .containsEntry("scoring_eligible", false);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void whenSeveralReasonsApplyTheMostSeriousIsReportedAndTheFlagIsKept_BR3_8_BR3_9_BR3_10() {
        // Mocked beats implausible travel; the flag is the mocked one.
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofMinutes(10));
        Map<String, Object> mockedFar = input(placeAnkara());
        mockedFar.put("position", position(ANKARA_LAT, ANKARA_LNG, 5.0, true));
        GraphQlResponse response = create(user, mockedFar);
        assertThat((String) response.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("MOCKED_LOCATION");
        assertThat(jdbc.queryForObject("SELECT moderation_flag FROM checkin WHERE id = ?::uuid", String.class,
                (String) response.path("$.data.createCheckIn.checkIn.id"))).isEqualTo("MOCKED_LOCATION");

        // Mocked beats the cooldown.
        TestUser second = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(second, place);
        Map<String, Object> mockedAgain = input(place);
        mockedAgain.put("position", position(ISTANBUL_LAT, ISTANBUL_LNG, 5.0, true));
        assertThat((String) create(second, mockedAgain).path("$.data.createCheckIn.nonScoringReason"))
                .isEqualTo("MOCKED_LOCATION");

        // Implausible travel beats the cooldown, and still flags (a cooldown plus implausible travel at the same place
        // cannot happen, so the previous check-in is at another place and the cooldown comes from an older one).
        TestUser third = createSignedInUser();
        UUID ankara = placeAnkara();
        createOk(third, ankara);
        clock.advance(Duration.ofHours(1));
        createOk(third, placeIstanbul());
        clock.advance(Duration.ofMinutes(1));
        GraphQlResponse back = create(third, input(ankara));
        assertThat((String) back.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("IMPLAUSIBLE_TRAVEL");
        assertThat(jdbc.queryForObject("SELECT moderation_flag FROM checkin WHERE id = ?::uuid", String.class,
                (String) back.path("$.data.createCheckIn.checkIn.id"))).isEqualTo("IMPLAUSIBLE_TRAVEL");
    }

    // ---- BR-5 counters -------------------------------------------------------------------------------------

    @Test
    void uniquePlacesCitiesAndCountriesCountOnlyWhenTheyChange_BR5_3_BR1_3() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        createOk(user, istanbul);
        assertThat(stats(user.id())).containsEntry("checkin_count", 1).containsEntry("unique_place_count", 1)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);

        // Same place again: only the total grows.
        clock.advance(Duration.ofHours(13));
        createOk(user, istanbul);
        assertThat(stats(user.id())).containsEntry("checkin_count", 2).containsEntry("unique_place_count", 1)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);

        // Another place in the same province: a new place, no new city.
        createOk(user, placeNorth());
        assertThat(stats(user.id())).containsEntry("checkin_count", 3).containsEntry("unique_place_count", 2)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);

        // Another province in the same country.
        clock.advance(Duration.ofHours(10));
        createOk(user, placeAnkara());
        assertThat(stats(user.id())).containsEntry("checkin_count", 4).containsEntry("unique_place_count", 3)
                .containsEntry("city_count", 2).containsEntry("country_count", 1);

        // Another country; its city is the first-level area with the country code (BR-1.3).
        clock.advance(Duration.ofHours(10));
        createOk(user, placeBerlin());
        assertThat(stats(user.id())).containsEntry("checkin_count", 5).containsEntry("unique_place_count", 4)
                .containsEntry("city_count", 3).containsEntry("country_count", 2);
        assertCountersMatchTheCheckIns(user.id());

        CheckInCreated berlin = events.created.get(4);
        assertThat(berlin.cityKey()).isEqualTo("DE:Berlin");
        assertThat(berlin.firstVisitToCity()).isTrue();
        assertThat(berlin.firstVisitToCountry()).isTrue();
        assertThat(events.created.get(2).firstVisitToCity()).isFalse();
        assertThat(events.created.get(2).firstVisitToPlace()).isTrue();
    }

    @Test
    void aForeignPlaceWithoutAnAdminAreaHasNoCity_BR1_3() {
        TestUser user = createSignedInUser();
        UUID nowhere = place("Nowhere " + UUID.randomUUID(), BERLIN_LAT, BERLIN_LNG, "DE", null, null, null);

        createOk(user, nowhere);

        assertThat(stats(user.id())).containsEntry("unique_place_count", 1).containsEntry("city_count", 0)
                .containsEntry("country_count", 1);
        assertThat(events.created.get(0).cityKey()).isNull();
        assertThat(events.created.get(0).firstVisitToCity()).isFalse();
    }

    @Test
    void counterOfOneUserDoNotTouchAnother_BR5_3() {
        TestUser one = createSignedInUser();
        TestUser two = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(one, place);

        assertThat(stats(two.id())).containsEntry("checkin_count", 0).containsEntry("unique_place_count", 0);
        createOk(two, place);
        assertThat(stats(two.id())).containsEntry("checkin_count", 1).containsEntry("unique_place_count", 1);
        assertThat(stats(one.id())).containsEntry("checkin_count", 1);
    }

    // ---- BR-5 events: the way Phase 5 joins the transaction ---------------------------------------------------

    @Test
    void awardsAddedByAListenerShapeTheResultAndAReplayReproducesThem_BR5_BR3_2() {
        TestUser user = createSignedInUser();
        UUID badge = UUID.randomUUID();
        events.whenCreated(event -> {
            // Stand-ins for the badge listener (P5-03), which runs after the points listener.
            event.awards().addPoints(PointReason.BADGE_STANDARD, 50);
            event.awards().addPoints(PointReason.BADGE_SPECIAL, 20);
            event.awards().addNewBadge(badge);
        });
        Map<String, Object> input = input(placeIstanbul());

        GraphQlResponse first = create(user, input);
        events.whenCreated(event -> { throw new IllegalStateException("a replay publishes no event"); });
        GraphQlResponse replay = create(user, input);

        assertThat((Integer) first.path("$.data.createCheckIn.points.total")).isEqualTo(245);
        assertThat(first.<List<String>>path("$.data.createCheckIn.points.lines[*].reason")).containsExactly(
                "CHECKIN_BASE", "FIRST_VISIT_PLACE", "FIRST_VISIT_CITY", "FIRST_VISIT_COUNTRY", "BADGE_STANDARD",
                "BADGE_SPECIAL");
        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat((Integer) replay.path("$.data.createCheckIn.points.total")).isEqualTo(245);
        assertThat(replay.<List<Integer>>path("$.data.createCheckIn.points.lines[*].amount"))
                .containsExactly(10, 15, 50, 100, 50, 20);
        String stored = jdbc.queryForObject("SELECT awards::text FROM checkin WHERE user_id = ?", String.class, user.id());
        assertThat(stored).contains(badge.toString()).contains("CHECKIN_BASE").contains("BADGE_SPECIAL");
    }

    @Test
    void aFailingListenerRollsTheWholeCheckInBack_BR5() {
        TestUser user = createSignedInUser();
        UUID photo = idOf(uploadJpeg(token(user)));
        events.whenCreated(event -> { throw new IllegalStateException("boom"); });
        Map<String, Object> input = input(placeIstanbul());
        input.put("mediaIds", List.of(photo.toString()));

        GraphQlResponse response = create(user, input);

        assertThat(code(response)).isEqualTo("INTERNAL_ERROR");
        assertThat(checkInRows(user.id())).isZero();
        assertThat(rows("SELECT count(*) FROM user_place_visit WHERE user_id = ?", user.id())).isZero();
        assertThat(stats(user.id())).containsEntry("checkin_count", 0).containsEntry("unique_place_count", 0);
        assertThat(rows("SELECT count(*) FROM media_object WHERE id = ? AND attached_to_type IS NULL", photo)).isEqualTo(1);

        // The same request id is free again, so the retry after the fix succeeds.
        events.reset();
        assertThat(create(user, input).value("$.errors")).isNull();
    }

    @Test
    void everyBr2CheckInValueIsReadFromConfiguration_BR2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1, null);
        createOk(user, place);

        assertThat(code(create(user, input(place)))).isEqualTo("RATE_LIMITED");
        settings.reset(Settings.CHECKIN_MAX_PER_HOUR);
        assertThat(create(user, input(place)).value("$.errors")).isNull();
    }
}
