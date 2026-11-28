package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** BR-16.11: modules plug their cleanup into account deletion through {@link AccountDataEraser}. */
@Import(AccountDeletionHookIT.Erasers.class)
class AccountDeletionHookIT extends IdentityTestBase {

    static final List<UUID> ERASED = new CopyOnWriteArrayList<>();
    static final AtomicBoolean FAIL = new AtomicBoolean();

    @TestConfiguration(proxyBeanMethods = false)
    static class Erasers {
        @Bean
        AccountDataEraser recordingEraser() {
            return userId -> {
                ERASED.add(userId);
                // The identity rows still exist while erasers run, so modules can use them.
                assertThat(countStatic(userId)).isEqualTo(1);
            };
        }

        @Bean
        AccountDataEraser failingEraser() {
            return userId -> {
                if (FAIL.get()) {
                    throw new IllegalStateException("eraser failed");
                }
            };
        }
    }

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate template;

    private static org.springframework.jdbc.core.JdbcTemplate holder;

    @BeforeEach
    void reset() {
        holder = template;
        ERASED.clear();
        FAIL.set(false);
    }

    static int countStatic(UUID id) {
        return holder.queryForObject("SELECT count(*) FROM user_account WHERE id = ?", Integer.class, id);
    }

    @Test
    void erasersRunInsideTheDeletionBeforeTheAccountRowGoes_BR16_11() {
        Session session = registerVerified("ayse.y", "ayse@example.com");

        GraphQlResponse response = deleteAccount(PASSWORD, session.accessToken());

        assertThat(response.value("$.errors")).isNull();
        assertThat(ERASED).containsExactly(session.userId());
        assertThat(count("SELECT count(*) FROM user_account")).isZero();
    }

    @Test
    void aFailingEraserRollsTheWholeDeletionBack_BR16_11() {
        Session session = registerVerified("ayse.y", "ayse@example.com");
        FAIL.set(true);

        GraphQlResponse response = deleteAccount(PASSWORD, session.accessToken());

        assertThat(response.errorCode()).isEqualTo("INTERNAL_ERROR");
        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_session")).isEqualTo(1);
        assertThat(me(session.accessToken()).value("$.errors")).isNull();
    }

    @Test
    void wrongPasswordRunsNoEraser_BR16_11() {
        Session session = registerVerified("ayse.y", "ayse@example.com");

        deleteAccount("Wrong1Password", session.accessToken());

        assertThat(ERASED).isEmpty();
    }
}
