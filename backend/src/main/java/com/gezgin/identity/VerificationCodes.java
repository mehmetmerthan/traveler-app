package com.gezgin.identity;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.identity.IdentityRepository.CodeRecord;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Six-digit emailed codes (BR-16.6, BR-16.10, D-013). A code is stored only as an HMAC-SHA-256 keyed
 * with the server secret and bound to the user and purpose, so a database leak does not allow
 * guessing the six digits offline. There is one code per (user, purpose): issuing replaces the old one.
 *
 * <p>All methods must run inside the caller's transaction. {@link #verify} records wrong attempts
 * before it throws, so the caller must commit despite the exception (see {@code noRollbackFor}).
 */
@Component
class VerificationCodes {

    private final IdentityRepository repository;
    private final RuntimeSettings settings;
    private final Clock clock;
    private final byte[] key;

    VerificationCodes(IdentityRepository repository, RuntimeSettings settings, Clock clock,
            GezginProperties properties) {
        this.repository = repository;
        this.settings = settings;
        this.clock = clock;
        String secret = properties.token().secret();
        this.key = deriveKey(secret);
    }

    /** Creates a fresh code, replacing any earlier one of the same purpose, and returns it for emailing. */
    String issue(UUID userId, CodePurpose purpose) {
        String code = SecureTokens.newSixDigitCode();
        Instant now = clock.instant();
        Duration ttl = Duration.ofMinutes(settings.get(Settings.AUTH_CODE_TTL_MINUTES));
        repository.upsertCode(userId, purpose, hash(userId, purpose, code), now.plus(ttl), now);
        return code;
    }

    /**
     * Checks a submitted code without consuming it. A wrong code counts as an attempt; reaching
     * {@code auth.codeMaxAttempts} wrong attempts invalidates the code for good.
     *
     * @return the id of the code when it is correct; pass it to {@link #consume}
     * @throws GezginException {@code INVALID_CODE} (wrong, or no active code), {@code CODE_EXPIRED},
     *     {@code TOO_MANY_ATTEMPTS}
     */
    UUID verify(UUID userId, CodePurpose purpose, String submitted) {
        CodeRecord code = repository.lockCode(userId, purpose).orElse(null);
        if (code == null || code.consumedAt() != null) {
            throw new GezginException(ErrorCode.INVALID_CODE, "No active code");
        }
        int maxAttempts = settings.get(Settings.AUTH_CODE_MAX_ATTEMPTS);
        if (code.attempts() >= maxAttempts) {
            throw new GezginException(ErrorCode.TOO_MANY_ATTEMPTS, "Code invalidated after too many attempts");
        }
        Instant now = clock.instant();
        if (!now.isBefore(code.expiresAt())) {
            throw new GezginException(ErrorCode.CODE_EXPIRED, "Code expired");
        }
        byte[] expected = code.codeHash().getBytes(StandardCharsets.UTF_8);
        byte[] actual = hash(userId, purpose, submitted).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            repository.incrementCodeAttempts(code.id());
            if (code.attempts() + 1 >= maxAttempts) {
                throw new GezginException(ErrorCode.TOO_MANY_ATTEMPTS, "Code invalidated after too many attempts");
            }
            throw new GezginException(ErrorCode.INVALID_CODE, "Wrong code");
        }
        return code.id();
    }

    /** Marks a verified code as used so it cannot be replayed. */
    void consume(UUID codeId) {
        repository.consumeCode(codeId, clock.instant());
    }

    /** A key of its own for code hashes: HMAC(secret, label), so the JWT signing key is never used directly here. */
    private static byte[] deriveKey(String secret) {
        if (secret == null || secret.isBlank()) {
            return new byte[0];
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal("gezgin-code-v1".getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable", e);
        }
    }

    private String hash(UUID userId, CodePurpose purpose, String code) {
        if (key.length == 0) {
            throw new IllegalStateException("No signing key configured (gezgin.token.secret)");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(
                    mac.doFinal((userId + ":" + purpose + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable", e);
        }
    }
}
