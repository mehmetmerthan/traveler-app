package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.ChallengeInstanceService;
import com.gezgin.support.GraphQlResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * BR-16.11, DATA_MODEL section 9: deleting an account removes its challenge progress and the notifications about challenges and
 * nothing of others; the instances and templates are not user data and stay.
 */
class ChallengeErasureIT extends IdentityTestBase {

    @Autowired
    ChallengeInstanceService generator;

    private void progress(UUID user, UUID challenge, boolean completed) {
        jdbc.update("""
                INSERT INTO user_challenge (user_id, challenge_id, progress, target, status, completed_at, created_at, updated_at)
                SELECT ?, c.id, CASE WHEN ? THEN c.target ELSE 1 END, c.target, CASE WHEN ? THEN 'COMPLETED' ELSE 'ACTIVE' END,
                       CASE WHEN ? THEN now() END, now(), now()
                  FROM challenge c WHERE c.id = ?""", user, completed, completed, completed, challenge);
        if (completed) {
            jdbc.update("""
                    INSERT INTO notification (id, recipient_id, type, challenge_id, created_at)
                    VALUES (gen_random_uuid(), ?, 'CHALLENGE_COMPLETED', ?, now())""", user, challenge);
        }
    }

    @Test
    void deletingAnAccountRemovesItsChallengeProgressAndNotificationsOnly_BR16_11() {
        generator.ensureInstances(Instant.now());
        Session leaving = registerVerified("chl.leaving", "chl.leaving@example.com");
        Session staying = registerVerified("chl.staying", "chl.staying@example.com");
        UUID first = jdbc.queryForObject("SELECT id FROM challenge ORDER BY id LIMIT 1", UUID.class);
        UUID second = jdbc.queryForObject("SELECT id FROM challenge ORDER BY id DESC LIMIT 1", UUID.class);
        progress(leaving.userId(), first, true);
        progress(leaving.userId(), second, false);
        progress(staying.userId(), first, true);
        int instances = count("SELECT count(*) FROM challenge");
        assertThat(instances).isEqualTo(12);

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM user_challenge WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM notification WHERE recipient_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM user_challenge WHERE user_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notification WHERE recipient_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM challenge")).as("instances are not user data").isEqualTo(instances);
        assertThat(count("SELECT count(*) FROM challenge_template")).isEqualTo(12);
    }
}
