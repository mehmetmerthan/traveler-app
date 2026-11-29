package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.place.PlaceCategoryCode;
import com.gezgin.place.PlaceDirectory.PlaceInfo;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import graphql.language.EnumTypeDefinition;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The pure rules (BR-1.3, BR-3.7 to BR-3.10), the cursor and the awards accumulator, without a database. */
class CheckInChecksTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    private static PlaceInfo place(String country, String province, String adminArea) {
        return new PlaceInfo(UUID.randomUUID(), "P", PlaceCategoryCode.OTHER, 0, 0, country, adminArea, province, null, 200);
    }

    // ---- BR-1.3 city ---------------------------------------------------------------------------------

    @Test
    void aTurkishCityIsTheProvinceCode_BR1_3() {
        assertThat(CheckInChecks.cityKey(place("TR", "34", "Istanbul"))).isEqualTo("34");
        assertThat(CheckInChecks.cityKey(place("TR", null, "Somewhere"))).isNull();
    }

    @Test
    void aForeignCityIsTheCountryAndTheFirstLevelArea_BR1_3() {
        assertThat(CheckInChecks.cityKey(place("DE", null, " Bavaria "))).isEqualTo("DE:Bavaria");
        assertThat(CheckInChecks.cityKey(place("DE", null, null))).isNull();
        assertThat(CheckInChecks.cityKey(place("DE", null, "  "))).isNull();
    }

    // ---- BR-3.7 retry time -----------------------------------------------------------------------------

    @Test
    void theRetryTimeIsWhenTheOldestRelevantEventLeavesTheWindow_BR3_7() {
        Duration hour = Duration.ofHours(1);
        List<Instant> three = List.of(NOW.minusSeconds(3000), NOW.minusSeconds(2000), NOW.minusSeconds(1000));

        // Limit 3 reached by three events: wait for the oldest.
        assertThat(CheckInChecks.slidingRetryAfterSeconds(three, 3, hour, NOW)).isEqualTo(600);
        // The limit was lowered to 2: two events must leave, so wait for the second oldest.
        assertThat(CheckInChecks.slidingRetryAfterSeconds(three, 2, hour, NOW)).isEqualTo(1600);
        // A limit of 0 can never be met: the whole window.
        assertThat(CheckInChecks.slidingRetryAfterSeconds(List.of(), 0, hour, NOW)).isEqualTo(3600);
    }

    @Test
    void secondsAreRoundedUpAndNeverBelowOne_BR3_7() {
        assertThat(CheckInChecks.secondsUntil(NOW, NOW.plusMillis(1))).isEqualTo(1);
        assertThat(CheckInChecks.secondsUntil(NOW, NOW.plusMillis(1001))).isEqualTo(2);
        assertThat(CheckInChecks.secondsUntil(NOW, NOW.plusSeconds(5))).isEqualTo(5);
        assertThat(CheckInChecks.secondsUntil(NOW, NOW)).isEqualTo(1);
        assertThat(CheckInChecks.secondsUntil(NOW, NOW.minusSeconds(5))).isEqualTo(1);
    }

    // ---- BR-3.9 implausible travel -----------------------------------------------------------------------

    @Test
    void travelIsImplausibleOnlyBeyondTheMinimumDistanceAndAboveTheMaximumSpeed_BR3_9() {
        // 100 km in 6 minutes is 1000 km/h.
        assertThat(CheckInChecks.implausibleTravel(100, Duration.ofMinutes(6), 50, 900)).isTrue();
        // Exactly the maximum speed is fine: 900 km in one hour.
        assertThat(CheckInChecks.implausibleTravel(900, Duration.ofHours(1), 50, 900)).isFalse();
        assertThat(CheckInChecks.implausibleTravel(901, Duration.ofHours(1), 50, 900)).isTrue();
        // Exactly the minimum distance is not checked.
        assertThat(CheckInChecks.implausibleTravel(50, Duration.ofSeconds(1), 50, 900)).isFalse();
        assertThat(CheckInChecks.implausibleTravel(50.01, Duration.ofSeconds(1), 50, 900)).isTrue();
    }

    @Test
    void noElapsedTimeMeansAnUnboundedSpeed_BR3_9() {
        assertThat(CheckInChecks.implausibleTravel(100, Duration.ZERO, 50, 900)).isTrue();
        assertThat(CheckInChecks.implausibleTravel(100, Duration.ofSeconds(-3), 50, 900)).isTrue();
        assertThat(CheckInChecks.implausibleTravel(10, Duration.ZERO, 50, 900)).isFalse();
    }

    // ---- precedence --------------------------------------------------------------------------------------

    @Test
    void theMostSeriousReasonIsReported() {
        assertThat(CheckInChecks.reason(true, true, true)).isEqualTo(NonScoringReason.MOCKED_LOCATION);
        assertThat(CheckInChecks.reason(false, true, true)).isEqualTo(NonScoringReason.IMPLAUSIBLE_TRAVEL);
        assertThat(CheckInChecks.reason(false, false, true)).isEqualTo(NonScoringReason.SAME_PLACE_COOLDOWN);
        assertThat(CheckInChecks.reason(false, false, false)).isNull();
    }

    // ---- cursor --------------------------------------------------------------------------------------------

    @Test
    void aCursorRoundTripsToTheMicrosecond() {
        UUID id = UUID.randomUUID();
        Instant at = Instant.parse("2026-01-15T10:00:00.123456Z");

        CheckInCursor decoded = CheckInCursor.decode(CheckInCursor.of(at, id).encode());

        assertThat(decoded.id()).isEqualTo(id);
        assertThat(decoded.createdAt()).isEqualTo(at);
    }

    @Test
    void aCursorIsOpaqueAndMalformedOnesAreValidationFailed() {
        assertThat(CheckInCursor.decode(null)).isNull();
        assertThat(CheckInCursor.decode("")).isNull();
        assertThat(CheckInCursor.of(NOW, UUID.randomUUID()).encode()).doesNotContain("|").doesNotContain("-");
        for (String bad : new String[] {"x", "!!!", "AAAA", java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("c1|abc|not-a-uuid".getBytes(StandardCharsets.UTF_8)),
                java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("c2|1|x".getBytes(StandardCharsets.UTF_8))}) {
            assertThatThrownBy(() -> CheckInCursor.decode(bad)).as(bad).isInstanceOf(ValidationFailedException.class);
        }
    }

    // ---- awards accumulator -----------------------------------------------------------------------------------

    @Test
    void pointsAreOneLinePerReasonInEnumOrderAndSumUp() {
        CheckInAwards awards = new CheckInAwards();
        assertThat(awards.isEmpty()).isTrue();
        awards.addPoints(PointReason.FIRST_VISIT_PLACE, 20);
        awards.addPoints(PointReason.CHECKIN_BASE, 10);
        awards.addPoints(PointReason.CHECKIN_BASE, 5);

        assertThat(awards.pointLines()).containsExactly(new PointLine(PointReason.CHECKIN_BASE, 15),
                new PointLine(PointReason.FIRST_VISIT_PLACE, 20));
        assertThat(awards.pointsTotal()).isEqualTo(35);
        assertThat(awards.isEmpty()).isFalse();
    }

    @Test
    void aCheckInResultOnlyCarriesPositiveAwards() {
        CheckInAwards awards = new CheckInAwards();

        assertThatThrownBy(() -> awards.addPoints(PointReason.REVERSAL, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> awards.addPoints(PointReason.CHECKIN_BASE, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theAwardsSnapshotRoundTripsAndToleratesLaterFields() {
        CheckInAwards awards = new CheckInAwards();
        UUID badge = UUID.randomUUID();
        UUID challenge = UUID.randomUUID();
        awards.addPoints(PointReason.CHECKIN_BASE, 10);
        awards.addPoints(PointReason.BADGE_STANDARD, 50);
        awards.addNewBadge(badge);
        awards.addCompletedChallenge(challenge);
        awards.setChallengeProgress(challenge, 3);

        CheckInAwards restored = CheckInAwards.fromJson(awards.toJson());

        assertThat(restored.pointLines()).isEqualTo(awards.pointLines());
        assertThat(restored.pointsTotal()).isEqualTo(60);
        assertThat(restored.newBadgeIds()).containsExactly(badge);
        assertThat(restored.completedChallengeIds()).containsExactly(challenge);
        assertThat(restored.challengeProgress()).containsExactly(new CheckInAwards.ChallengeProgress(challenge, 3));
        assertThat(CheckInAwards.fromJson("{}").isEmpty()).isTrue();
        assertThat(CheckInAwards.fromJson(null).isEmpty()).isTrue();
        assertThat(CheckInAwards.fromJson("{\"points\":[{\"reason\":\"CHECKIN_BASE\",\"amount\":7}],\"somethingNew\":1}")
                .pointsTotal()).isEqualTo(7);
    }

    // ---- the Java enums equal the schema enums --------------------------------------------------------------

    private static List<String> schemaEnum(String file, String name) throws IOException {
        try (InputStream in = CheckInChecksTest.class.getResourceAsStream("/graphql/" + file)) {
            TypeDefinitionRegistry registry = new SchemaParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            EnumTypeDefinition definition = (EnumTypeDefinition) registry.getTypeOrNull(name);
            return definition.getEnumValueDefinitions().stream().map(v -> v.getName()).toList();
        }
    }

    @Test
    void theJavaEnumsAreTheSchemaEnums() throws IOException {
        assertThat(Arrays.stream(NonScoringReason.values()).map(Enum::name).toList())
                .isEqualTo(schemaEnum("checkin.graphqls", "NonScoringReason"));
        assertThat(Arrays.stream(PointReason.values()).map(Enum::name).toList())
                .isEqualTo(schemaEnum("gamification.graphqls", "PointReason"));
    }

    @Test
    void anExtremeCursorTimeIsRejected() {
        for (long micros : new long[] {Long.MIN_VALUE, -1L, 253_402_300_800_000_000L, Long.MAX_VALUE}) {
            String cursor = java.util.Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(("c1|" + micros + "|" + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
            assertThatThrownBy(() -> CheckInCursor.decode(cursor)).as("" + micros).isInstanceOf(ValidationFailedException.class);
        }
    }

    @Test
    void aZeroAwardIsNoLineAndNeverFails() {
        CheckInAwards awards = new CheckInAwards();

        awards.addPoints(PointReason.BADGE_STANDARD, 0);

        assertThat(awards.pointLines()).isEmpty();
        assertThat(awards.pointsTotal()).isZero();
        assertThat(awards.isEmpty()).isTrue();
        awards.addPoints(PointReason.CHECKIN_BASE, 3);
        awards.addPoints(PointReason.CHECKIN_BASE, 0);
        assertThat(awards.pointLines()).containsExactly(new PointLine(PointReason.CHECKIN_BASE, 3));
    }
}
