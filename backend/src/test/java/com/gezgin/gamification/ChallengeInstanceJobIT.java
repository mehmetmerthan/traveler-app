package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-9.1: the job runs at startup so the current period always has its instances, and running it again changes nothing. */
class ChallengeInstanceJobIT extends IntegrationTestBase {

    @Autowired
    ChallengeInstanceJob job;

    private int instances() {
        return jdbc.queryForObject("SELECT count(*) FROM challenge", Integer.class);
    }

    @Test
    void theStartupRunCreatesTheInstancesOfTheCurrentMonthAndARepeatChangesNothing_BR9_1() {
        clock.set(Instant.parse("2026-06-15T09:00:00Z"));

        job.catchUp();
        int first = instances();
        job.catchUp();
        job.scheduled();

        assertThat(first).isEqualTo(12);
        assertThat(instances()).isEqualTo(12);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT period_key) FROM challenge", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT min(period_key) FROM challenge", String.class)).isEqualTo("2026-06");
    }

    @Test
    void theStartupRunRepairsMonthsMissedWhileTheApplicationWasDown_BR9_1() {
        clock.set(Instant.parse("2026-06-15T09:00:00Z"));
        job.catchUp();

        clock.set(Instant.parse("2026-09-02T09:00:00Z"));
        job.catchUp();

        assertThat(jdbc.queryForList("SELECT DISTINCT period_key FROM challenge ORDER BY 1", String.class))
                .containsExactly("2026-06", "2026-07", "2026-08", "2026-09");
        assertThat(instances()).isEqualTo(48);
    }

    @Test
    void aTemplateThatCannotBeReadIsSkippedAndTheRunNeverFails_BR22_5() {
        jdbc.update("UPDATE challenge_template SET rule_params = '{\"typo\": 1}' WHERE code = 'MARATHON_3'");
        try {
            clock.set(Instant.parse("2026-06-15T09:00:00Z"));
            job.catchUp();

            assertThat(instances()).as("the others are created").isEqualTo(11);
        } finally {
            jdbc.update("UPDATE challenge_template SET rule_params = '{}' WHERE code = 'MARATHON_3'");
        }
    }
}
