package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.GezginApplication;
import com.gezgin.support.SharedPostgres;
import com.gezgin.support.TestMediaDirectory;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * P6-02 MINOR-R1: on a network-facing bind address the dev profile refuses to start while a stored administrator still has the
 * published password, even when the configured password was changed (AdminBootstrap never overwrites an existing password).
 * The real application is started twice against the shared test database: once on loopback with the published values (this
 * creates the administrator with the published password, as an old development database has), then on {@code 0.0.0.0} with
 * its own secrets.
 */
class DevAdminPasswordGuardIT {

    private static Map<String, Object> properties(String address, boolean ownSecrets) {
        Map<String, Object> properties = new HashMap<>();
        DynamicPropertyRegistry registry = (name, supplier) -> properties.put(name, supplier.get());
        SharedPostgres.register(registry);
        TestMediaDirectory.register(registry);
        properties.put("server.port", "0");
        properties.put("server.address", address);
        if (ownSecrets) {
            properties.put("gezgin.token.secret", "my-own-long-signing-key-for-the-lan-0123456789");
            properties.put("gezgin.auth.admin.password", "My-Own-Admin-Pass-9");
        }
        return properties;
    }

    private static ConfigurableApplicationContext start(Map<String, Object> properties) {
        // Command-line arguments outrank application-dev.yml, which the default properties of the builder do not.
        String[] arguments = properties.entrySet().stream()
                .map(entry -> "--" + entry.getKey() + "=" + entry.getValue()).toArray(String[]::new);
        return new SpringApplicationBuilder(GezginApplication.class).profiles("dev").web(WebApplicationType.SERVLET).run(arguments);
    }

    @Test
    void aStoredAdministratorWithThePublishedPasswordBlocksANetworkBind_MINORR1() {
        try (ConfigurableApplicationContext loopback = start(properties("127.0.0.1", false))) {
            assertThat(loopback.isRunning()).as("loopback start with the published values is untouched").isTrue();
        }

        assertThatThrownBy(() -> start(properties("0.0.0.0", true)).close())
                .hasStackTraceContaining("still has the published development password")
                .hasStackTraceContaining("changePassword");
    }

    @Test
    void theCheckAcceptsAdministratorsWhoseHashIsNotThePublishedPassword_MINORR1() {
        // The loopback path never reads or hashes anything: the guard itself is only reached on a network address, and the
        // same bind address with an administrator that changed the password starts normally.
        try (ConfigurableApplicationContext loopback = start(properties("127.0.0.1", false))) {
            PasswordHasher hasher = loopback.getBean(PasswordHasher.class);
            DevAdminPasswordGuard.check(java.util.List.of(hasher.hash("Another-Admin-Pass-1")), hasher);
            assertThatThrownBy(() -> DevAdminPasswordGuard.check(
                    java.util.List.of(hasher.hash("Another-Admin-Pass-1"), hasher.hash("DevAdmin-Local-1")), hasher))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
