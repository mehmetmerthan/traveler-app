package com.gezgin.identity;

import com.gezgin.common.config.DevNetworkGuard;
import java.util.List;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The stored half of {@link DevNetworkGuard} (P6-02 MINOR-R1). {@code AdminBootstrap} never overwrites the password of an
 * existing account, so a development database created earlier may still hold an administrator whose password is the published
 * one even though the configured value was changed. On a network-facing bind address, startup therefore fails when any ADMIN
 * account still matches the published password. On loopback nothing is read or hashed, so ordinary development and the API
 * smoke start as before. It runs once all beans exist (the schema is migrated) and before the server opens its port.
 */
@Component
@Profile("dev")
class DevAdminPasswordGuard implements SmartInitializingSingleton {

    private final Environment environment;
    private final JdbcClient jdbc;
    private final PasswordHasher hasher;

    DevAdminPasswordGuard(Environment environment, JdbcClient jdbc, PasswordHasher hasher) {
        this.environment = environment;
        this.jdbc = jdbc;
        this.hasher = hasher;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!DevNetworkGuard.isLoopback(environment.getProperty("server.address", ""))) {
            check(jdbc.sql("SELECT password_hash FROM user_account WHERE role = 'ADMIN'").query(String.class).list(), hasher);
        }
    }

    static void check(List<String> adminHashes, PasswordHasher hasher) {
        for (String hash : adminHashes) {
            if (hasher.matches(DevNetworkGuard.PUBLISHED_ADMIN_PASSWORD, hash)) {
                throw new IllegalStateException("The dev profile is bound to a non-loopback address while an administrator "
                        + "account still has the published development password. Reset the development database "
                        + "(bash scripts/dev-down.sh --reset) or change that password with the changePassword operation "
                        + "first (docs/ops/LOCAL_DEV.md).");
            }
        }
    }
}
