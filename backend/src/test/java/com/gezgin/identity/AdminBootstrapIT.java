package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.support.GraphQlResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-16.13: the initial administrator is created from configuration, idempotently. */
class AdminBootstrapIT extends IdentityTestBase {

    @Autowired
    AdminBootstrap bootstrap;

    @Test
    void createsAVerifiedAdminWithProfileAndStatsThatCanSignIn_BR16_13() {
        bootstrap.ensureAdmin(" Root.Admin@Example.com ", "Site.Admin", "Admin-Pass-1");

        assertThat(count("SELECT count(*) FROM user_account WHERE role = 'ADMIN' AND email_verified_at IS NOT NULL"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_profile")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_stats")).isEqualTo(1);
        GraphQlResponse response = login("site.admin", "Admin-Pass-1");
        assertThat(response.<String>path("$.data.login.account.role")).isEqualTo("ADMIN");
        assertThat(response.<String>path("$.data.login.account.email")).isEqualTo("root.admin@example.com");
    }

    @Test
    void runningItAgainChangesNothing_BR16_13() {
        bootstrap.ensureAdmin("root@example.com", "site.admin", "Admin-Pass-1");
        String hash = jdbc.queryForObject("SELECT password_hash FROM user_account", String.class);

        bootstrap.ensureAdmin("root@example.com", "site.admin", "A-Different-Pass-2");

        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT password_hash FROM user_account", String.class)).isEqualTo(hash);
    }

    @Test
    void anExistingVerifiedAccountWithTheEmailIsPromotedWithoutChangingItsPassword_BR16_13() {
        registerVerified("plain.user", "root@example.com");

        bootstrap.ensureAdmin("root@example.com", "site.admin", "Admin-Pass-1");

        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT role FROM user_account", String.class)).isEqualTo("ADMIN");
        assertThat(count("SELECT count(*) FROM user_account WHERE email_verified_at IS NOT NULL")).isEqualTo(1);
        assertThat(login("plain.user", PASSWORD).<String>path("$.data.login.account.role")).isEqualTo("ADMIN");
        assertThat(login("plain.user", "Admin-Pass-1").errorCode()).isEqualTo("INVALID_CREDENTIALS");
    }


    @Test
    void theAdministratorPasswordNeedsTwelveCharactersALetterAndADigit_BR16_4() {
        // 11 characters with a letter and a digit, 12 digits only, 12 letters only, and 129 characters: all refused.
        for (String weak : List.of("Admin-Pass-1".substring(1), "123456789012", "abcdefghijkl", "a1".repeat(65))) {
            assertThatThrownBy(() -> bootstrap.ensureAdmin("root@example.com", "site.admin", weak))
                    .as(weak.length() + " characters")
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageNotContaining(weak);
        }
        assertThat(count("SELECT count(*) FROM user_account")).isZero();

        bootstrap.ensureAdmin("root@example.com", "site.admin", "DevAdmin-Local-1");

        assertThat(count("SELECT count(*) FROM user_account WHERE role = 'ADMIN'")).isEqualTo(1);
    }
    @Test
    void incompleteConfigurationOrAUsernameOfAnotherAccountFailsLoudly_BR16_13() {
        assertThatThrownBy(() -> bootstrap.ensureAdmin("root@example.com", "", "Admin-Pass-1"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> bootstrap.ensureAdmin("root@example.com", "site.admin", "short"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("short");

        register("taken.name", "someone@example.com", PASSWORD);
        assertThatThrownBy(() -> bootstrap.ensureAdmin("root@example.com", "taken.name", "Admin-Pass-1"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
    }

    @Test
    void anUnverifiedAccountWithTheEmailStopsStartupAndIsNotPromoted_BR16_13() {
        register("squatter", "root@example.com", PASSWORD);

        assertThatThrownBy(() -> bootstrap.ensureAdmin("root@example.com", "site.admin", "Admin-Pass-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("Admin-Pass-1");

        assertThat(jdbc.queryForObject("SELECT role FROM user_account", String.class)).isEqualTo("USER");
        assertThat(count("SELECT count(*) FROM user_account WHERE email_verified_at IS NOT NULL")).isZero();
    }
}
