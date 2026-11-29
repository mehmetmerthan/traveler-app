package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** BR-9.1: a check-in made before the job created the month instances still advances them, in the same check-in. */
@TestPropertySource(properties = "gezgin.challenges.ensure-on-check-in=true")
class ChallengeLazyInstancesIT extends CheckInTestBase {

    @BeforeEach
    void setUp() {
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
        jdbc.update("UPDATE challenge_template SET active = FALSE WHERE code <> 'NIGHT_TRAVELER'");
    }

    @Test
    void aCheckInBeforeTheMonthInstancesExistCreatesThemAndAdvancesTheChallengeAtOnce_BR9_1() {
        // 00:10 on 1 February in Istanbul (21:10 UTC on 31 January): inside the night window, before any job ran.
        clock.set(Instant.parse("2026-01-31T21:10:00Z"));
        TestUser user = createSignedInUser();
        assertThat(rows("SELECT count(*) FROM challenge")).isZero();

        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) {
                  challengeProgress { id current target } } }""", java.util.Map.of("input", input(placeIstanbul())), token(user));

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(rows("SELECT count(*) FROM challenge")).as("only the active template").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT period_key FROM challenge", String.class)).isEqualTo("2026-02");
        assertThat((Integer) response.path("$.data.createCheckIn.challengeProgress[0].current")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT progress FROM user_challenge WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(1);

        // A later check-in finds the instance and creates nothing more.
        clock.set(Instant.parse("2026-01-31T21:40:00Z"));
        graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id } } }""",
                java.util.Map.of("input", input(placeIstanbul())), token(user));
        assertThat(rows("SELECT count(*) FROM challenge")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT progress FROM user_challenge WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(2);
    }
}
