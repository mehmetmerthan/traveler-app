package com.gezgin.notification;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.identity.DevicePlatform;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Device push tokens (BR-15.6, D-014). The token is the key of {@code push_token}: registering it again refreshes it, and
 * registering one that another account holds moves it to the caller, so a shared phone only gets the pushes of the account
 * that signed in last. A token belongs to the session that registered it and goes when that session ends (BR-16.9).
 */
@Service
class PushTokenService {

    static final int MAX_LENGTH = 255;
    /** {@code ExponentPushToken[...]} or {@code ExpoPushToken[...]}: both forms appear in Expo's documentation. */
    private static final Pattern FORMAT = Pattern.compile("Expo(?:nent)?PushToken\\[[^\\[\\]\\s]+]");
    private static final Duration RATE_WINDOW = Duration.ofHours(1);

    private final NotificationRepository repository;
    private final RateLimiter limiter;
    private final NotificationProperties properties;
    private final Clock clock;

    PushTokenService(NotificationRepository repository, RateLimiter limiter, NotificationProperties properties,
            Clock clock) {
        this.repository = repository;
        this.limiter = limiter;
        this.properties = properties;
        this.clock = clock;
    }

    /** Input is checked first, then the rate limit, so a malformed call never spends the allowance. */
    @Transactional
    void register(UUID userId, UUID sessionFamilyId, String token, DevicePlatform platform) {
        String checked = validToken(token);
        if (platform == null) {
            throw new ValidationFailedException("platform", "NotNull");
        }
        limiter.hit("push-register:" + userId, properties.registerPerHour(), RATE_WINDOW);
        repository.upsertToken(checked, userId, platform.name(), sessionFamilyId, clock.instant().truncatedTo(ChronoUnit.MICROS));
    }

    /** Idempotent: only the caller's own token is removed; any other token is a silent no-op. */
    @Transactional
    void unregister(UUID userId, String token) {
        if (token == null || token.isBlank()) {
            throw new ValidationFailedException("token", "NotBlank");
        }
        repository.deleteToken(token.strip(), userId);
    }

    private static String validToken(String token) {
        if (token == null || token.isBlank()) {
            throw new ValidationFailedException("token", "NotBlank");
        }
        String stripped = token.strip();
        if (stripped.length() > MAX_LENGTH || !FORMAT.matcher(stripped).matches()) {
            throw new ValidationFailedException("token", "Format");
        }
        return stripped;
    }
}
