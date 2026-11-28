package com.gezgin.identity;

import java.util.UUID;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Argon2id password hashing (D-024, BR-16.4). The parameters come from {@link AuthProperties}; they
 * are embedded in every hash, so changing them later never breaks existing passwords. Passwords and
 * hashes are never logged or returned.
 */
@Component
class PasswordHasher {

    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;

    private final Argon2PasswordEncoder encoder;
    /** A valid hash of a random value, verified against when no account exists so both paths cost the same. */
    private final String decoyHash;

    PasswordHasher(AuthProperties properties) {
        AuthProperties.Argon2 argon2 = properties.argon2();
        this.encoder = new Argon2PasswordEncoder(
                SALT_BYTES, HASH_BYTES, argon2.parallelism(), argon2.memoryKib(), argon2.iterations());
        this.decoyHash = encoder.encode(UUID.randomUUID().toString());
    }

    String hash(String password) {
        return encoder.encode(password);
    }

    boolean matches(String password, String hash) {
        return encoder.matches(password, hash);
    }

    /** Spends the same time as a real verification, for logins that name no account. */
    void verifyDecoy(String password) {
        encoder.matches(password, decoyHash);
    }
}
