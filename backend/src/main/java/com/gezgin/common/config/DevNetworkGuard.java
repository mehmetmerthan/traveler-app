package com.gezgin.common.config;

import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Keeps the published development credentials off the network (P6-02 MINOR-7). The {@code dev} profile binds the server to
 * {@code 127.0.0.1}; an owner who wants a phone on the LAN to reach it sets {@code GEZGIN_DEV_BIND_ADDRESS} (for example
 * {@code 0.0.0.0}). The token signing key and the administrator password of {@code application-dev.yml} are in the
 * repository, so anybody on that network could forge an administrator token with them. Startup therefore fails when the server
 * is bound to anything but loopback while either published value is still in use; the owner overrides
 * {@code GEZGIN_TOKEN_SECRET} and {@code GEZGIN_AUTH_ADMIN_PASSWORD} first (docs/ops/LOCAL_DEV.md).
 */
@Component
@Profile("dev")
public class DevNetworkGuard {

    /** The values published in {@code application-dev.yml}; a test keeps them equal to the file. */
    public static final String PUBLISHED_TOKEN_SECRET = "dev-only-token-signing-key-not-a-secret-0123456789";
    public static final String PUBLISHED_ADMIN_PASSWORD = "DevAdmin-Local-1";

    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "localhost", "[::1]");

    DevNetworkGuard(Environment environment) {
        check(environment.getProperty("server.address", ""), environment.getProperty("gezgin.token.secret", ""),
                environment.getProperty("gezgin.auth.admin.password", ""));
    }

    /** True for the loopback names; a blank address means all interfaces and is not loopback. */
    public static boolean isLoopback(String bindAddress) {
        return bindAddress != null && LOOPBACK.contains(bindAddress.strip().toLowerCase(java.util.Locale.ROOT));
    }

    static void check(String bindAddress, String tokenSecret, String adminPassword) {
        String address = bindAddress == null ? "" : bindAddress.strip();
        // A blank address means "all interfaces" to the server, so only the loopback names are safe.
        if (LOOPBACK.contains(address.toLowerCase(java.util.Locale.ROOT))) {
            return;
        }
        if (PUBLISHED_TOKEN_SECRET.equals(tokenSecret) || PUBLISHED_ADMIN_PASSWORD.equals(adminPassword)) {
            throw new IllegalStateException("The dev profile is bound to a non-loopback address ("
                    + (address.isEmpty() ? "all interfaces" : address) + ") while the published development token key or "
                    + "administrator password is in use. Set GEZGIN_TOKEN_SECRET and GEZGIN_AUTH_ADMIN_PASSWORD to your own "
                    + "values first, or leave GEZGIN_DEV_BIND_ADDRESS unset (docs/ops/LOCAL_DEV.md).");
        }
    }
}
