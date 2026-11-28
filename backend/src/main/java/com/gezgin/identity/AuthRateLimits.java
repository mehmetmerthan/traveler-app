package com.gezgin.identity;

import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Brute-force protection of the identity operations (BR-16.12, D-022). Keys are the normalized
 * email or login text and never depend on whether an account exists, so a limit answers the same
 * for unknown and known addresses (BR-16.3). Attempts are counted before the slow password check
 * (increment, then check), so a concurrent burst cannot pass together; a success gives the attempt
 * back. The resend cooldown is the BR-2 setting; the other thresholds are {@link AuthProperties.Limits}.
 */
@Component
class AuthRateLimits {

    private static final Duration HOUR = Duration.ofHours(1);

    private final RateLimiter limiter;
    private final AuthProperties.Limits limits;
    private final RuntimeSettings settings;

    AuthRateLimits(RateLimiter limiter, AuthProperties properties, RuntimeSettings settings) {
        this.limiter = limiter;
        this.limits = properties.limits();
        this.settings = settings;
    }

    private Duration loginWindow() {
        return Duration.ofMinutes(limits.loginWindowMinutes());
    }

    private Duration verifyWindow() {
        return Duration.ofMinutes(limits.codeVerifyWindowMinutes());
    }

    // ---- sign-in -----------------------------------------------------------------------------

    /** Counts a sign-in attempt for the client address and the login text; fails when either is over budget. */
    void loginAttempt(String login, Optional<String> address) {
        address.ifPresent(a -> limiter.hit("login-ip:" + a, limits.loginFailuresPerAddress(), loginWindow()));
        limiter.hit("login:" + login, limits.loginFailuresPerLogin(), loginWindow());
    }

    /** Also counts the attempt against the account, so its email and username forms share one budget. */
    void loginAttemptForAccount(UUID accountId) {
        limiter.hit("login-account:" + accountId, limits.loginFailuresPerLogin(), loginWindow());
    }

    /** A correct sign-in clears the budgets of the login and the account and gives the address attempt back. */
    void loginSucceeded(String login, UUID accountId, Optional<String> address) {
        limiter.reset("login:" + login);
        limiter.reset("login-account:" + accountId);
        address.ifPresent(a -> limiter.release("login-ip:" + a));
    }

    // ---- code verification and password checks -------------------------------------------------

    /** Counts one verification attempt for the address first, then for the email and purpose (also the correct ones). */
    void codeAttempt(CodePurpose purpose, String email, Optional<String> address) {
        address.ifPresent(a -> limiter.hit("verify-ip:" + a, limits.codeVerifyAttemptsPerAddress(), verifyWindow()));
        limiter.hit("verify:" + purpose + ":" + email, limits.codeVerifyAttemptsPerEmail(), verifyWindow());
    }

    /** Counts a current-password check; call {@link #passwordCheckSucceeded} when it was correct. */
    void passwordCheck(UUID userId) {
        limiter.hit("password:" + userId, limits.passwordFailuresPerUser(), verifyWindow());
    }

    void passwordCheckSucceeded(UUID userId) {
        limiter.reset("password:" + userId);
    }

    // ---- code emails and registration -------------------------------------------------------------

    /**
     * Applies the per-address cap first (so a blocked address creates no further entries), then the
     * resend cooldown (BR-2 {@code auth.codeResendCooldownSeconds}) and the hourly cap per email,
     * keyed by the email whether or not an account exists.
     */
    void codeRequest(CodePurpose purpose, String email, Optional<String> address) {
        address.ifPresent(a -> limiter.hit("code-requests-ip:" + a, limits.codeRequestsPerAddressPerHour(), HOUR));
        int cooldownSeconds = settings.get(Settings.AUTH_CODE_RESEND_COOLDOWN_SECONDS);
        if (cooldownSeconds > 0) {
            limiter.hit("cooldown:" + purpose + ":" + email, 1, Duration.ofSeconds(cooldownSeconds));
        }
        limiter.hit("code-requests:" + purpose + ":" + email, limits.codeRequestsPerEmailPerHour(), HOUR);
    }

    void registration(Optional<String> address) {
        address.ifPresent(a -> limiter.hit("register-ip:" + a, limits.registrationsPerAddressPerHour(), HOUR));
    }
}
